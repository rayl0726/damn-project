package meet.coupon.service;

import meet.coupon.mq.CouponDelayMessage;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.stereotype.Service;

@Service
public class CouponDelayMessageService {

    private static final Logger log = LoggerFactory.getLogger(CouponDelayMessageService.class);

    // RocketMQ 延迟级别映射：15 = 20分钟（最接近15分钟的官方级别）
    private static final int FREEZE_RELEASE_DELAY_LEVEL = 15;

    private final RocketMQTemplate rocketMQTemplate;

    public CouponDelayMessageService(RocketMQTemplate rocketMQTemplate) {
        this.rocketMQTemplate = rocketMQTemplate;
    }

    /**
     * 发送冻结释放延迟消息（20分钟后自动释放）
     */
    public void sendFreezeReleaseDelay(Long userId, Long instanceId, Long orderId) {
        CouponDelayMessage message = new CouponDelayMessage();
        message.setUserId(userId);
        message.setInstanceId(instanceId);
        message.setOrderId(orderId);
        message.setAction("RELEASE");

        try {
            org.springframework.messaging.Message<CouponDelayMessage> msg = MessageBuilder
                    .withPayload(message)
                    .setHeader("DELAY", FREEZE_RELEASE_DELAY_LEVEL)
                    .build();
            rocketMQTemplate.syncSendDelayTimeSeconds(
                    "coupon_delay_release",
                    msg,
                    5000
            );
            log.info("Freeze release delay message sent: userId={}, instanceId={}, orderId={}",
                    userId, instanceId, orderId);
        } catch (Exception e) {
            log.error("Failed to send freeze release delay message: userId={}, instanceId={}",
                    userId, instanceId, e);
            throw new RuntimeException("Send delay message failed", e);
        }
    }

    /**
     * 发送券过期提醒延迟消息
     */
    public void sendExpireNotifyDelay(Long userId, Long instanceId, long delaySeconds) {
        CouponDelayMessage message = new CouponDelayMessage();
        message.setUserId(userId);
        message.setInstanceId(instanceId);
        message.setAction("EXPIRE_NOTIFY");

        try {
            // 使用 RocketMQ 延迟级别，根据 delaySeconds 选择最接近的级别
            int level = selectDelayLevel(delaySeconds);
            org.springframework.messaging.Message<CouponDelayMessage> msg = MessageBuilder
                    .withPayload(message)
                    .setHeader("DELAY", level)
                    .build();
            rocketMQTemplate.syncSendDelayTimeSeconds(
                    "coupon_delay_release",
                    msg,
                    5000
            );
            log.info("Expire notify delay message sent: userId={}, instanceId={}, level={}",
                    userId, instanceId, level);
        } catch (Exception e) {
            log.error("Failed to send expire notify delay message: userId={}, instanceId={}",
                    userId, instanceId, e);
        }
    }

    private int selectDelayLevel(long delaySeconds) {
        // RocketMQ 官方延迟级别：1s 5s 10s 30s 1m 2m 3m 4m 5m 6m 7m 8m 9m 10m 20m 30m 1h 2h
        long[] levels = {1, 5, 10, 30, 60, 120, 180, 240, 300, 360, 420, 480, 540, 600, 1200, 1800, 3600, 7200};
        for (int i = 0; i < levels.length; i++) {
            if (delaySeconds <= levels[i]) {
                return i + 1;
            }
        }
        return 18;
    }
}
