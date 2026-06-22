package meet.coupon.service;

import com.baomidou.mybatisplus.extension.service.IService;
import meet.coupon.entity.CouponInstance;

import java.util.List;

public interface CouponInstanceService extends IService<CouponInstance> {

    /**
     * 创建券实例（幂等）
     */
    boolean createInstance(CouponInstance instance);

    /**
     * 用户冻结券（下单时）
     */
    boolean freeze(Long userId, Long instanceId, Long orderId);

    /**
     * 核销券（支付成功）
     */
    boolean redeem(Long userId, Long instanceId, Long orderId);

    /**
     * 释放冻结券（支付超时）
     */
    boolean release(Long userId, Long instanceId);

    /**
     * 整单退券
     */
    boolean refundByOrder(Long orderId);

    /**
     * 查询用户券列表
     */
    List<CouponInstance> listByUser(Long userId, Integer status);
}
