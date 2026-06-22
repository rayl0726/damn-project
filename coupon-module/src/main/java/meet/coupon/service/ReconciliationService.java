package meet.coupon.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import meet.coupon.config.CouponMetrics;
import meet.coupon.entity.CouponMqLog;
import meet.coupon.entity.CouponTemplate;
import meet.coupon.mapper.CouponMqLogMapper;
import meet.coupon.mapper.CouponTemplateMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class ReconciliationService {

    private static final Logger log = LoggerFactory.getLogger(ReconciliationService.class);
    private static final String FLOW_KEY_PREFIX = "coupon:flow:";
    private static final BigDecimal AUTO_REPAIR_THRESHOLD = new BigDecimal("0.001"); // 0.1%
    private static final BigDecimal ALERT_THRESHOLD = new BigDecimal("0.01");       // 1%

    private final StringRedisTemplate redisTemplate;
    private final CouponMqLogMapper mqLogMapper;
    private final CouponTemplateMapper templateMapper;
    private final CouponMetrics couponMetrics;

    public ReconciliationService(StringRedisTemplate redisTemplate,
                                  CouponMqLogMapper mqLogMapper,
                                  CouponTemplateMapper templateMapper,
                                  CouponMetrics couponMetrics) {
        this.redisTemplate = redisTemplate;
        this.mqLogMapper = mqLogMapper;
        this.templateMapper = templateMapper;
        this.couponMetrics = couponMetrics;
    }

    /**
     * 执行三方对账：Redis 流水 vs MQ 日志 vs DB 记录
     */
    public void reconcile() {
        log.info("Starting reconciliation job...");

        // 对账时间窗口：上一小时
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime startTime = now.minusHours(1).withMinute(0).withSecond(0).withNano(0);
        LocalDateTime endTime = startTime.plusHours(1);

        // 1. 统计 Redis 领取流水
        int redisClaimCount = countRedisFlow(startTime, endTime, "CLAIM");
        int redisRollbackCount = countRedisFlow(startTime, endTime, "ROLLBACK");
        int netRedisCount = redisClaimCount - redisRollbackCount;

        // 2. 统计 MQ 消费成功数
        int mqSuccessCount = countMqSuccess(startTime, endTime);
        int mqFailCount = countMqFail(startTime, endTime);

        // 3. 计算差异
        int diff = netRedisCount - mqSuccessCount;
        BigDecimal diffRate = BigDecimal.ZERO;
        if (netRedisCount > 0) {
            diffRate = BigDecimal.valueOf(Math.abs(diff))
                    .divide(BigDecimal.valueOf(netRedisCount), 4, RoundingMode.HALF_UP);
        }

        log.info("Reconciliation result: redisClaim={}, redisRollback={}, netRedis={}, mqSuccess={}, mqFail={}, diff={}, diffRate={}",
                redisClaimCount, redisRollbackCount, netRedisCount, mqSuccessCount, mqFailCount, diff, diffRate);

        // 4. 差异处理
        if (diffRate.compareTo(ALERT_THRESHOLD) >= 0) {
            // 差异 >= 1%，熔断告警
            log.error("ALERT: Reconciliation diff rate >= 1%, diff={}, rate={}", diff, diffRate);
            couponMetrics.setDegradationActive(true);
            // TODO: 发送告警通知（钉钉/企微/邮件）
        } else if (diffRate.compareTo(AUTO_REPAIR_THRESHOLD) >= 0) {
            // 0.1% <= 差异 < 1%，自动修复
            log.warn("AUTO_REPAIR: Reconciliation diff rate >= 0.1%, diff={}, rate={}", diff, diffRate);
            autoRepair(startTime, endTime);
        } else {
            // 差异 < 0.1%，正常
            couponMetrics.setDegradationActive(false);
        }

        // 5. 券实例缺失对账：Redis 有流水但 DB 无实例
        checkMissingInstances(startTime, endTime);

        log.info("Reconciliation job completed.");
    }

    /**
     * 统计 Redis 流水数量
     */
    private int countRedisFlow(LocalDateTime start, LocalDateTime end, String action) {
        String key = FLOW_KEY_PREFIX + LocalDate.now().toString();
        Map<Object, Object> entries = redisTemplate.opsForHash().entries(key);
        int count = 0;
        for (Object value : entries.values()) {
            String val = (String) value;
            if (val.startsWith(action)) {
                String[] parts = val.split(":");
                if (parts.length >= 4) {
                    long ts = Long.parseLong(parts[3]);
                    LocalDateTime time = LocalDateTime.ofInstant(
                            java.time.Instant.ofEpochMilli(ts), java.time.ZoneId.systemDefault());
                    if (!time.isBefore(start) && time.isBefore(end)) {
                        count++;
                    }
                }
            }
        }
        return count;
    }

    private int countMqSuccess(LocalDateTime start, LocalDateTime end) {
        return mqLogMapper.selectCount(new QueryWrapper<CouponMqLog>()
                .eq("status", 1)
                .ge("create_time", start)
                .lt("create_time", end)).intValue();
    }

    private int countMqFail(LocalDateTime start, LocalDateTime end) {
        return mqLogMapper.selectCount(new QueryWrapper<CouponMqLog>()
                .eq("status", 2)
                .ge("create_time", start)
                .lt("create_time", end)).intValue();
    }

    /**
     * 自动修复：对 MQ 消费失败或缺失的记录进行补发
     */
    private void autoRepair(LocalDateTime start, LocalDateTime end) {
        // 查询 MQ 消费失败的记录
        List<CouponMqLog> failLogs = mqLogMapper.selectList(new QueryWrapper<CouponMqLog>()
                .eq("status", 2)
                .ge("create_time", start)
                .lt("create_time", end)
                .last("LIMIT 100"));

        for (CouponMqLog logEntry : failLogs) {
            log.warn("Auto repair: retry requestId={}", logEntry.getRequestId());
            // TODO: 通过 requestId 查询 Redis 流水，重新发送 MQ 或补偿库存
        }
    }

    /**
     * 检查 Redis 有领取流水但 DB 无实例的情况
     */
    private void checkMissingInstances(LocalDateTime start, LocalDateTime end) {
        String key = FLOW_KEY_PREFIX + LocalDate.now().toString();
        Map<Object, Object> entries = redisTemplate.opsForHash().entries(key);

        int missingCount = 0;
        for (Map.Entry<Object, Object> entry : entries.entrySet()) {
            String requestId = (String) entry.getKey();
            String val = (String) entry.getValue();
            if (!val.startsWith("CLAIM")) continue;

            String[] parts = val.split(":");
            if (parts.length < 4) continue;

            long ts = Long.parseLong(parts[3]);
            LocalDateTime time = LocalDateTime.ofInstant(
                    java.time.Instant.ofEpochMilli(ts), java.time.ZoneId.systemDefault());
            if (time.isBefore(start) || time.isAfter(end)) continue;

            // 检查 MQ 日志是否存在成功记录
            int successCount = mqLogMapper.selectCount(new QueryWrapper<CouponMqLog>()
                    .eq("request_id", requestId)
                    .eq("status", 1)).intValue();

            if (successCount == 0) {
                missingCount++;
                log.warn("Missing instance detected: requestId={}", requestId);
                // TODO: 触发补偿机制（重新发送 MQ 或人工介入）
            }
        }

        if (missingCount > 0) {
            log.warn("Total missing instances in window: {}", missingCount);
        }
    }
}
