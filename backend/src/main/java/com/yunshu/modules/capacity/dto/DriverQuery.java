package com.yunshu.modules.capacity.dto;

import lombok.Data;

import java.util.List;
import java.util.Map;

/** 司机列表查询；兼容列表表头 f_ 前缀筛选参数 */
@Data
public class DriverQuery {

    /** 导出选中项：勾选记录 id 集合；非空时仅查询这些记录（优先于其它筛选） */
    private List<Long> ids;

    private String keyword;

    private String driverName;

    private String driverPhone;

    private String idCardNo;

    private String vehicleClass;

    private String updateByName;

    private Integer usageScope;

    private Boolean status;

    private Long deptId;

    private String licenseExpiryStart;

    private String licenseExpiryEnd;

    private String sortBy;

    private String sortOrder;

    private Integer pageNum;

    private Integer pageSize;

    public static DriverQuery from(Map<String, String> params) {
        DriverQuery query = new DriverQuery();
        if (params == null || params.isEmpty()) {
            return query;
        }
        params.forEach((rawKey, value) -> {
            if (rawKey == null || value == null) {
                return;
            }
            String key = rawKey.startsWith("f_") ? rawKey.substring(2) : rawKey;
            String text = value.trim();
            switch (key) {
                case "page", "pageNum" -> query.setPageNum(parseInt(text));
                case "pageSize" -> query.setPageSize(parseInt(text));
                case "sortBy" -> query.setSortBy(text);
                case "sortOrder" -> query.setSortOrder(text);
                case "keyword" -> query.setKeyword(text);
                case "driverName" -> query.setDriverName(text);
                case "driverPhone" -> query.setDriverPhone(text);
                case "idCardNo" -> query.setIdCardNo(text);
                case "vehicleClass" -> query.setVehicleClass(text);
                case "updateByName" -> query.setUpdateByName(text);
                case "usageScope", "usageScopeText" -> query.setUsageScope(parseInt(text));
                case "deptId", "deptName" -> query.setDeptId(parseLong(text));
                case "status" -> query.setStatus(parseBoolean(text));
                case "licenseExpiryDate" -> applyDateRange(query, text);
                default -> {
                }
            }
        });
        return query;
    }

    private static void applyDateRange(DriverQuery query, String text) {
        if (text == null || text.isBlank()) {
            return;
        }
        String[] range = text.split("~", -1);
        query.setLicenseExpiryStart(blankToNull(range[0]));
        query.setLicenseExpiryEnd(range.length > 1 ? blankToNull(range[1]) : null);
    }

    private static String blankToNull(String value) {
        if (value == null) {
            return null;
        }
        String text = value.trim();
        return text.isEmpty() ? null : text;
    }

    private static Integer parseInt(String value) {
        try {
            return Integer.parseInt(value);
        } catch (Exception ex) {
            return null;
        }
    }

    private static Long parseLong(String value) {
        try {
            return Long.parseLong(value);
        } catch (Exception ex) {
            return null;
        }
    }

    private static Boolean parseBoolean(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return "true".equalsIgnoreCase(value) || "1".equals(value);
    }
}
