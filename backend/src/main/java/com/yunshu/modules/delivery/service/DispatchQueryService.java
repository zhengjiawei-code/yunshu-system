package com.yunshu.modules.delivery.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yunshu.common.datascope.DataScopeContext;
import com.yunshu.common.filter.TextFilterMode;
import com.yunshu.modules.delivery.dto.DispatchArrivalDTO;
import com.yunshu.modules.delivery.dto.DispatchInfoDTO;
import com.yunshu.modules.delivery.dto.DispatchListQuery;
import com.yunshu.modules.delivery.mapper.DispatchListMapper;
import com.yunshu.modules.delivery.vo.DispatchPageVO;
import com.yunshu.modules.operation.constant.WaybillEnums;
import com.yunshu.modules.operation.entity.BizWaybill;
import com.yunshu.modules.operation.mapper.BizWaybillMapper;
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

/**
 * 货物派送列表查询。
 * 固定口径：送货方式=1 送货，且
 * (状态=110 到站待送 && 派送状态 in (待派送,派送中)) 或 (状态=130 已签收 && 派送状态=派送完成)。
 * 已签收必须有派送任务记录，由 dispatch_status 表达，避免 WHERE 子查询。
 * 数据权限（四档）与逻辑删除由拦截器自动追加；筛选/排序走白名单，未知键忽略。
 */
@Service
@RequiredArgsConstructor
public class DispatchQueryService {

    private static final int MAX_PAGE_SIZE = 100;

    private static final String DEFAULT_SORT_COLUMN = "create_time";

    private static final int DELIVERY = WaybillEnums.DeliveryMethod.DELIVERY.getCode();

    private static final int WAIT_DELIVERY = WaybillEnums.Status.ARRIVED_WAIT_DELIVERY.getCode();

    private static final int SIGNED = WaybillEnums.Status.SIGNED.getCode();

    private static final int DISPATCH_WAITING = 0;

    private static final int DISPATCH_SHIPPING = 2;

    private static final int DISPATCH_FINISHED = 3;

    private final BizWaybillMapper waybillMapper;

    private final DispatchListMapper dispatchListMapper;

    /** 列筛选白名单：前端列 key -> 库列/表达式 + 类型 */
    private static final Map<String, FilterField> FILTER_FIELDS = buildFilterFields();

    /** 排序白名单：前端列 key -> 库列 */
    private static final Map<String, String> SORT_FIELDS = buildSortFields();

    /** 合计项：库列/表达式 -> 返回 key（派送费在费用明细表，不做本表合计） */
    private static final String[][] SUMMARY_FIELDS = {
            {"quantity", "quantity"},
            {"weight", "weight"},
            {"volume", "volume"},
            {"collect_fee", "collectFee"},
            {"cod_amount", "codAmount"}
    };



    public DispatchPageVO page(DispatchListQuery query) {
        int pageNum = query.getPage() < 1 ? 1 : query.getPage();
        int pageSize = query.getPageSize() < 1 ? 20 : Math.min(query.getPageSize(), MAX_PAGE_SIZE);
        Map<String, TextFilterMode> modes = TextFilterMode.parse(query.getFilterModes());

        QueryWrapper<BizWaybill> wrapper = listWrapper(query, modes);
        applySort(wrapper, query.getSortBy(), query.getSortOrder());

        Page<BizWaybill> page = waybillMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
        List<BizWaybill> records = page.getRecords();
        enrichArriveTime(records);
        enrichDispatch(records);

        DispatchPageVO vo = new DispatchPageVO();
        vo.setData(records);
        vo.setTotal(page.getTotal());
        vo.setPage(pageNum);
        vo.setPageSize(pageSize);
        vo.setSummary(summary(query));
        return vo;
    }

