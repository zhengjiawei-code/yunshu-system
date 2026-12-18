package com.yunshu.modules.capacity.constant;

import java.util.List;
import java.util.Locale;

/**
 * 准驾车型：固定 A1 / A2 / B1 / B2 / C1 五档。
 */
public final class DriverVehicleClass {

    public static final List<String> OPTIONS = List.of("A1", "A2", "B1", "B2", "C1");

    private DriverVehicleClass() {
    }

    public static String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim().toUpperCase(Locale.ROOT);
    }

    public static boolean isValid(String value) {
        return value == null || OPTIONS.contains(normalize(value));
    }
}
