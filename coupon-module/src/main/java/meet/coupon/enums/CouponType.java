package meet.coupon.enums;

public enum CouponType {
    FULL_REDUCTION(1, "满减券"),
    DISCOUNT(2, "折扣券"),
    DIRECT_REDUCTION(3, "立减券"),
    EXCHANGE(4, "兑换券"),
    SHIPPING(5, "运费券");

    private final int code;
    private final String desc;

    CouponType(int code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public int getCode() { return code; }
    public String getDesc() { return desc; }

    public static CouponType of(int code) {
        for (CouponType type : values()) {
            if (type.code == code) return type;
        }
        return null;
    }
}
