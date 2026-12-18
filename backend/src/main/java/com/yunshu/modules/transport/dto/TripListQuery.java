package com.yunshu.modules.transport.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 车次列表查询参数。日期/区间按 start/end 传入，状态多选逗号分隔。
 */
@Data
public class TripListQuery {

    /** 导出选中项：勾选记录 id 集合；非空时仅查询这些记录（优先于其它筛选） */
    private java.util.List<Long> ids;

    private int page = 1;

    private int pageSize = 20;

    private String sortBy;

    private String sortOrder;

    private String filterModes;

    private String tripNo;

    /** 顶部关键字：多字段模糊匹配 车次编号/车次名称/车牌号/司机 */
    private String keyword;

    private String tripName;

    private List<Integer> status = new ArrayList<>();

    private Long originDeptId;

    /** 目的网点可多选，逗号分隔 */
    private List<Long> destDeptId = new ArrayList<>();

    private String plateNo;

    private String driverName;

    private String vehicleType;

    private String planDepartStart;

    private String planDepartEnd;

    private String departStart;

    private String departEnd;

    private String planArriveStart;

    private String planArriveEnd;

    private String actualArriveStart;

    private String actualArriveEnd;

    private String createStart;

    private String createEnd;

    private BigDecimal totalQuantityMin;

    private BigDecimal totalQuantityMax;

    private BigDecimal totalWeightMin;

    private BigDecimal totalWeightMax;

    private BigDecimal totalVolumeMin;

    private BigDecimal totalVolumeMax;

    private BigDecimal loadRateWeightMin;

    private BigDecimal loadRateWeightMax;

    private BigDecimal totalFreightMin;

    private BigDecimal totalFreightMax;

    private BigDecimal totalValidFreightMin;

    private BigDecimal totalValidFreightMax;

    private BigDecimal grossProfitMin;

    private BigDecimal grossProfitMax;

    private String driverPhone;

    private BigDecimal vehicleLoadMin;

    private BigDecimal vehicleLoadMax;

    private BigDecimal vehicleVolumeMin;

    private BigDecimal vehicleVolumeMax;

    private BigDecimal loadRateVolumeMin;

    private BigDecimal loadRateVolumeMax;

    private BigDecimal totalPrepaidFreightMin;

    private BigDecimal totalPrepaidFreightMax;

    private BigDecimal totalCollectFreightMin;

    private BigDecimal totalCollectFreightMax;

    private BigDecimal totalReturnFreightMin;

    private BigDecimal totalReturnFreightMax;

    private BigDecimal totalMonthlyFreightMin;

    private BigDecimal totalMonthlyFreightMax;

    private BigDecimal totalRebateMin;

    private BigDecimal totalRebateMax;

    private Integer allocMethod;

    private BigDecimal prepaidTransportFeeMin;

    private BigDecimal prepaidTransportFeeMax;

    private BigDecimal returnTransportFeeMin;

    private BigDecimal returnTransportFeeMax;

    private BigDecimal arrivalTransportFeeMin;

    private BigDecimal arrivalTransportFeeMax;

    private BigDecimal prepaidOilCardFeeMin;

    private BigDecimal prepaidOilCardFeeMax;

    private BigDecimal wholeWeighingFeeMin;

    private BigDecimal wholeWeighingFeeMax;

    private BigDecimal wholeInsuranceFeeMin;

    private BigDecimal wholeInsuranceFeeMax;

    private BigDecimal bulkLoadFeeMin;

    private BigDecimal bulkLoadFeeMax;

    private BigDecimal bulkUnloadFeeMin;

    private BigDecimal bulkUnloadFeeMax;

    private BigDecimal bulkOtherFeeMin;

    private BigDecimal bulkOtherFeeMax;

    private BigDecimal arrivalUnloadFeeMin;

    private BigDecimal arrivalUnloadFeeMax;

    private BigDecimal arrivalOtherFeeMin;

    private BigDecimal arrivalOtherFeeMax;

    private BigDecimal totalCostFeeMin;

    private BigDecimal totalCostFeeMax;

    private BigDecimal totalPickupCostMin;

    private BigDecimal totalPickupCostMax;

    private BigDecimal totalDeliveryFeeMin;

