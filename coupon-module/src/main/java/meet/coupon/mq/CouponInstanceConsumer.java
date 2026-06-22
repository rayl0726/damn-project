package meet.coupon.mq;

import com.fasterxml.jackson.databind.ObjectMapper;
import meet.coupon.entity.CouponInstance;
import meet.coupon.entity.CouponMqLog;
import meet.coupon.mapper.CouponMqLogMapper;
import meet.coupon.service.CouponInstanceService;
import org.apache.rocketmq.common.message.MessageExt;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

@Component
@RocketMQMessageListener(
        topic = "coupon_instance_create",
        consumerGroup = "coupon-instance-consumer-group",
        maxReconsumeTimes = 3
)
public class CouponInstanceConsumer implements RocketMQListener<MessageExt> {

    private static final Logger log = LoggerFactory.getLogger(CouponInstanceConsumer.class);

    private final CouponInstanceService instanceService;
    private final ObjectMapper objectMapper;
    private final CouponMqLogMapper mqLogMapper;

    public CouponInstanceConsumer(CouponInstanceService instanceService,
                                   ObjectMapper objectMapper,
                                   CouponMqLogMapper mqLogMapper) {
        this.instanceService = instanceService;
        this.objectMapper = objectMapper;
        this.mqLogMapper = mqLogMapper;
    }

    @Override
    public void onMessage(MessageExt messageExt) {
        String body = new String(messageExt.getBody(), StandardCharsets.UTF_8);
        CouponInstance instance;
        try {
            instance = objectMapper.readValue(body, CouponInstance.class);
        } catch (Exception e) {
            log.error("Deserialize failed: {}", body, e);
            return;
        }

        String msgId = messageExt.getMsgId();
        String requestId = instance.getRequestId();

        log.info("Consuming coupon instance create: msgId={}, requestId={}, userId={}, templateId={}",
                msgId, requestId, instance.getUserId(), instance.getTemplateId());

        // 记录 MQ 消费日志
        saveMqLog(msgId, "coupon_instance_create", "", requestId, 0);

        try {
            boolean success = instanceService.createInstance(instance);
            if (!success) {
                log.warn("Duplicate coupon instance: requestId={}", requestId);
            }
            updateMqLogStatus(requestId, 1);
        } catch (Exception e) {
            log.error("Failed to create coupon instance: requestId={}", requestId, e);
            updateMqLogStatus(requestId, 2, e.getMessage());
            throw new RuntimeException("Create instance failed", e);
        }
    }

    private void saveMqLog(String messageId, String topic, String tags, String requestId, int status) {
        CouponMqLog mqLog = new CouponMqLog();
        mqLog.setMessageId(messageId);
        mqLog.setTopic(topic);
        mqLog.setTags(tags);
        mqLog.setRequestId(requestId);
        mqLog.setStatus(status);
        mqLog.setRetryCount(0);
        mqLog.setCreateTime(LocalDateTime.now());
        mqLog.setUpdateTime(LocalDateTime.now());
        mqLogMapper.insert(mqLog);
    }

    private void updateMqLogStatus(String requestId, int status) {
        updateMqLogStatus(requestId, status, null);
    }

    private void updateMqLogStatus(String requestId, int status, String errorMsg) {
        CouponMqLog entity = new CouponMqLog();
        entity.setStatus(status);
        entity.setErrorMsg(errorMsg);
        entity.setUpdateTime(LocalDateTime.now());
        // 更新该 requestId 最新的一条记录
        mqLogMapper.update(entity, new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<CouponMqLog>()
                .eq("request_id", requestId)
                .orderByDesc("id")
                .last("LIMIT 1"));
    }
}
