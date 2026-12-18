package com.yunshu.modules.capacity.constant;

import java.util.Locale;

/**
 * 运力证件/照片类型（统一登记在 sys_vehicle_file）：
 * 驾驶证、行驶证分正反面；营运许可证单面；车辆照片分车头/车尾/整车；身份证分正反面。
 */
public final class VehicleDocType {

    /** 驾驶证：车辆档案历史数据与司机档案共用 */
    public static final String DRIVER_LICENSE = "DRIVER_LICENSE";

    public static final String VEHICLE_LICENSE = "VEHICLE_LICENSE";

    public static final String TRANSPORT_PERMIT = "TRANSPORT_PERMIT";

    /** 身份证：仅司机档案使用 */
    public static final String DRIVER_ID_CARD = "DRIVER_ID_CARD";

    /** 车辆照片：车头/车尾/整车 */
    public static final String VEHICLE_PHOTO = "VEHICLE_PHOTO";

    public static final String SIDE_FRONT = "FRONT";

    public static final String SIDE_BACK = "BACK";

    public static final String SIDE_FULL = "FULL";

    private VehicleDocType() {
    }

    public static boolean isValid(String value) {
        if (value == null) {
            return false;
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        return DRIVER_LICENSE.equals(normalized)
                || VEHICLE_LICENSE.equals(normalized)
                || TRANSPORT_PERMIT.equals(normalized)
                || DRIVER_ID_CARD.equals(normalized)
                || VEHICLE_PHOTO.equals(normalized);
    }

    public static String normalize(String value) {
        return value == null ? null : value.trim().toUpperCase(Locale.ROOT);
    }

    /** 司机档案文件落盘目录与车辆文件区分：driver / vehicle */
    public static boolean isDriverDoc(String docType) {
        String normalized = normalize(docType);
        return DRIVER_LICENSE.equals(normalized) || DRIVER_ID_CARD.equals(normalized);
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
        if (VEHICLE_PHOTO.equals(normalizedDoc)) {
            return SIDE_FRONT.equals(normalizedSide)
                    || SIDE_BACK.equals(normalizedSide)
                    || SIDE_FULL.equals(normalizedSide);
        }
        return SIDE_FRONT.equals(normalizedSide) || SIDE_BACK.equals(normalizedSide);
    }

    public static String labelOf(String docType, String side) {
        String normalizedDoc = normalize(docType);
        String normalizedSide = normalizeSide(docType, side);
        if (VEHICLE_PHOTO.equals(normalizedDoc)) {
            return switch (normalizedSide == null ? "" : normalizedSide) {
                case SIDE_FRONT -> "车头照片";
                case SIDE_BACK -> "车尾照片";
                case SIDE_FULL -> "整车照片";
                default -> "车辆照片";
            };
        }
        String base = switch (normalizedDoc == null ? "" : normalizedDoc) {
            case DRIVER_LICENSE -> "驾驶证";
            case VEHICLE_LICENSE -> "行驶证";
            case TRANSPORT_PERMIT -> "营运许可证";
            case DRIVER_ID_CARD -> "身份证";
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
