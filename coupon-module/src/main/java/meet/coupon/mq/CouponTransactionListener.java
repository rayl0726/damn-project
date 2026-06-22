package meet.coupon.mq;

import meet.coupon.mapper.CouponInstanceMapper;
import meet.coupon.service.CouponFlowService;
import org.apache.rocketmq.spring.annotation.RocketMQTransactionListener;
import org.apache.rocketmq.spring.core.RocketMQLocalTransactionListener;
import org.apache.rocketmq.spring.core.RocketMQLocalTransactionState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.Message;
import org.springframework.stereotype.Component;

@Component
@RocketMQTransactionListener(rocketMQTemplateBeanName = "rocketMQTemplate")
public class CouponTransactionListener implements RocketMQLocalTransactionListener {

    private static final Logger log = LoggerFactory.getLogger(CouponTransactionListener.class);

    private final CouponFlowService flowService;
    private final CouponInstanceMapper instanceMapper;

    public CouponTransactionListener(CouponFlowService flowService,
                                      CouponInstanceMapper instanceMapper) {
        this.flowService = flowService;
        this.instanceMapper = instanceMapper;
    }

    @Override
    public RocketMQLocalTransactionState executeLocalTransaction(Message msg, Object arg) {
        String requestId = (String) arg;
        try {
            if (flowService.hasFlow(requestId)) {
                log.info("Transaction COMMIT: requestId={}", requestId);
                return RocketMQLocalTransactionState.COMMIT;
            }
            log.warn("Transaction ROLLBACK: no flow found for requestId={}", requestId);
            return RocketMQLocalTransactionState.ROLLBACK;
        } catch (Exception e) {
            log.error("Transaction UNKNOWN: exception for requestId={}", requestId, e);
            return RocketMQLocalTransactionState.UNKNOWN;
        }
    }

    @Override
    public RocketMQLocalTransactionState checkLocalTransaction(Message msg) {
        String requestId = (String) msg.getHeaders().get("requestId");
        if (requestId == null) {
            log.warn("CheckLocalTransaction: requestId is null in message headers");
            return RocketMQLocalTransactionState.ROLLBACK;
        }

        try {
            Long userId = parseUserIdFromRequestId(requestId);
            String tableName = getTableName(userId);
            boolean exists = instanceMapper.existsByRequestId(tableName, requestId);
            if (exists) {
                log.info("CheckLocalTransaction COMMIT: requestId={}", requestId);
                return RocketMQLocalTransactionState.COMMIT;
            }
            log.warn("CheckLocalTransaction ROLLBACK: instance not found for requestId={}", requestId);
            return RocketMQLocalTransactionState.ROLLBACK;
        } catch (Exception e) {
            log.error("CheckLocalTransaction UNKNOWN: exception for requestId={}", requestId, e);
            return RocketMQLocalTransactionState.UNKNOWN;
        }
    }

    private Long parseUserIdFromRequestId(String requestId) {
        String[] parts = requestId.split(":");
        return Long.parseLong(parts[0]);
    }

    private String getTableName(Long userId) {
        int shard = (int) (userId % 256);
        return String.format("coupon_instance_%02d", shard);
    }
}