    /** 导出用：当前筛选全量（不分页），ids 非空时只取勾选记录 */
    public List<BizWaybill> listAll(DispatchListQuery query) {
        Map<String, TextFilterMode> modes = TextFilterMode.parse(query.getFilterModes());
        QueryWrapper<BizWaybill> wrapper = listWrapper(query, modes);
        applySort(wrapper, query.getSortBy(), query.getSortOrder());
        List<BizWaybill> records = waybillMapper.selectList(wrapper);
        enrichArriveTime(records);
        enrichDispatch(records);
        return records;
    }

    /** 列表与导出共用的筛选条件：固定口径 + 列筛选 + 勾选 ids */
    private QueryWrapper<BizWaybill> listWrapper(DispatchListQuery query, Map<String, TextFilterMode> modes) {
        QueryWrapper<BizWaybill> wrapper = fixedWrapper();
        applyFilters(wrapper, query.getFilters(), modes);
        applyArriveTimeFilter(wrapper, query.getFilters());
        if (query.getIds() != null && !query.getIds().isEmpty()) {
            wrapper.in("id", query.getIds());
        }
        return wrapper;
    }

    /** 表头「到站时间」筛选：运单表无该字段，先按车次目的网点到站时间取运单 ID，再 IN 落主查询 */
    private void applyArriveTimeFilter(QueryWrapper<BizWaybill> wrapper, Map<String, String> filters) {
        String raw = filters == null ? null : filters.get("arriveTime");
        if (!StringUtils.hasText(raw) || !raw.contains("~")) {
            return;
        }
        String[] parts = raw.split("~", -1);
        if (parts.length != 2) {
            return;
        }
        LocalDateTime start = parseStart(parts[0].trim());
        LocalDateTime end = parseEnd(parts[1].trim());
        if (start == null && end == null) {
            return;
        }
        List<Long> ids = DataScopeContext.runAsSystem(
                () -> dispatchListMapper.selectWaybillIdsByArriveRange(start, end));
        if (ids.isEmpty()) {
            wrapper.eq("id", -1L);
            return;
        }
        wrapper.in("id", ids);
    }

    /** 固定筛选条件：送货方式=1；110 待派送/派送中，或 130 且派送完成 */
    private QueryWrapper<BizWaybill> fixedWrapper() {
        QueryWrapper<BizWaybill> wrapper = new QueryWrapper<>();
        wrapper.eq("delivery_method", DELIVERY)
                .and(w -> w.eq("status", WAIT_DELIVERY)
                        .in("dispatch_status", DISPATCH_WAITING, DISPATCH_SHIPPING)
                        .or()
                        .eq("status", SIGNED)
                        .eq("dispatch_status", DISPATCH_FINISHED));
        return wrapper;
    }

    /** 补齐派送任务头/明细快照（车辆、司机、签收信息、派送费/派送其他费） */
    private void enrichDispatch(List<BizWaybill> records) {
        List<Long> ids = idsOf(records);
        if (ids.isEmpty()) {
            return;
        }
        Map<Long, DispatchInfoDTO> infoMap = new LinkedHashMap<>();
        for (DispatchInfoDTO item : dispatchListMapper.selectDispatchInfo(ids)) {
            infoMap.put(item.getWaybillId(), item);
        }
        for (BizWaybill record : records) {
            DispatchInfoDTO info = infoMap.get(record.getId());
            if (info == null) {
                continue;
            }
            record.setDispatchId(info.getDispatchId());
            record.setTaskStatus(info.getTaskStatus());
            record.setVehicleNo(info.getVehicleNo());
            record.setDriverName(info.getDriverName());
            record.setDriverPhone(info.getDriverPhone());
            record.setItemStatus(info.getItemStatus());
            record.setDispatchFee(info.getDispatchFee());
            record.setDispatchOtherFee(info.getDispatchOtherFee());
            record.setSignName(info.getSignName());
            record.setSignTime(info.getSignTime());
        }
    }

