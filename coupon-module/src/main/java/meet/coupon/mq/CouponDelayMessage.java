package meet.coupon.mq;

import java.io.Serializable;

public class CouponDelayMessage implements Serializable {

    private Long userId;
    private Long instanceId;
    private Long orderId;
    private String action;

    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }

    public Long getInstanceId() { return instanceId; }
    public void setInstanceId(Long instanceId) { this.instanceId = instanceId; }

    public Long getOrderId() { return orderId; }
    public void setOrderId(Long orderId) { this.orderId = orderId; }

    public String getAction() { return action; }
    public void setAction(String action) { this.action = action; }
}
