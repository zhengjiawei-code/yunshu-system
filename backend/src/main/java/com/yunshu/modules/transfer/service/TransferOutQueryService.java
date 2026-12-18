package com.yunshu.modules.transfer.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yunshu.common.datascope.DataScopeContext;
import com.yunshu.common.filter.TextFilterMode;
import com.yunshu.modules.delivery.dto.DispatchArrivalDTO;
import com.yunshu.modules.operation.constant.WaybillEnums;
import com.yunshu.modules.operation.entity.BizWaybill;
import com.yunshu.modules.operation.mapper.BizWaybillMapper;
import com.yunshu.modules.transfer.dto.TransferOutListQuery;
import com.yunshu.modules.transfer.entity.BizTransferRecord;
import com.yunshu.modules.transfer.mapper.BizTransferRecordMapper;
import com.yunshu.modules.transfer.mapper.TransferOutListMapper;
import com.yunshu.modules.transfer.vo.TransferOutPageVO;
import com.yunshu.modules.transport.service.FeeLedgerService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 货物转出列表查询。
 * 固定口径：路由末端=2 外转，且
 * (状态=120 到站待转 && 外转状态 in (0,2)) 或 (状态=130 已签收 && 外转状态=3)。
 * 承运商/外转单号/转出时间/签收等记录表字段先查记录表得到 waybill_id，再给主查询加 IN，
 * 避免 WHERE 子查询；费用只在台账读取，不做筛选排序。
 */
@Service
@RequiredArgsConstructor
public class TransferOutQueryService {

    private static final int MAX_PAGE_SIZE = 100;

    private static final String DEFAULT_SORT_COLUMN = "create_time";

    private static final int ROUTE_TRANSFER = WaybillEnums.RouteEndType.TRANSFER.getCode();

    private static final int WAIT_TRANSFER = WaybillEnums.Status.ARRIVED_WAIT_TRANSFER.getCode();

    private static final int SIGNED = WaybillEnums.Status.SIGNED.getCode();

    private static final int TRANSFER_WAITING = 0;

    private static final int TRANSFER_DONE = 2;

    private static final int TRANSFER_SIGNED = 3;

    private final BizWaybillMapper waybillMapper;

    private final BizTransferRecordMapper recordMapper;

    private final TransferOutListMapper listMapper;

    private final FeeLedgerService feeLedger;

    /** 主表列筛选白名单 */
    private static final Map<String, FilterField> FILTER_FIELDS = buildFilterFields();

    /** 记录表文本筛选白名单：前端列 key -> 记录表列 */
    private static final Map<String, String> RECORD_TEXT_FIELDS = Map.of(
            "carrierName", "carrier_name",
            "carrierContact", "carrier_contact",
            "carrierPhone", "carrier_phone",
            "transferNo", "transfer_no",
            "transferRemark", "transfer_remark",
            "signName", "sign_name");

    /** 记录表时间筛选白名单 */
    private static final Map<String, String> RECORD_DATE_FIELDS = Map.of(
            "transferTime", "transfer_time",
            "signTime", "sign_time");

    /** 排序白名单：只允许主表列 */
    private static final Map<String, String> SORT_FIELDS = buildSortFields();

    private static final String[][] SUMMARY_FIELDS = {
            {"quantity", "quantity"},
            {"weight", "weight"},
            {"volume", "volume"}
    };

    public TransferOutPageVO page(TransferOutListQuery query) {
        int pageNum = query.getPage() < 1 ? 1 : query.getPage();
        int pageSize = query.getPageSize() < 1 ? 20 : Math.min(query.getPageSize(), MAX_PAGE_SIZE);
        Map<String, TextFilterMode> modes = TextFilterMode.parse(query.getFilterModes());

        QueryWrapper<BizWaybill> wrapper = listWrapper(query, modes);
        if (wrapper == null) {
            TransferOutPageVO empty = new TransferOutPageVO();
            empty.setData(List.of());
            empty.setTotal(0);
            empty.setPage(pageNum);
            empty.setPageSize(pageSize);
            empty.setSummary(zeroSummary());
            return empty;
        }
        applySort(wrapper, query.getSortBy(), query.getSortOrder());

        Page<BizWaybill> page = waybillMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
        List<BizWaybill> records = page.getRecords();
        enrich(records);

        TransferOutPageVO vo = new TransferOutPageVO();
        vo.setData(records);
        vo.setTotal(page.getTotal());
        vo.setPage(pageNum);
        vo.setPageSize(pageSize);
        vo.setSummary(summary(query));
        return vo;
    }

