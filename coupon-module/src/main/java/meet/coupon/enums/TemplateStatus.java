package meet.coupon.enums;

public enum TemplateStatus {
    PENDING(0, "待发放"),
    ACTIVE(1, "发放中"),
    PAUSED(2, "已暂停"),
    ENDED(3, "已结束"),
    CANCELLED(4, "已作废");

    private final int code;
    private final String desc;

    TemplateStatus(int code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public int getCode() { return code; }
    public String getDesc() { return desc; }

    public static TemplateStatus of(int code) {
        for (TemplateStatus status : values()) {
            if (status.code == code) return status;
        }
        return null;
    }

    /**
     * 状态机校验: 从当前状态是否可以转换到目标状态
     */
    public boolean canTransitionTo(TemplateStatus target) {
        return switch (this) {
            case PENDING -> target == ACTIVE || target == CANCELLED;
            case ACTIVE -> target == PAUSED || target == ENDED || target == CANCELLED;
            case PAUSED -> target == ACTIVE || target == ENDED || target == CANCELLED;
            case ENDED, CANCELLED -> false;
        };
    }
}
