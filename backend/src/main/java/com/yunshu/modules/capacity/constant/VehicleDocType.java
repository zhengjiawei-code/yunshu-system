package com.yunshu.modules.capacity.constant;

import java.util.Locale;

/**
 * 车辆证件类型：驾驶证 / 行驶证 / 营运许可证。前两者分正反面，许可证单面。
 */
public final class VehicleDocType {

    public static final String DRIVER_LICENSE = "DRIVER_LICENSE";

    public static final String VEHICLE_LICENSE = "VEHICLE_LICENSE";

    public static final String TRANSPORT_PERMIT = "TRANSPORT_PERMIT";

    public static final String SIDE_FRONT = "FRONT";

    public static final String SIDE_BACK = "BACK";

    private VehicleDocType() {
    }

    public static boolean isValid(String value) {
        if (value == null) {
            return false;
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        return DRIVER_LICENSE.equals(normalized)
                || VEHICLE_LICENSE.equals(normalized)
                || TRANSPORT_PERMIT.equals(normalized);
    }

    public static String normalize(String value) {
        return value == null ? null : value.trim().toUpperCase(Locale.ROOT);
    }

    public static String normalizeSide(String docType, String side) {
        String normalizedDoc = normalize(docType);
        if (TRANSPORT_PERMIT.equals(normalizedDoc)) {
            return null;
        }
        return side == null ? null : side.trim().toUpperCase(Locale.ROOT);
    }

    public static boolean isValidSide(String docType, String side) {
        String normalizedDoc = normalize(docType);
        if (TRANSPORT_PERMIT.equals(normalizedDoc)) {
            return side == null || side.isBlank();
        }
        String normalizedSide = normalizeSide(docType, side);
        return SIDE_FRONT.equals(normalizedSide) || SIDE_BACK.equals(normalizedSide);
    }

    public static String labelOf(String docType, String side) {
        String normalizedDoc = normalize(docType);
        String normalizedSide = normalizeSide(docType, side);
        String base = switch (normalizedDoc == null ? "" : normalizedDoc) {
            case DRIVER_LICENSE -> "驾驶证";
            case VEHICLE_LICENSE -> "行驶证";
            case TRANSPORT_PERMIT -> "营运许可证";
            default -> "证件";
        };
        if (SIDE_FRONT.equals(normalizedSide)) {
            return base + "（正面）";
        }
        if (SIDE_BACK.equals(normalizedSide)) {
            return base + "（反面）";
        }
        return base;
    }
}