    /** 导出用：当前筛选全量（不分页），ids 非空时只取勾选记录 */
    public List<BizWaybill> listAll(TransferOutListQuery query) {
        Map<String, TextFilterMode> modes = TextFilterMode.parse(query.getFilterModes());
        QueryWrapper<BizWaybill> wrapper = listWrapper(query, modes);
        if (wrapper == null) {
            return List.of();
        }
        applySort(wrapper, query.getSortBy(), query.getSortOrder());
        List<BizWaybill> records = waybillMapper.selectList(wrapper);
        enrich(records);
        return records;
    }

    /**
     * 列表与导出共用的筛选条件：固定口径 + 列筛选 + 记录表筛选 + 勾选 ids。
     * 记录表筛选无命中时返回 null，调用方直接给出空结果。
     */
    private QueryWrapper<BizWaybill> listWrapper(TransferOutListQuery query, Map<String, TextFilterMode> modes) {
        QueryWrapper<BizWaybill> wrapper = fixedWrapper();
        applyFilters(wrapper, query.getFilters(), modes);
        List<Long> recordMatchedIds = recordMatchedIds(query.getFilters(), modes);
        if (recordMatchedIds != null) {
            if (recordMatchedIds.isEmpty()) {
                return null;
            }
            wrapper.in("id", recordMatchedIds);
        }
        List<Long> arriveMatchedIds = arriveMatchedIds(query.getFilters());
        if (arriveMatchedIds != null) {
            if (arriveMatchedIds.isEmpty()) {
                return null;
            }
            wrapper.in("id", arriveMatchedIds);
        }
        if (query.getIds() != null && !query.getIds().isEmpty()) {
            wrapper.in("id", query.getIds());
        }
        return wrapper;
    }

    /** 固定筛选条件：路由末端=外转；120 待转/已转出，或 130 已签收且外转状态=已签收 */
    private QueryWrapper<BizWaybill> fixedWrapper() {
        QueryWrapper<BizWaybill> wrapper = new QueryWrapper<>();
        wrapper.eq("route_end_type", ROUTE_TRANSFER)
                .and(w -> w.eq("status", WAIT_TRANSFER)
                        .in("transfer_status", TRANSFER_WAITING, TRANSFER_DONE)
                        .or()
                        .eq("status", SIGNED)
                        .eq("transfer_status", TRANSFER_SIGNED));
        return wrapper;
    }

    private void enrich(List<BizWaybill> records) {
        List<Long> ids = idsOf(records);
        if (ids.isEmpty()) {
            return;
        }
        Map<Long, BizTransferRecord> recordMap = new LinkedHashMap<>();
        for (BizTransferRecord record : recordMapper.selectList(new QueryWrapper<BizTransferRecord>()
                .in("waybill_id", ids)
                .in("record_status", 0, 1))) {
            recordMap.put(record.getWaybillId(), record);
        }
        Map<Long, Map<String, BigDecimal>> costs = feeLedger.waybillDirectCosts(ids);
        Map<Long, LocalDateTime> arrivals = latestArrivals(ids);

        for (BizWaybill record : records) {
            BizTransferRecord transfer = recordMap.get(record.getId());
            if (transfer != null) {
                record.setCarrierName(transfer.getCarrierName());
                record.setCarrierContact(transfer.getCarrierContact());
                record.setCarrierPhone(transfer.getCarrierPhone());
                record.setTransferNo(transfer.getTransferNo());
                record.setTransferTime(transfer.getTransferTime());
                record.setTransferRemark(transfer.getTransferRemark());
                record.setRecordStatus(transfer.getRecordStatus());
                record.setSignName(transfer.getSignName());
                record.setSignTime(transfer.getSignTime());
            }
            Map<String, BigDecimal> amounts = costs.get(record.getId());
            if (amounts != null) {
                record.setTransferFee(amounts.get(FeeLedgerService.TRANSFER_FEE));
                record.setTransferDeliveryFee(amounts.get(FeeLedgerService.TRANSFER_DELIVERY_FEE));
            }
            record.setArriveTime(arrivals.get(record.getId()));
        }
    }

