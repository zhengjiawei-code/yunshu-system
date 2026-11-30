package com.yunshu.modules.transport.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 到货卸车列表查询参数（一行 = 一个子车次）。
 *
 * <p>沿用列表列配置协议：日期/数值区间按 Start/End、Min/Max 传入，
 * 下拉多选逗号分隔，文本匹配方式走 filterModes（JSON）。</p>
 */
@Data
public class UnloadListQuery {

    private int page = 1;

    private int pageSize = 20;

    private String sortBy;

    private String sortOrder;

    private String filterModes;

    /** 顶部关键字：车次号 / 子车次号 / 车次名称 */
    private String keyword;

    private String tripNo;

    private String subTripNo;

    private String tripName;

    private List<Integer> subStatus = new ArrayList<>();

    private List<Integer> tripStatus = new ArrayList<>();

    /** 始发网点 */
    private Long originDeptId;

    /** 目的网点，可多选 */
    private List<Long> destDeptId = new ArrayList<>();

    private String plateNo;

    private String driverName;

    private String driverPhone;

    private String vehicleType;

    private String planDepartStart;

    private String planDepartEnd;

    private String departStart;

    private String departEnd;

    private String planArriveStart;

    private String planArriveEnd;

    private String arriveStart;

    private String arriveEnd;

    private String unloadStart;

    private String unloadEnd;

    private String createStart;

    private String createEnd;

    private String updateStart;

    private String updateEnd;

    private String closeStart;

    private String closeEnd;

    private BigDecimal unitCountMin;

    private BigDecimal unitCountMax;

    private BigDecimal unloadedCountMin;

    private BigDecimal unloadedCountMax;

    private BigDecimal quantityMin;

    private BigDecimal quantityMax;

    private BigDecimal weightMin;

    private BigDecimal weightMax;

    private BigDecimal volumeMin;

    private BigDecimal volumeMax;

    private BigDecimal totalFreightMin;

    private BigDecimal totalFreightMax;

    private BigDecimal totalValidFreightMin;

    private BigDecimal totalValidFreightMax;

    private BigDecimal grossProfitMin;

    private BigDecimal grossProfitMax;

    private BigDecimal totalPrepaidFreightMin;

    private BigDecimal totalPrepaidFreightMax;

    private BigDecimal totalCollectFreightMin;

    private BigDecimal totalCollectFreightMax;

    private BigDecimal totalReturnFreightMin;

    private BigDecimal totalReturnFreightMax;

    private BigDecimal totalMonthlyFreightMin;

    private BigDecimal totalMonthlyFreightMax;

    private BigDecimal vehicleLoadMin;

    private BigDecimal vehicleLoadMax;

    private BigDecimal vehicleVolumeMin;

    private BigDecimal vehicleVolumeMax;

    private BigDecimal arrivalTransportFeeMin;

    private BigDecimal arrivalTransportFeeMax;

    private BigDecimal arrivalUnloadFeeMin;

    private BigDecimal arrivalUnloadFeeMax;

    private BigDecimal arrivalOtherFeeMin;

    private BigDecimal arrivalOtherFeeMax;

    private Integer allocMethod;

    private String arriveByName;

    private String unloadByName;

    private String closeReason;

    private String closeByName;

    private String remark;

