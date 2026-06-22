package meet.coupon.service;

import meet.coupon.dto.BatchClaimRequest;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;

@Service
public class BatchClaimService {

    private static final Logger log = LoggerFactory.getLogger(BatchClaimService.class);
    private static final String BATCH_CLAIM_TOPIC = "coupon_batch_claim";

    private final RocketMQTemplate rocketMQTemplate;

    public BatchClaimService(RocketMQTemplate rocketMQTemplate) {
        this.rocketMQTemplate = rocketMQTemplate;
    }

    /**
     * 批量发券：将用户列表拆分为单条 MQ 消息异步处理
     */
    public void batchClaim(BatchClaimRequest request) {
        if (request.getUserIds() == null || request.getUserIds().isEmpty()) {
            throw new IllegalArgumentException("User ID list is empty");
        }

        for (Long userId : request.getUserIds()) {
            Map<String, Object> msg = new HashMap<>();
            msg.put("userId", userId);
            msg.put("templateId", request.getTemplateId());
            msg.put("activityId", request.getActivityId());
            rocketMQTemplate.syncSend(BATCH_CLAIM_TOPIC,
                    MessageBuilder.withPayload(msg).build());
        }

        log.info("Batch claim submitted: templateId={}, userCount={}",
                request.getTemplateId(), request.getUserIds().size());
    }
}