    private BigDecimal totalDeliveryFeeMax;

    private BigDecimal totalTransferFeeMin;

    private BigDecimal totalTransferFeeMax;

    private String createByName;

    private String updateStart;

    private String updateEnd;

    private String updateByName;

    private String closeReason;

    private String closeStart;

    private String closeEnd;

    private String closeByName;

    private String remark;

    public static TripListQuery from(Map<String, String> params) {
        TripListQuery query = new TripListQuery();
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
                case "tripNo" -> query.setTripNo(text);
                case "keyword" -> query.setKeyword(text);
                case "tripName" -> query.setTripName(text);
                case "status", "status[]" -> query.setStatus(parseInts(text));
                case "originDeptId" -> query.setOriginDeptId(parseLong(text));
                case "destDeptId" -> query.setDestDeptId(parseLongs(text));
                case "plateNo" -> query.setPlateNo(text);
                case "driverName" -> query.setDriverName(text);
                case "vehicleType" -> query.setVehicleType(text);
                case "planDepartStart" -> query.setPlanDepartStart(text);
                case "planDepartEnd" -> query.setPlanDepartEnd(text);
                case "departStart" -> query.setDepartStart(text);
                case "departEnd" -> query.setDepartEnd(text);
                case "planArriveStart" -> query.setPlanArriveStart(text);
                case "planArriveEnd" -> query.setPlanArriveEnd(text);
                case "actualArriveStart" -> query.setActualArriveStart(text);
                case "actualArriveEnd" -> query.setActualArriveEnd(text);
                case "createStart" -> query.setCreateStart(text);
                case "createEnd" -> query.setCreateEnd(text);
                case "totalQuantityMin" -> query.setTotalQuantityMin(parseDecimal(text));
                case "totalQuantityMax" -> query.setTotalQuantityMax(parseDecimal(text));
                case "totalWeightMin" -> query.setTotalWeightMin(parseDecimal(text));
                case "totalWeightMax" -> query.setTotalWeightMax(parseDecimal(text));
                case "totalVolumeMin" -> query.setTotalVolumeMin(parseDecimal(text));
                case "totalVolumeMax" -> query.setTotalVolumeMax(parseDecimal(text));
                case "loadRateWeightMin" -> query.setLoadRateWeightMin(parseDecimal(text));
                case "loadRateWeightMax" -> query.setLoadRateWeightMax(parseDecimal(text));
                case "totalFreightMin" -> query.setTotalFreightMin(parseDecimal(text));
                case "totalFreightMax" -> query.setTotalFreightMax(parseDecimal(text));
                case "totalValidFreightMin" -> query.setTotalValidFreightMin(parseDecimal(text));
                case "totalValidFreightMax" -> query.setTotalValidFreightMax(parseDecimal(text));
                case "grossProfitMin" -> query.setGrossProfitMin(parseDecimal(text));
                case "grossProfitMax" -> query.setGrossProfitMax(parseDecimal(text));
                case "driverPhone" -> query.setDriverPhone(text);
                case "vehicleLoadMin" -> query.setVehicleLoadMin(parseDecimal(text));
                case "vehicleLoadMax" -> query.setVehicleLoadMax(parseDecimal(text));
                case "vehicleVolumeMin" -> query.setVehicleVolumeMin(parseDecimal(text));
                case "vehicleVolumeMax" -> query.setVehicleVolumeMax(parseDecimal(text));
                case "loadRateVolumeMin" -> query.setLoadRateVolumeMin(parseDecimal(text));
                case "loadRateVolumeMax" -> query.setLoadRateVolumeMax(parseDecimal(text));
                case "totalPrepaidFreightMin" -> query.setTotalPrepaidFreightMin(parseDecimal(text));
                case "totalPrepaidFreightMax" -> query.setTotalPrepaidFreightMax(parseDecimal(text));
                case "totalCollectFreightMin" -> query.setTotalCollectFreightMin(parseDecimal(text));
                case "totalCollectFreightMax" -> query.setTotalCollectFreightMax(parseDecimal(text));
                case "totalReturnFreightMin" -> query.setTotalReturnFreightMin(parseDecimal(text));
                case "totalReturnFreightMax" -> query.setTotalReturnFreightMax(parseDecimal(text));
                case "totalMonthlyFreightMin" -> query.setTotalMonthlyFreightMin(parseDecimal(text));
                case "totalMonthlyFreightMax" -> query.setTotalMonthlyFreightMax(parseDecimal(text));
                case "totalRebateMin" -> query.setTotalRebateMin(parseDecimal(text));
                case "totalRebateMax" -> query.setTotalRebateMax(parseDecimal(text));
                case "allocMethod" -> query.setAllocMethod(parseInteger(text));
                case "prepaidTransportFeeMin" -> query.setPrepaidTransportFeeMin(parseDecimal(text));
                case "prepaidTransportFeeMax" -> query.setPrepaidTransportFeeMax(parseDecimal(text));
                case "returnTransportFeeMin" -> query.setReturnTransportFeeMin(parseDecimal(text));
                case "returnTransportFeeMax" -> query.setReturnTransportFeeMax(parseDecimal(text));
                case "arrivalTransportFeeMin" -> query.setArrivalTransportFeeMin(parseDecimal(text));
                case "arrivalTransportFeeMax" -> query.setArrivalTransportFeeMax(parseDecimal(text));
                case "prepaidOilCardFeeMin" -> query.setPrepaidOilCardFeeMin(parseDecimal(text));
                case "prepaidOilCardFeeMax" -> query.setPrepaidOilCardFeeMax(parseDecimal(text));
                case "wholeWeighingFeeMin" -> query.setWholeWeighingFeeMin(parseDecimal(text));
                case "wholeWeighingFeeMax" -> query.setWholeWeighingFeeMax(parseDecimal(text));
                case "wholeInsuranceFeeMin" -> query.setWholeInsuranceFeeMin(parseDecimal(text));
                case "wholeInsuranceFeeMax" -> query.setWholeInsuranceFeeMax(parseDecimal(text));
                case "bulkLoadFeeMin" -> query.setBulkLoadFeeMin(parseDecimal(text));
                case "bulkLoadFeeMax" -> query.setBulkLoadFeeMax(parseDecimal(text));
                case "bulkUnloadFeeMin" -> query.setBulkUnloadFeeMin(parseDecimal(text));
                case "bulkUnloadFeeMax" -> query.setBulkUnloadFeeMax(parseDecimal(text));
                case "bulkOtherFeeMin" -> query.setBulkOtherFeeMin(parseDecimal(text));
                case "bulkOtherFeeMax" -> query.setBulkOtherFeeMax(parseDecimal(text));
                case "arrivalUnloadFeeMin" -> query.setArrivalUnloadFeeMin(parseDecimal(text));
                case "arrivalUnloadFeeMax" -> query.setArrivalUnloadFeeMax(parseDecimal(text));
                case "arrivalOtherFeeMin" -> query.setArrivalOtherFeeMin(parseDecimal(text));
                case "arrivalOtherFeeMax" -> query.setArrivalOtherFeeMax(parseDecimal(text));
                case "totalCostFeeMin" -> query.setTotalCostFeeMin(parseDecimal(text));
                case "totalCostFeeMax" -> query.setTotalCostFeeMax(parseDecimal(text));
                case "totalPickupCostMin" -> query.setTotalPickupCostMin(parseDecimal(text));
                case "totalPickupCostMax" -> query.setTotalPickupCostMax(parseDecimal(text));
                case "totalDeliveryFeeMin" -> query.setTotalDeliveryFeeMin(parseDecimal(text));
                case "totalDeliveryFeeMax" -> query.setTotalDeliveryFeeMax(parseDecimal(text));
                case "totalTransferFeeMin" -> query.setTotalTransferFeeMin(parseDecimal(text));
                case "totalTransferFeeMax" -> query.setTotalTransferFeeMax(parseDecimal(text));
                case "createByName" -> query.setCreateByName(text);
                case "updateStart" -> query.setUpdateStart(text);
                case "updateEnd" -> query.setUpdateEnd(text);
                case "updateByName" -> query.setUpdateByName(text);
                case "closeReason" -> query.setCloseReason(text);
                case "closeStart" -> query.setCloseStart(text);
                case "closeEnd" -> query.setCloseEnd(text);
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
