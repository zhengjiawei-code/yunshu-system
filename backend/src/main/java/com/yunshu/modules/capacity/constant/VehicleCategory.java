package com.yunshu.modules.capacity.constant;

/**
 * 车辆类型：1 提货车 / 2 干线车 / 3 送货车。
 */
public final class VehicleCategory {

    public static final int PICKUP = 1;

    public static final int TRUNK = 2;

    public static final int DELIVERY = 3;

    private VehicleCategory() {
    }

    public static boolean isValid(Integer value) {
        return value != null && value >= PICKUP && value <= DELIVERY;
    }

    public static String labelOf(Integer value) {
        if (value == null) {
            return null;
        }
        return switch (value) {
            case PICKUP -> "提货车";
            case TRUNK -> "干线车";
            case DELIVERY -> "送货车";
            default -> null;
        };
    }
}