    private Map<Long, LocalDateTime> latestArrivals(List<Long> ids) {
        return DataScopeContext.runAsSystem(() -> {
            Map<Long, LocalDateTime> map = new LinkedHashMap<>();
            for (DispatchArrivalDTO item : listMapper.selectLatestArrival(ids)) {
                if (item.getWaybillId() != null) {
                    map.put(item.getWaybillId(), item.getArriveTime());
                }
            }
            return map;
        });
    }

    private List<Long> idsOf(List<BizWaybill> records) {
        if (records == null || records.isEmpty()) {
            return List.of();
        }
        return records.stream()
                .map(BizWaybill::getId)
                .filter(Objects::nonNull)
                .toList();
    }

    /**
     * 记录表字段先查 waybill_id 集合；无记录表筛选返回 null 表示“不限制”。
     * 有筛选但无命中返回空集合，调用方直接返回空页。
     */
    private List<Long> recordMatchedIds(Map<String, String> filters, Map<String, TextFilterMode> modes) {
        if (filters == null || filters.isEmpty()) {
            return null;
        }
        QueryWrapper<BizTransferRecord> wrapper = new QueryWrapper<>();
        wrapper.in("record_status", 0, 1);
        boolean used = false;
        for (Map.Entry<String, String> entry : RECORD_TEXT_FIELDS.entrySet()) {
            String raw = trimToNull(filters.get(entry.getKey()));
            if (raw == null) {
                continue;
            }
            applyRecordText(wrapper, entry.getValue(), raw, TextFilterMode.modeOf(modes, entry.getKey()));
            used = true;
        }
        for (Map.Entry<String, String> entry : RECORD_DATE_FIELDS.entrySet()) {
            String raw = trimToNull(filters.get(entry.getKey()));
            if (raw == null) {
                continue;
            }
            applyRecordDateRange(wrapper, entry.getValue(), raw);
            used = true;
        }
        if (!used) {
            return null;
        }
        wrapper.select("waybill_id");
        List<Long> ids = new ArrayList<>();
        for (BizTransferRecord record : recordMapper.selectList(wrapper)) {
            if (record.getWaybillId() != null) {
                ids.add(record.getWaybillId());
            }
        }
        return ids;
    }

    /**
     * 表头「到站时间」筛选：运单表无该字段，先按车次目的网点到站时间取运单 ID。
     * 未使用该筛选时返回 null（与 recordMatchedIds 语义一致：null=不筛，空集合=无命中）。
     */
    private List<Long> arriveMatchedIds(Map<String, String> filters) {
        String raw = filters == null ? null : filters.get("arriveTime");
        if (!StringUtils.hasText(raw) || !raw.contains("~")) {
            return null;
        }
        String[] parts = raw.split("~", -1);
        if (parts.length != 2) {
            return null;
        }
        LocalDateTime start = parseStart(parts[0].trim());
        LocalDateTime end = parseEnd(parts[1].trim());
        if (start == null && end == null) {
            return null;
        }
        return DataScopeContext.runAsSystem(
                () -> listMapper.selectWaybillIdsByArriveRange(start, end));
    }

    private void applyRecordText(QueryWrapper<BizTransferRecord> wrapper, String column, String raw,
                                 TextFilterMode mode) {
        TextFilterMode effective = mode == null ? TextFilterMode.LIKE : mode;
        switch (effective) {
            case EXACT -> wrapper.eq(column, raw);
            case NE -> wrapper.ne(column, raw);
            case LEFT -> wrapper.likeRight(column, raw);
            case RIGHT -> wrapper.likeLeft(column, raw);
            case BATCH -> {
                List<String> values = TextFilterMode.batchValues(raw);
                if (!values.isEmpty()) {
                    wrapper.in(column, values);
                }
            }
            default -> wrapper.like(column, raw);
        }
    }

