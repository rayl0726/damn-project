package meet.coupon.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import meet.coupon.entity.CouponInstance;
import meet.coupon.enums.CouponInstanceStatus;
import meet.coupon.mapper.CouponInstanceMapper;
import meet.coupon.service.CouponDelayMessageService;
import meet.coupon.service.CouponInstanceService;
import meet.coupon.service.CouponInventoryService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class CouponInstanceServiceImpl extends ServiceImpl<CouponInstanceMapper, CouponInstance>
        implements CouponInstanceService {

    private static final Logger log = LoggerFactory.getLogger(CouponInstanceServiceImpl.class);

    private final CouponDelayMessageService delayMessageService;
    private final CouponInventoryService inventoryService;

    public CouponInstanceServiceImpl(CouponDelayMessageService delayMessageService,
                                      CouponInventoryService inventoryService) {
        this.delayMessageService = delayMessageService;
        this.inventoryService = inventoryService;
    }

    /**
     * 分表路由：根据 userId % 256 确定表名
     */
    private String getTableName(Long userId) {
        int shard = (int) (userId % 256);
        return String.format("coupon_instance_%02d", shard);
    }

    @Override
    @Transactional
    public boolean createInstance(CouponInstance instance) {
        String tableName = getTableName(instance.getUserId());
        // 幂等校验
        if (baseMapper.existsByRequestId(tableName, instance.getRequestId())) {
            return false;
        }
        return baseMapper.insertWithTable(tableName, instance) > 0;
    }

    @Override
    @Transactional
    public boolean freeze(Long userId, Long instanceId, Long orderId) {
        String tableName = getTableName(userId);
        int updated = baseMapper.updateStatus(tableName, instanceId, userId,
                CouponInstanceStatus.UNUSED.getCode(),
                CouponInstanceStatus.FROZEN.getCode(),
                orderId, LocalDateTime.now());
        if (updated > 0) {
            // 发送延迟消息，20分钟后自动释放冻结
            delayMessageService.sendFreezeReleaseDelay(userId, instanceId, orderId);
        }
        return updated > 0;
    }

    @Override
    @Transactional
    public boolean redeem(Long userId, Long instanceId, Long orderId) {
        String tableName = getTableName(userId);
        int updated = baseMapper.updateStatus(tableName, instanceId, userId,
                CouponInstanceStatus.FROZEN.getCode(),
                CouponInstanceStatus.USED.getCode(),
                orderId, LocalDateTime.now());
        return updated > 0;
    }

    @Override
    @Transactional
    public boolean release(Long userId, Long instanceId) {
        String tableName = getTableName(userId);
        int updated = baseMapper.updateStatusToUnused(tableName, instanceId, userId,
                CouponInstanceStatus.FROZEN.getCode(), LocalDateTime.now());
        return updated > 0;
    }

    @Override
    @Transactional
    public boolean refundByOrder(Long orderId) {
        // 查询所有已使用的券
        List<CouponInstance> usedList = baseMapper.selectByOrderId(orderId, CouponInstanceStatus.USED.getCode());
        if (usedList == null || usedList.isEmpty()) {
            return true;
        }

        for (CouponInstance instance : usedList) {
            String tableName = getTableName(instance.getUserId());
            int updated = baseMapper.updateStatusToRefunded(tableName, instance.getId(), instance.getUserId(),
                    CouponInstanceStatus.USED.getCode(), LocalDateTime.now());
            if (updated > 0) {
                log.info("Refund success: instanceId={}, requestId={}", instance.getId(), instance.getRequestId());
                // 退券成功，回滚库存
                if (instance.getRequestId() != null) {
                    inventoryService.rollbackStock(instance.getTemplateId(), 1, instance.getRequestId());
                }
            } else {
                log.warn("Refund failed for instance {}, may already refunded", instance.getId());
            }
        }
        return true;
    }

    @Override
    public List<CouponInstance> listByUser(Long userId, Integer status) {
        String tableName = getTableName(userId);
        return baseMapper.selectByUser(tableName, userId, status);
    }
}
