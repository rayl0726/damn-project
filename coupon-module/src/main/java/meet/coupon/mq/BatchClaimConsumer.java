package meet.coupon.mq;

import com.fasterxml.jackson.databind.ObjectMapper;
import meet.coupon.service.CouponClaimService;
import org.apache.rocketmq.common.message.MessageExt;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Map;

@Component
@RocketMQMessageListener(
        topic = "coupon_batch_claim",
        consumerGroup = "batch-claim-consumer-group",
        maxReconsumeTimes = 3
)
public class BatchClaimConsumer implements RocketMQListener<MessageExt> {

    private static final Logger log = LoggerFactory.getLogger(BatchClaimConsumer.class);

    private final CouponClaimService claimService;
    private final ObjectMapper objectMapper;

    public BatchClaimConsumer(CouponClaimService claimService, ObjectMapper objectMapper) {
        this.claimService = claimService;
        this.objectMapper = objectMapper;
    }

    @Override
    public void onMessage(MessageExt messageExt) {
        String body = new String(messageExt.getBody(), StandardCharsets.UTF_8);
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> msg = objectMapper.readValue(body, Map.class);
            Long userId = Long.valueOf(msg.get("userId").toString());
            Long templateId = Long.valueOf(msg.get("templateId").toString());
            Long activityId = msg.get("activityId") != null
                    ? Long.valueOf(msg.get("activityId").toString()) : null;

            String requestId = claimService.claim(userId, templateId, activityId);
            log.info("Batch claim success: userId={}, templateId={}, requestId={}", userId, templateId, requestId);
        } catch (Exception e) {
            log.error("Batch claim failed: {}", body, e);
            throw new RuntimeException("Batch claim failed", e);
        }
    }
}