    private void applyRecordDateRange(QueryWrapper<BizTransferRecord> wrapper, String column, String raw) {
        String[] parts = raw.split("~", -1);
        if (parts.length != 2) {
            return;
        }
        LocalDateTime start = parseStart(parts[0].trim());
        LocalDateTime end = parseEnd(parts[1].trim());
        if (start != null) {
            wrapper.ge(column, start);
        }
        if (end != null) {
            wrapper.le(column, end);
        }
    }

    private void applyFilters(QueryWrapper<BizWaybill> wrapper, Map<String, String> filters,
                              Map<String, TextFilterMode> modes) {
        applyFilters(wrapper, filters, modes, "");
    }

    /** prefix 用于 JOIN 查询时给运单列加别名（如 w.），普通单表查询传空串 */
    private void applyFilters(QueryWrapper<BizWaybill> wrapper, Map<String, String> filters,
                              Map<String, TextFilterMode> modes, String prefix) {
        if (filters == null || filters.isEmpty()) {
            return;
        }
        filters.forEach((key, value) -> {
            FilterField field = FILTER_FIELDS.get(key);
            if (field == null || !StringUtils.hasText(value)) {
                return;
            }
            String raw = value.trim();
            String column = prefix + field.column();
            switch (field.type()) {
                case TEXT -> applyText(wrapper, column, raw, TextFilterMode.modeOf(modes, key));
                case ENUM_MULTI -> applyMulti(wrapper, column, raw);
                case NUMBER_RANGE -> applyNumberRange(wrapper, column, raw);
                case DATETIME_RANGE -> applyDateRange(wrapper, column, raw);
                default -> {
                }
            }
        });
    }

    private void applyText(QueryWrapper<BizWaybill> wrapper, String column, String raw, TextFilterMode mode) {
        TextFilterMode effective = mode == null ? TextFilterMode.LIKE : mode;
        switch (effective) {
            case EXACT -> wrapper.eq(column, raw);
            case NE -> wrapper.ne(column, raw);
            case LEFT -> wrapper.likeRight(column, raw);
            case RIGHT -> wrapper.likeLeft(column, raw);
            case BATCH -> {
                List<String> values = TextFilterMode.batchValues(raw);
                if (!values.isEmpty()) {
                    wrapper.in(column, values);
                }
            }
            default -> wrapper.like(column, raw);
        }
    }

    private void applyMulti(QueryWrapper<BizWaybill> wrapper, String column, String raw) {
        List<Integer> values = new ArrayList<>();
        for (String part : raw.split("[,，]")) {
            String item = part.trim();
            if (item.isEmpty()) {
                continue;
            }
            try {
                values.add(Integer.parseInt(item));
            } catch (NumberFormatException ignored) {
                // 非法码值忽略，避免整页报错
            }
        }
        if (!values.isEmpty()) {
            wrapper.in(column, values);
        }
    }

    private void applyNumberRange(QueryWrapper<BizWaybill> wrapper, String column, String raw) {
        if (!raw.contains("~")) {
            wrapper.eq(column, new BigDecimal(raw));
            return;
        }
        String[] parts = raw.split("~", -1);
        String min = parts.length > 0 ? parts[0].trim() : "";
        String max = parts.length > 1 ? parts[1].trim() : "";
        if (!min.isEmpty()) {
            wrapper.ge(column, new BigDecimal(min));
        }
        if (!max.isEmpty()) {
            wrapper.le(column, new BigDecimal(max));
        }
    }

    private void applyDateRange(QueryWrapper<BizWaybill> wrapper, String column, String raw) {
        String[] parts = raw.split("~", -1);
        if (parts.length != 2) {
            return;
        }
        LocalDateTime start = parseStart(parts[0].trim());
        LocalDateTime end = parseEnd(parts[1].trim());
        if (start != null) {
            wrapper.ge(column, start);
        }
        if (end != null) {
            wrapper.le(column, end);
        }
    }

