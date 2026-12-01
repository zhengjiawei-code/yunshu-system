package com.yunshu.modules.capacity.constant;

/**
 * 车队归属：1 自有车 / 2 外调车。
 */
public final class FleetOwnership {

    public static final int SELF = 1;

    public static final int EXTERNAL = 2;

    private FleetOwnership() {
    }

    public static boolean isValid(Integer value) {
        return value != null && value >= SELF && value <= EXTERNAL;
    }

    public static String labelOf(Integer value) {
        if (value == null) {
            return null;
        }
        return switch (value) {
            case SELF -> "自有车";
            case EXTERNAL -> "外调车";
            default -> null;
        };
    }
}
