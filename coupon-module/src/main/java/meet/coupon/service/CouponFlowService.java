package meet.coupon.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.concurrent.TimeUnit;

@Service
public class CouponFlowService {

    private static final Logger log = LoggerFactory.getLogger(CouponFlowService.class);
    private static final String FLOW_KEY_PREFIX = "coupon:flow:";

    private final StringRedisTemplate redisTemplate;

    public CouponFlowService(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public void recordClaimFlow(String requestId, Long templateId, int amount) {
        String key = FLOW_KEY_PREFIX + LocalDate.now().toString();
        String value = "CLAIM:" + templateId + ":" + amount + ":" + System.currentTimeMillis();
        redisTemplate.opsForHash().put(key, requestId, value);
        redisTemplate.expire(key, 7, TimeUnit.DAYS);
        log.debug("Record claim flow: requestId={}, templateId={}", requestId, templateId);
    }

    public boolean hasFlow(String requestId) {
        String key = FLOW_KEY_PREFIX + LocalDate.now().toString();
        return redisTemplate.opsForHash().hasKey(key, requestId);
    }

    public void recordRollbackFlow(String requestId, Long templateId, int amount) {
        String key = FLOW_KEY_PREFIX + LocalDate.now().toString();
        String value = "ROLLBACK:" + templateId + ":" + amount + ":" + System.currentTimeMillis();
        redisTemplate.opsForHash().put(key, requestId, value);
        log.debug("Record rollback flow: requestId={}, templateId={}", requestId, templateId);
    }
}