    private void applySort(QueryWrapper<BizWaybill> wrapper, String sortBy, String sortOrder) {
        String column = StringUtils.hasText(sortBy) ? SORT_FIELDS.get(sortBy.trim()) : null;
        boolean asc = "asc".equalsIgnoreCase(sortOrder == null ? "" : sortOrder.trim());
        if (column == null) {
            wrapper.orderByDesc(DEFAULT_SORT_COLUMN);
        } else {
            wrapper.orderBy(true, asc, column);
        }
        wrapper.orderByDesc("id");
    }

    private Map<String, BigDecimal> summary(TransferOutListQuery query) {
        Map<String, BigDecimal> summary = new LinkedHashMap<>(sqlSummary(query));
        BigDecimal transferFee = BigDecimal.ZERO;
        BigDecimal deliveryFee = BigDecimal.ZERO;
        QueryWrapper<BizWaybill> feeWrapper = feeSummaryWrapper(query);
        if (feeWrapper != null) {
            String segment = feeWrapper.getCustomSqlSegment();
            String onExtra = segment.replaceFirst("^\\s*WHERE\\s*", "");
            Map<String, Object> row = listMapper.selectTransferFeeSummary(onExtra, feeWrapper);
            if (row != null) {
                transferFee = toDecimal(row.get("transfer_fee"));
                deliveryFee = toDecimal(row.get("transfer_delivery_fee"));
            }
        }
        summary.put("transferFee", transferFee);
        summary.put("transferDeliveryFee", deliveryFee);
        summary.put("transferTotal", transferFee.add(deliveryFee));
        return summary;
    }

    /** 与列表筛选一致的运单条件（列名加 w.），费用条件固定在 JOIN 后的 WHERE */
    private QueryWrapper<BizWaybill> feeSummaryWrapper(TransferOutListQuery query) {
        Map<String, TextFilterMode> modes = TextFilterMode.parse(query.getFilterModes());
        QueryWrapper<BizWaybill> wrapper = new QueryWrapper<>();
        wrapper.apply("f.row_type = 2 AND f.fee_level = 1 AND f.fee_status = 1 AND f.deleted = 0")
                .apply("w.deleted = 0")
                .eq("w.route_end_type", ROUTE_TRANSFER)
                .and(w -> w.eq("w.status", WAIT_TRANSFER)
                        .in("w.transfer_status", TRANSFER_WAITING, TRANSFER_DONE)
                        .or()
                        .eq("w.status", SIGNED)
                        .eq("w.transfer_status", TRANSFER_SIGNED));
        List<Long> recordMatchedIds = recordMatchedIds(query.getFilters(), modes);
        if (recordMatchedIds != null) {
            if (recordMatchedIds.isEmpty()) {
                return null;
            }
            wrapper.in("w.id", recordMatchedIds);
        }
        List<Long> arriveMatchedIds = arriveMatchedIds(query.getFilters());
        if (arriveMatchedIds != null) {
            if (arriveMatchedIds.isEmpty()) {
                return null;
            }
            wrapper.in("w.id", arriveMatchedIds);
        }
        applyFilters(wrapper, query.getFilters(), modes, "w.");
        return wrapper;
    }

    private Map<String, BigDecimal> sqlSummary(TransferOutListQuery query) {
        Map<String, TextFilterMode> modes = TextFilterMode.parse(query.getFilterModes());
        QueryWrapper<BizWaybill> wrapper = fixedWrapper();
        applyFilters(wrapper, query.getFilters(), modes);
        List<Long> recordMatchedIds = recordMatchedIds(query.getFilters(), modes);
        if (recordMatchedIds != null) {
            if (recordMatchedIds.isEmpty()) {
                return zeroSummary();
            }
            wrapper.in("id", recordMatchedIds);
        }
        List<Long> arriveMatchedIds = arriveMatchedIds(query.getFilters());
        if (arriveMatchedIds != null) {
            if (arriveMatchedIds.isEmpty()) {
                return zeroSummary();
            }
            wrapper.in("id", arriveMatchedIds);
        }
        String[] selects = new String[SUMMARY_FIELDS.length];
        for (int i = 0; i < SUMMARY_FIELDS.length; i++) {
            selects[i] = "IFNULL(SUM(" + SUMMARY_FIELDS[i][0] + "), 0) AS " + SUMMARY_FIELDS[i][1];
        }
        wrapper.select(selects);
        List<Map<String, Object>> rows = waybillMapper.selectMaps(wrapper);
        Map<String, Object> row = rows.isEmpty() ? Map.of() : rows.get(0);
        Map<String, BigDecimal> summary = new LinkedHashMap<>();
        for (String[] field : SUMMARY_FIELDS) {
            summary.put(field[1], toDecimal(row.get(field[1])));
        }
        return summary;
    }

