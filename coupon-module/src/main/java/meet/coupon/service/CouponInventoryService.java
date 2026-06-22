package meet.coupon.service;

import meet.coupon.config.RedissonConfig;
import meet.coupon.entity.CouponTemplate;
import org.redisson.api.RedissonClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

@Service
public class CouponInventoryService {

    private static final Logger log = LoggerFactory.getLogger(CouponInventoryService.class);
    private static final int STOCK_SLOT_COUNT = 1024;
    private static final String REDIS_STOCK_PREFIX = "coupon_stock:";

    private final RedissonClient redissonClient;
    private final StringRedisTemplate redisTemplate;
    private final RedissonConfig.StockLuaScripts stockLuaScripts;
    private final CouponTemplateService templateService;

    public CouponInventoryService(RedissonClient redissonClient,
                                   StringRedisTemplate redisTemplate,
                                   RedissonConfig.StockLuaScripts stockLuaScripts,
                                   CouponTemplateService templateService) {
        this.redissonClient = redissonClient;
        this.redisTemplate = redisTemplate;
        this.stockLuaScripts = stockLuaScripts;
        this.templateService = templateService;
    }

    /**
     * 扣减库存 - 随机选 slot，最多重试 3 次
     * @return 成功返回剩余库存，失败返回 null
     */
    public Integer deductStock(Long templateId, int amount, String requestId) {
        for (int attempt = 0; attempt < 3; attempt++) {
            int slot = ThreadLocalRandom.current().nextInt(STOCK_SLOT_COUNT);
            String stockKey = REDIS_STOCK_PREFIX + templateId + ":" + slot;

            Long remain = stockLuaScripts.deductStock(stockKey, String.valueOf(templateId), amount);
            log.debug("Deduct stock template={}, slot={}, remain={}", templateId, slot, remain);

            if (remain != null && remain >= 0) {
                // 记录 slot 信息，用于退券时精确回滚
                if (requestId != null) {
                    redisTemplate.opsForValue().set(
                            "coupon_claim_slot:" + requestId,
                            templateId + ":" + slot,
                            7, TimeUnit.DAYS
                    );
                }
                return remain.intValue();
            }
        }
        return null;
    }

    /**
     * 回滚库存 - 通过 requestId 精确回滚到对应的 slot
     */
    public boolean rollbackStock(Long templateId, int amount, String requestId) {
        String slotInfo = redisTemplate.opsForValue().get("coupon_claim_slot:" + requestId);
        if (slotInfo != null) {
            String[] parts = slotInfo.split(":");
            if (parts.length == 2) {
                int slot = Integer.parseInt(parts[1]);
                String stockKey = REDIS_STOCK_PREFIX + templateId + ":" + slot;
                Long result = stockLuaScripts.rollbackStock(stockKey, String.valueOf(templateId), amount, requestId);
                if (result != null && (result == 1 || result == 0)) {
                    log.info("Rollback stock template={}, slot={}, amount={}, requestId={}", templateId, slot, amount, requestId);
                    return true;
                }
            }
        }
        // 兜底：遍历所有 slot 尝试回滚
        for (int slot = 0; slot < STOCK_SLOT_COUNT; slot++) {
            String stockKey = REDIS_STOCK_PREFIX + templateId + ":" + slot;
            Long result = stockLuaScripts.rollbackStock(stockKey, String.valueOf(templateId), amount, requestId);
            if (result != null && result == 1) {
                log.info("Rollback stock (fallback) template={}, slot={}, amount={}", templateId, slot, amount);
                return true;
            }
            if (result != null && result == 0) {
                return true; // 已回滚（幂等）
            }
        }
        return false;
    }

    /**
     * 查询实时剩余库存
     */
    public int getRemainingStock(Long templateId) {
        String totalKey = "coupon_stock_total:" + templateId;
        String value = redisTemplate.opsForValue().get(totalKey);
        return value != null ? Integer.parseInt(value) : 0;
    }

    /**
     * 查询单个 slot 库存
     */
    public int getSlotStock(Long templateId, int slot) {
        String key = REDIS_STOCK_PREFIX + templateId + ":" + slot;
        String value = redisTemplate.opsForValue().get(key);
        return value != null ? Integer.parseInt(value) : 0;
    }

    /**
     * 库存预热：将模板总库存均匀分配到 1024 个 slot
     */
    public void initStock(Long templateId) {
        CouponTemplate template = templateService.getById(templateId);
        if (template == null || template.getTotalStock() == null) {
            throw new IllegalStateException("Template not found or stock not set");
        }
        int totalStock = template.getTotalStock();
        int base = totalStock / STOCK_SLOT_COUNT;
        int remainder = totalStock % STOCK_SLOT_COUNT;

        for (int slot = 0; slot < STOCK_SLOT_COUNT; slot++) {
            int stock = base + (slot < remainder ? 1 : 0);
            String stockKey = REDIS_STOCK_PREFIX + templateId + ":" + slot;
            redisTemplate.opsForValue().set(stockKey, String.valueOf(stock));
        }

        String totalKey = "coupon_stock_total:" + templateId;
        redisTemplate.opsForValue().set(totalKey, String.valueOf(totalStock));
        log.info("Stock initialized for template {}, total={}", templateId, totalStock);
    }
}
