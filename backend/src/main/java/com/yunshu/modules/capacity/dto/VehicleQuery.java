package com.yunshu.modules.capacity.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.util.Map;

/** 车辆列表查询；兼容列表表头 f_ 前缀筛选参数 */
@Data
public class VehicleQuery {

    /** 导出选中项：勾选记录 id 集合；非空时仅查询这些记录（优先于其它筛选） */
    private java.util.List<Long> ids;

    private String keyword;

    private String plateNo;

    private String vehicleType;

    private String driverName;

    private String remark;

    private String updateByName;

    private Integer vehicleCategory;

    private Boolean status;

    private Integer fleetOwnership;

    private Integer usageScope;

    private Long deptId;

    private BigDecimal vehicleLoadMin;

    private BigDecimal vehicleLoadMax;

    private BigDecimal vehicleVolumeMin;

    private BigDecimal vehicleVolumeMax;

    private BigDecimal modelLengthMin;

    private BigDecimal modelLengthMax;

    private String sortBy;

    private String sortOrder;

    private Integer pageNum;

    private Integer pageSize;

    public static VehicleQuery from(Map<String, String> params) {
        VehicleQuery query = new VehicleQuery();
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
                case "plateNo" -> query.setPlateNo(text);
                case "vehicleType", "modelName" -> query.setVehicleType(text);
                case "driverName" -> query.setDriverName(text);
                case "remark" -> query.setRemark(text);
                case "updateByName" -> query.setUpdateByName(text);
                case "vehicleCategory" -> query.setVehicleCategory(parseInt(text));
                case "status" -> query.setStatus(parseBoolean(text));
                case "fleetOwnership", "fleetOwnershipText" -> query.setFleetOwnership(parseInt(text));
                case "usageScope", "usageScopeText" -> query.setUsageScope(parseInt(text));
                case "deptId", "deptName" -> query.setDeptId(parseLong(text));
                case "vehicleLoadMin" -> query.setVehicleLoadMin(parseDecimal(text));
                case "vehicleLoadMax" -> query.setVehicleLoadMax(parseDecimal(text));
                case "vehicleVolumeMin" -> query.setVehicleVolumeMin(parseDecimal(text));
                case "vehicleVolumeMax" -> query.setVehicleVolumeMax(parseDecimal(text));
                case "modelLengthMMin" -> query.setModelLengthMin(parseDecimal(text));
                case "modelLengthMMax" -> query.setModelLengthMax(parseDecimal(text));
                default -> {
                    if (text.contains("~")) {
                        String[] range = text.split("~", -1);
                        if (range.length == 2) {
                            switch (key) {
                                case "vehicleLoad" -> {
                                    query.setVehicleLoadMin(parseDecimal(range[0]));
                                    query.setVehicleLoadMax(parseDecimal(range[1]));
                                }
                                case "vehicleVolume" -> {
                                    query.setVehicleVolumeMin(parseDecimal(range[0]));
                                    query.setVehicleVolumeMax(parseDecimal(range[1]));
                                }
                                case "modelLengthM" -> {
                                    query.setModelLengthMin(parseDecimal(range[0]));
                                    query.setModelLengthMax(parseDecimal(range[1]));
                                }
                                default -> {
                                }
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
}
