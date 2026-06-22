package meet.coupon.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import meet.coupon.entity.CouponInstance;
import meet.coupon.entity.CouponMqLog;
import meet.coupon.entity.CouponTemplate;
import meet.coupon.enums.CouponInstanceStatus;
import meet.coupon.enums.TemplateStatus;
import meet.coupon.exception.CaptchaRequiredException;
import meet.coupon.mapper.CouponInstanceMapper;
import meet.coupon.mapper.CouponMqLogMapper;
import org.apache.rocketmq.client.producer.LocalTransactionState;
import org.apache.rocketmq.client.producer.TransactionSendResult;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.redisson.api.RRateLimiter;
import org.redisson.api.RateIntervalUnit;
import org.redisson.api.RateType;
import org.redisson.api.RedissonClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Service
public class CouponClaimService {

    private static final Logger log = LoggerFactory.getLogger(CouponClaimService.class);
    private static final String LIMIT_KEY_PREFIX = "coupon:claim:limit:";

    private final CouponTemplateService templateService;
    private final CouponInventoryService inventoryService;
    private final CouponInstanceMapper instanceMapper;
    private final RedissonClient redissonClient;
    private final StringRedisTemplate redisTemplate;
    private final RocketMQTemplate rocketMQTemplate;
    private final CouponFlowService flowService;
    private final CouponMqLogMapper mqLogMapper;
    private final CaptchaService captchaService;

    public CouponClaimService(CouponTemplateService templateService,
                               CouponInventoryService inventoryService,
                               CouponInstanceMapper instanceMapper,
                               RedissonClient redissonClient,
                               StringRedisTemplate redisTemplate,
                               RocketMQTemplate rocketMQTemplate,
                               CouponFlowService flowService,
                               CouponMqLogMapper mqLogMapper,
                               CaptchaService captchaService) {
        this.templateService = templateService;
        this.inventoryService = inventoryService;
        this.instanceMapper = instanceMapper;
        this.redissonClient = redissonClient;
        this.redisTemplate = redisTemplate;
        this.rocketMQTemplate = rocketMQTemplate;
        this.flowService = flowService;
        this.mqLogMapper = mqLogMapper;
        this.captchaService = captchaService;
    }

    /**
     * 领券核心流程
     */
    public String claim(Long userId, Long templateId, Long activityId) {
        String requestId = generateRequestId(userId, templateId);

        // 1. 模板有效性校验
        CouponTemplate template = templateService.getTemplateById(templateId);
        if (template == null || template.getStatus() != TemplateStatus.ACTIVE.getCode()) {
            throw new IllegalStateException("Template not available");
        }

        // 2. 频率风控
        checkRateLimit(userId);

        // 3. 限领校验
        if (!checkUserLimit(userId, templateId, template.getLimitPerUser())) {
            throw new IllegalStateException("User claim limit reached");
        }

        // 4. 库存扣减
        Integer remain = inventoryService.deductStock(templateId, 1, requestId);
        if (remain == null) {
            throw new IllegalStateException("Stock exhausted");
        }

        // 5. 记录 Redis 流水
        flowService.recordClaimFlow(requestId, templateId, 1);

        // 6. 构建券实例
        CouponInstance instance = buildInstance(userId, templateId, activityId, requestId, template);

        // 7. 保存 MQ 日志（待处理）
        saveMqLog(null, "coupon_instance_create", "", requestId, 0);

        // 8. 发送事务消息
        try {
            Message<CouponInstance> message = MessageBuilder
                    .withPayload(instance)
                    .setHeader("requestId", requestId)
                    .build();

            TransactionSendResult result = rocketMQTemplate.sendMessageInTransaction(
                    "coupon_instance_create", message, requestId);

            if (result.getLocalTransactionState() == LocalTransactionState.COMMIT_MESSAGE) {
                updateMqLogStatus(requestId, 1);
                log.info("Claim success: userId={}, templateId={}, requestId={}, remain={}",
                        userId, templateId, requestId, remain);
            } else {
                inventoryService.rollbackStock(templateId, 1, requestId);
                updateMqLogStatus(requestId, 2, "Transaction not committed: " + result.getLocalTransactionState());
                throw new IllegalStateException("Transaction not committed: " + result.getLocalTransactionState());
            }
        } catch (Exception e) {
            inventoryService.rollbackStock(templateId, 1, requestId);
            updateMqLogStatus(requestId, 2, e.getMessage());
            throw new RuntimeException("MQ transaction failed, stock rolled back", e);
        }

        return requestId;
    }