    public static UnloadListQuery from(Map<String, String> params) {
        UnloadListQuery query = new UnloadListQuery();
        if (params == null || params.isEmpty()) {
            return query;
        }
        params.forEach((key, value) -> {
            if (key == null || value == null) {
                return;
            }
            String text = value.trim();
            switch (key) {
                case "page" -> query.setPage(parseInt(text, 1));
                case "pageSize" -> query.setPageSize(parseInt(text, 20));
                case "sortBy" -> query.setSortBy(text);
                case "sortOrder" -> query.setSortOrder(text);
                case "filterModes" -> query.setFilterModes(text);
                case "keyword" -> query.setKeyword(text);
                case "tripNo" -> query.setTripNo(text);
                case "subTripNo" -> query.setSubTripNo(text);
                case "tripName" -> query.setTripName(text);
                case "subStatus", "subStatus[]" -> query.setSubStatus(parseInts(text));
                case "tripStatus", "tripStatus[]" -> query.setTripStatus(parseInts(text));
                case "originDeptId" -> query.setOriginDeptId(parseLong(text));
                case "destDeptId", "destDeptId[]" -> query.setDestDeptId(parseLongs(text));
                case "plateNo" -> query.setPlateNo(text);
                case "driverName" -> query.setDriverName(text);
                case "driverPhone" -> query.setDriverPhone(text);
                case "vehicleType" -> query.setVehicleType(text);
                case "planDepartStart" -> query.setPlanDepartStart(text);
                case "planDepartEnd" -> query.setPlanDepartEnd(text);
                case "departStart" -> query.setDepartStart(text);
                case "departEnd" -> query.setDepartEnd(text);
                case "planArriveStart" -> query.setPlanArriveStart(text);
                case "planArriveEnd" -> query.setPlanArriveEnd(text);
                case "arriveStart" -> query.setArriveStart(text);
                case "arriveEnd" -> query.setArriveEnd(text);
                case "unloadStart" -> query.setUnloadStart(text);
                case "unloadEnd" -> query.setUnloadEnd(text);
                case "createStart" -> query.setCreateStart(text);
                case "createEnd" -> query.setCreateEnd(text);
                case "updateStart" -> query.setUpdateStart(text);
                case "updateEnd" -> query.setUpdateEnd(text);
                case "closeStart" -> query.setCloseStart(text);
                case "closeEnd" -> query.setCloseEnd(text);
                case "unitCountMin" -> query.setUnitCountMin(parseDecimal(text));
                case "unitCountMax" -> query.setUnitCountMax(parseDecimal(text));
                case "unloadedCountMin" -> query.setUnloadedCountMin(parseDecimal(text));
                case "unloadedCountMax" -> query.setUnloadedCountMax(parseDecimal(text));
                case "quantityMin" -> query.setQuantityMin(parseDecimal(text));
                case "quantityMax" -> query.setQuantityMax(parseDecimal(text));
                case "weightMin" -> query.setWeightMin(parseDecimal(text));
                case "weightMax" -> query.setWeightMax(parseDecimal(text));
                case "volumeMin" -> query.setVolumeMin(parseDecimal(text));
                case "volumeMax" -> query.setVolumeMax(parseDecimal(text));
                case "totalFreightMin" -> query.setTotalFreightMin(parseDecimal(text));
                case "totalFreightMax" -> query.setTotalFreightMax(parseDecimal(text));
                case "totalValidFreightMin" -> query.setTotalValidFreightMin(parseDecimal(text));
                case "totalValidFreightMax" -> query.setTotalValidFreightMax(parseDecimal(text));
                case "grossProfitMin" -> query.setGrossProfitMin(parseDecimal(text));
                case "grossProfitMax" -> query.setGrossProfitMax(parseDecimal(text));
                case "totalPrepaidFreightMin" -> query.setTotalPrepaidFreightMin(parseDecimal(text));
                case "totalPrepaidFreightMax" -> query.setTotalPrepaidFreightMax(parseDecimal(text));
                case "totalCollectFreightMin" -> query.setTotalCollectFreightMin(parseDecimal(text));
                case "totalCollectFreightMax" -> query.setTotalCollectFreightMax(parseDecimal(text));
                case "totalReturnFreightMin" -> query.setTotalReturnFreightMin(parseDecimal(text));
                case "totalReturnFreightMax" -> query.setTotalReturnFreightMax(parseDecimal(text));
                case "totalMonthlyFreightMin" -> query.setTotalMonthlyFreightMin(parseDecimal(text));
                case "totalMonthlyFreightMax" -> query.setTotalMonthlyFreightMax(parseDecimal(text));
                case "vehicleLoadMin" -> query.setVehicleLoadMin(parseDecimal(text));
                case "vehicleLoadMax" -> query.setVehicleLoadMax(parseDecimal(text));
                case "vehicleVolumeMin" -> query.setVehicleVolumeMin(parseDecimal(text));
                case "vehicleVolumeMax" -> query.setVehicleVolumeMax(parseDecimal(text));
                case "arrivalTransportFeeMin" -> query.setArrivalTransportFeeMin(parseDecimal(text));
                case "arrivalTransportFeeMax" -> query.setArrivalTransportFeeMax(parseDecimal(text));
                case "arrivalUnloadFeeMin" -> query.setArrivalUnloadFeeMin(parseDecimal(text));
                case "arrivalUnloadFeeMax" -> query.setArrivalUnloadFeeMax(parseDecimal(text));
                case "arrivalOtherFeeMin" -> query.setArrivalOtherFeeMin(parseDecimal(text));
                case "arrivalOtherFeeMax" -> query.setArrivalOtherFeeMax(parseDecimal(text));
                case "allocMethod" -> query.setAllocMethod(parseInteger(text));
                case "arriveByName" -> query.setArriveByName(text);
                case "unloadByName" -> query.setUnloadByName(text);
                case "closeReason" -> query.setCloseReason(text);
                case "closeByName" -> query.setCloseByName(text);
                case "remark" -> query.setRemark(text);
                default -> {
                }
            }
        });
        return query;
    }

    private static int parseInt(String value, int fallback) {
        try {
            return Integer.parseInt(value);
        } catch (Exception ex) {
            return fallback;
        }
    }

    private static Long parseLong(String value) {
        try {
            return Long.parseLong(value);
        } catch (Exception ex) {
            return null;
        }
    }

    private static List<Long> parseLongs(String value) {
        List<Long> result = new ArrayList<>();
        if (value == null || value.isBlank()) {
            return result;
        }
        for (String part : value.split("[,，]")) {
            String item = part.trim();
            if (item.isEmpty()) {
                continue;
            }
            try {
                result.add(Long.parseLong(item));
            } catch (NumberFormatException ignored) {
                // 非法网点 ID 忽略
            }
        }
        return result;
    }

    private static BigDecimal parseDecimal(String value) {
        try {
            return new BigDecimal(value);
        } catch (Exception ex) {
            return null;
        }
    }

    private static Integer parseInteger(String value) {
        try {
            return Integer.parseInt(value);
        } catch (Exception ex) {
            return null;
        }
    }

    private static List<Integer> parseInts(String value) {
        List<Integer> result = new ArrayList<>();
        if (value == null || value.isBlank()) {
            return result;
        }
        for (String part : value.split("[,，]")) {
            String item = part.trim();
            if (item.isEmpty()) {
                continue;
            }
            try {
                result.add(Integer.parseInt(item));
            } catch (NumberFormatException ignored) {
                // 非法状态码忽略
            }
        }
        return result;
    }
}