    private Map<String, BigDecimal> zeroSummary() {
        Map<String, BigDecimal> summary = new LinkedHashMap<>();
        for (String[] field : SUMMARY_FIELDS) {
            summary.put(field[1], BigDecimal.ZERO);
        }
        summary.put("transferFee", BigDecimal.ZERO);
        summary.put("transferDeliveryFee", BigDecimal.ZERO);
        summary.put("transferTotal", BigDecimal.ZERO);
        return summary;
    }

    private BigDecimal toDecimal(Object value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        if (value instanceof BigDecimal decimal) {
            return decimal;
        }
        if (value instanceof Number number) {
            return new BigDecimal(number.toString());
        }
        try {
            return new BigDecimal(value.toString());
        } catch (NumberFormatException ex) {
            return BigDecimal.ZERO;
        }
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private LocalDateTime parseStart(String value) {
        if (value.isEmpty()) {
            return null;
        }
        if (value.length() <= 10) {
            return LocalDate.parse(value.substring(0, 10)).atStartOfDay();
        }
        return LocalDateTime.parse(value, DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
    }

    private LocalDateTime parseEnd(String value) {
        if (value.isEmpty()) {
            return null;
        }
        if (value.length() <= 10) {
            return LocalDate.parse(value.substring(0, 10)).atTime(23, 59, 59);
        }
        return LocalDateTime.parse(value, DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
    }

    private static Map<String, FilterField> buildFilterFields() {
        Map<String, FilterField> map = new LinkedHashMap<>();
        for (String key : List.of("waybillNo", "relatedNo", "customerName", "receiverName",
                "receiverPhone", "receiverAddress", "goodsName", "destName", "routeName")) {
            map.put(key, new FilterField(camelToSnake(key), FilterType.TEXT));
        }
        for (String key : List.of("status", "transferStatus", "payMethod", "deliveryMethod",
                "needReceipt", "waitNotice")) {
            map.put(key, new FilterField(camelToSnake(key), FilterType.ENUM_MULTI));
        }
        for (String key : List.of("quantity", "weight", "volume", "freightFee", "deliveryFee",
                "pickupFee", "otherFee", "collectFee", "codAmount")) {
            map.put(key, new FilterField(camelToSnake(key), FilterType.NUMBER_RANGE));
        }
        map.put("createTime", new FilterField("create_time", FilterType.DATETIME_RANGE));
        map.put("updateTime", new FilterField("update_time", FilterType.DATETIME_RANGE));
        return Map.copyOf(map);
    }

    private static Map<String, String> buildSortFields() {
        Map<String, String> map = new LinkedHashMap<>();
        for (String key : List.of("waybillNo", "relatedNo", "customerName", "receiverName",
                "receiverPhone", "quantity", "weight", "volume", "payMethod", "deliveryMethod",
                "freightFee", "deliveryFee", "pickupFee", "otherFee", "collectFee", "codAmount",
                "transferStatus", "createTime", "updateTime")) {
            map.put(key, camelToSnake(key));
        }
        return Map.copyOf(map);
    }

    private static String camelToSnake(String value) {
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (Character.isUpperCase(ch)) {
                builder.append('_').append(Character.toLowerCase(ch));
            } else {
                builder.append(ch);
            }
        }
        return builder.toString();
    }

    private enum FilterType {
        TEXT, ENUM_MULTI, NUMBER_RANGE, DATETIME_RANGE
    }

    private record FilterField(String column, FilterType type) {
    }
}
