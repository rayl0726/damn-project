package meet.coupon.enums;

public enum CouponInstanceStatus {
    UNUSED(0, "未使用"),
    FROZEN(1, "冻结中"),
    USED(2, "已使用"),
    EXPIRED(3, "已过期"),
    REFUNDED(4, "已退回");

    private final int code;
    private final String desc;

    CouponInstanceStatus(int code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public int getCode() { return code; }
    public String getDesc() { return desc; }

    public static CouponInstanceStatus of(int code) {
        for (CouponInstanceStatus status : values()) {
            if (status.code == code) return status;
        }
        return null;
    }
}
