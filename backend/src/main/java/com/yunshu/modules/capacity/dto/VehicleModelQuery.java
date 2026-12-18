package com.yunshu.modules.capacity.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;

/** 车型列表查询；兼容列表表头 f_ 前缀筛选参数 */
@Data
public class VehicleModelQuery {

    /** 导出选中项：勾选记录 id 集合；非空时仅查询这些记录（优先于其它筛选） */
    private java.util.List<Long> ids;

    private String keyword;

    private String modelName;

    private String remark;

    private String updateByName;

    private Long deptId;

    private Integer usageScope;

    private Boolean status;

    private BigDecimal lengthMMin;

    private BigDecimal lengthMMax;

    /** 修改时间起始（含）；来自表头 f_updateTime=起始~结束，仅日期时取当日 00:00:00 */
    private LocalDateTime updateTimeStart;

    /** 修改时间结束（含）；仅日期时取当日 23:59:59 */
    private LocalDateTime updateTimeEnd;

    private String sortBy;

    private String sortOrder;

    private Integer pageNum;

    private Integer pageSize;

    public static VehicleModelQuery from(Map<String, String> params) {
        VehicleModelQuery query = new VehicleModelQuery();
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
                case "modelName" -> query.setModelName(text);
                case "remark" -> query.setRemark(text);
                case "updateByName" -> query.setUpdateByName(text);
                case "deptId", "deptName" -> query.setDeptId(parseLong(text));
                case "usageScope", "usageScopeText" -> query.setUsageScope(parseInt(text));
                case "status" -> query.setStatus(parseBoolean(text));
                case "lengthMMin" -> query.setLengthMMin(parseDecimal(text));
                case "lengthMMax" -> query.setLengthMMax(parseDecimal(text));
                case "updateTimeStart" -> query.setUpdateTimeStart(parseStart(text));
                case "updateTimeEnd" -> query.setUpdateTimeEnd(parseEnd(text));
                default -> {
                    if (text.contains("~")) {
                        String[] range = text.split("~", -1);
                        if (range.length == 2) {
                            if ("lengthM".equals(key)) {
                                query.setLengthMMin(parseDecimal(range[0]));
                                query.setLengthMMax(parseDecimal(range[1]));
                            } else if ("updateTime".equals(key)) {
                                query.setUpdateTimeStart(parseStart(range[0]));
                                query.setUpdateTimeEnd(parseEnd(range[1]));
                            }
                        }
                    }
                }
            }
        });
        return query;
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

    private static BigDecimal parseDecimal(String value) {
        try {
            return value == null || value.isBlank() ? null : new BigDecimal(value);
        } catch (Exception ex) {
            return null;
        }
    }

    /** 起始日：仅日期取 00:00:00，带时分秒按 yyyy-MM-dd HH:mm:ss 解析 */
    private static LocalDateTime parseStart(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String text = value.trim();
        try {
            return text.length() <= 10
                    ? LocalDate.parse(text).atStartOfDay()
                    : LocalDateTime.parse(text, DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        } catch (Exception ex) {
            return null;
        }
    }

    /** 结束日：仅日期取当日 23:59:59，保证「当日包含」 */
    private static LocalDateTime parseEnd(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String text = value.trim();
        try {
            return text.length() <= 10
                    ? LocalDate.parse(text).atTime(23, 59, 59)
                    : LocalDateTime.parse(text, DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        } catch (Exception ex) {
            return null;
        }
    }
}