    /**
     * 补齐「到站时间」：运单表无该字段，取最近一段车次目的网点实际到站时间。
     * 运单已按数据权限筛过，这里用系统上下文查车次，避免车次归属机构（始发）把末端网点用户过滤掉。
     */
    private void enrichArriveTime(List<BizWaybill> records) {
        List<Long> ids = idsOf(records);
        if (ids.isEmpty()) {
            return;
        }
        Map<Long, LocalDateTime> arrivals = DataScopeContext.runAsSystem(() -> {
            Map<Long, LocalDateTime> map = new LinkedHashMap<>();
            for (DispatchArrivalDTO item : dispatchListMapper.selectLatestArrival(ids)) {
                if (item.getWaybillId() != null) {
                    map.put(item.getWaybillId(), item.getArriveTime());
                }
            }
            return map;
        });
        for (BizWaybill record : records) {
            record.setArriveTime(arrivals.get(record.getId()));
        }
    }

    private List<Long> idsOf(List<BizWaybill> records) {
        if (records == null || records.isEmpty()) {
            return List.of();
        }
        return records.stream()
                .map(BizWaybill::getId)
                .filter(java.util.Objects::nonNull)
                .toList();
    }

    private void applyFilters(QueryWrapper<BizWaybill> wrapper, Map<String, String> filters,
                              Map<String, TextFilterMode> modes) {
        if (filters == null || filters.isEmpty()) {
            return;
        }
        filters.forEach((key, value) -> {
            FilterField field = FILTER_FIELDS.get(key);
            if (field == null || !StringUtils.hasText(value)) {
                return;
            }
            String raw = value.trim();
            switch (field.type()) {
                case TEXT -> applyText(wrapper, field.column(), raw, TextFilterMode.modeOf(modes, key));
                case ENUM_MULTI -> applyMulti(wrapper, field.column(), raw);
                case NUMBER_RANGE -> applyNumberRange(wrapper, field.column(), raw);
                case DATETIME_RANGE -> applyDateRange(wrapper, field.column(), raw);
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
            case LIKE -> wrapper.like(column, raw);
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
        // 稳定分页兜底，禁止不确定顺序
        wrapper.orderByDesc("id");
    }

    private Map<String, BigDecimal> summary(DispatchListQuery query) {
        Map<String, TextFilterMode> modes = TextFilterMode.parse(query.getFilterModes());
        QueryWrapper<BizWaybill> wrapper = fixedWrapper();
        applyFilters(wrapper, query.getFilters(), modes);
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
        for (String key : List.of("waybillNo", "relatedNo", "customerName", "deliveryVehicleType",
                "receiverName", "receiverPhone", "receiverAddress", "goodsName", "destName",
                "deliveryRemark")) {
            map.put(key, new FilterField(camelToSnake(key), FilterType.TEXT));
        }
        for (String key : List.of("status", "payMethod", "deliveryType", "needReceipt",
                "waitNotice", "dispatchStatus")) {
            map.put(key, new FilterField(camelToSnake(key), FilterType.ENUM_MULTI));
        }
        for (String key : List.of("quantity", "weight", "volume", "collectFee", "codAmount",
                "freightFee", "deliveryFee", "pickupFee", "otherFee")) {
            map.put(key, new FilterField(camelToSnake(key), FilterType.NUMBER_RANGE));
        }
        map.put("createTime", new FilterField("create_time", FilterType.DATETIME_RANGE));
        map.put("updateTime", new FilterField("update_time", FilterType.DATETIME_RANGE));
        map.put("signTime", new FilterField("sign_time", FilterType.DATETIME_RANGE));
        return Map.copyOf(map);
    }

    private static Map<String, String> buildSortFields() {
        Map<String, String> map = new LinkedHashMap<>();
        for (String key : List.of("waybillNo", "relatedNo", "customerName", "deliveryType",
                "deliveryVehicleType", "receiverName", "quantity", "weight", "volume", "payMethod",
                "collectFee", "codAmount", "needReceipt", "waitNotice", "freightFee",
                "deliveryFee", "pickupFee", "otherFee", "dispatchStatus", "deliveryRemark",
                "createTime", "updateTime")) {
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
