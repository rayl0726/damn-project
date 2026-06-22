package meet.coupon.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import meet.coupon.entity.CouponTemplate;
import meet.coupon.enums.TemplateStatus;
import meet.coupon.mapper.CouponTemplateMapper;
import meet.coupon.service.CouponTemplateService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.CachePut;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.concurrent.TimeUnit;

@Service
public class CouponTemplateServiceImpl extends ServiceImpl<CouponTemplateMapper, CouponTemplate>
        implements CouponTemplateService {

    private static final Logger log = LoggerFactory.getLogger(CouponTemplateServiceImpl.class);

    private static final int STOCK_SLOT_COUNT = 1024;
    private static final String CACHE_NAME = "couponTemplate";
    private static final String REDIS_KEY_PREFIX = "coupon:template:";
    private static final String REDIS_STOCK_PREFIX = "coupon_stock:";

    private final StringRedisTemplate redisTemplate;

    public CouponTemplateServiceImpl(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @Override
    @Transactional
    public Long createTemplate(CouponTemplate template) {
        template.setStatus(TemplateStatus.PENDING.getCode());
        save(template);

        // 初始化 Redis 分段库存
        initSegmentedStock(template.getId(), template.getTotalStock());

        return template.getId();
    }

    /**
     * 初始化 1024 个 slot 的分段库存
     */
    private void initSegmentedStock(Long templateId, int totalStock) {
        int base = totalStock / STOCK_SLOT_COUNT;
        int remainder = totalStock % STOCK_SLOT_COUNT;

        for (int i = 0; i < STOCK_SLOT_COUNT; i++) {
            int slotStock = base + (i < remainder ? 1 : 0);
            String key = REDIS_STOCK_PREFIX + templateId + ":" + i;
            redisTemplate.opsForValue().set(key, String.valueOf(slotStock));
        }

        // 记录总库存 Hash
        String totalKey = "coupon_stock_total:" + templateId;
        redisTemplate.opsForValue().set(totalKey, String.valueOf(totalStock));

        log.info("Template {} initialized with {} slots, total stock {}", templateId, STOCK_SLOT_COUNT, totalStock);
    }

    @Override
    @Transactional
    @CacheEvict(value = CACHE_NAME, key = "#id")
    public boolean transitionStatus(Long id, int targetStatus) {
        CouponTemplate template = getById(id);
        if (template == null) {
            return false;
        }

        TemplateStatus current = TemplateStatus.of(template.getStatus());
        TemplateStatus target = TemplateStatus.of(targetStatus);

        if (current == null || target == null || !current.canTransitionTo(target)) {
            throw new IllegalStateException(
                    "Invalid status transition: " + current + " -> " + target);
        }

        int updated = baseMapper.updateStatus(id, current.getCode(), target.getCode());
        return updated > 0;
    }

    @Cacheable(value = CACHE_NAME, key = "#templateId", unless = "#result == null")
    public CouponTemplate getTemplateById(Long templateId) {
        return super.getById(templateId);
    }

    @Override
    @CachePut(value = CACHE_NAME, key = "#templateId")
    public void preloadTemplateCache(Long templateId) {
        // 触发 @CachePut 自动缓存
    }

    @Override
    public List<CouponTemplate> listActiveTemplates() {
        return lambdaQuery()
                .eq(CouponTemplate::getStatus, TemplateStatus.ACTIVE.getCode())
                .list();
    }
}