    /**
     * 频率限制: 用户 1分钟5张，超限时触发验证码
     */
    private void checkRateLimit(Long userId) {
        String key = "rate:user:" + userId;
        RRateLimiter limiter = redissonClient.getRateLimiter(key);
        if (!limiter.isExists()) {
            limiter.trySetRate(RateType.OVERALL, 5, 1, RateIntervalUnit.MINUTES);
        }
        if (!limiter.tryAcquire(1, 3, TimeUnit.SECONDS)) {
            String captcha = captchaService.generateCaptcha(userId);
            log.warn("Rate limit exceeded for user {}, captcha generated: {}", userId, captcha);
            throw new CaptchaRequiredException("Rate limit exceeded, captcha required");
        }
    }

    /**
     * 限领校验: 用户+模板维度
     */
    private boolean checkUserLimit(Long userId, Long templateId, int limitPerUser) {
        int shard = (int) (userId % 256);
        String tableName = String.format("coupon_instance_%02d", shard);
        int count = instanceMapper.countByUserAndTemplate(tableName, userId, templateId);
        return count < limitPerUser;
    }

    private CouponInstance buildInstance(Long userId, Long templateId, Long activityId,
                                          String requestId, CouponTemplate template) {
        CouponInstance instance = new CouponInstance();
        instance.setId(generateSnowflakeId());
        instance.setUserId(userId);
        instance.setTemplateId(templateId);
        instance.setActivityId(activityId);
        instance.setStatus(CouponInstanceStatus.UNUSED.getCode());
        instance.setRequestId(requestId);
        instance.setChannel(activityId != null ? 1 : 0);
        instance.setCreateTime(LocalDateTime.now());
        instance.setUpdateTime(LocalDateTime.now());

        // 计算过期时间
        if (template.getValidType() == 2 && template.getValidDays() != null) {
            instance.setExpireTime(LocalDateTime.now().plusDays(template.getValidDays()));
        } else {
            instance.setExpireTime(template.getEndTime());
        }

        return instance;
    }

    private String generateRequestId(Long userId, Long templateId) {
        return userId + ":" + templateId + ":" + UUID.randomUUID().toString().replace("-", "");
    }

    private long generateSnowflakeId() {
        // 简化版雪花ID，实际生产使用分布式ID生成器
        return System.currentTimeMillis() * 10000 + (long) (Math.random() * 10000);
    }

    private void saveMqLog(String messageId, String topic, String tags, String requestId, int status) {
        CouponMqLog log = new CouponMqLog();
        log.setMessageId(messageId);
        log.setTopic(topic);
        log.setTags(tags);
        log.setRequestId(requestId);
        log.setStatus(status);
        log.setRetryCount(0);
        log.setCreateTime(LocalDateTime.now());
        log.setUpdateTime(LocalDateTime.now());
        mqLogMapper.insert(log);
    }

    private void updateMqLogStatus(String requestId, int status) {
        updateMqLogStatus(requestId, status, null);
    }

    private void updateMqLogStatus(String requestId, int status, String errorMsg) {
        CouponMqLog entity = new CouponMqLog();
        entity.setStatus(status);
        entity.setErrorMsg(errorMsg);
        entity.setUpdateTime(LocalDateTime.now());
        mqLogMapper.update(entity, new QueryWrapper<CouponMqLog>()
                .eq("request_id", requestId)
                .orderByDesc("id")
                .last("LIMIT 1"));
    }
}
