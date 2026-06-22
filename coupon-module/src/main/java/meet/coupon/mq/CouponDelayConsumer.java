package meet.coupon.mq;

import meet.coupon.service.CouponInstanceService;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
@RocketMQMessageListener(
        topic = "coupon_delay_release",
        consumerGroup = "coupon-delay-consumer-group"
)
public class CouponDelayConsumer implements RocketMQListener<CouponDelayMessage> {

    private static final Logger log = LoggerFactory.getLogger(CouponDelayConsumer.class);

    private final CouponInstanceService instanceService;

    public CouponDelayConsumer(CouponInstanceService instanceService) {
        this.instanceService = instanceService;
    }

    @Override
    public void onMessage(CouponDelayMessage message) {
        log.info("Delay message received: action={}, userId={}, instanceId={}, orderId={}",
                message.getAction(), message.getUserId(), message.getInstanceId(), message.getOrderId());

        if ("RELEASE".equals(message.getAction())) {
            boolean released = instanceService.release(message.getUserId(), message.getInstanceId());
            if (released) {
                log.info("Freeze released successfully: instanceId={}", message.getInstanceId());
            } else {
                log.warn("Freeze release failed or already released: instanceId={}", message.getInstanceId());
            }
        } else if ("EXPIRE_NOTIFY".equals(message.getAction())) {
            log.info("Expire notify: instanceId={}", message.getInstanceId());
            // TODO: 发送过期提醒 Push
        }
    }
}
