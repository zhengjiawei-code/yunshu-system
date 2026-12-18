package com.yunshu.modules.pickup.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yunshu.common.datascope.DataScopeContext;
import com.yunshu.common.filter.TextFilterMode;
import com.yunshu.modules.operation.entity.BizWaybill;
import com.yunshu.modules.operation.mapper.BizWaybillMapper;
import com.yunshu.modules.pickup.dto.PickupArrivalDTO;
import com.yunshu.modules.pickup.dto.PickupListQuery;
import com.yunshu.modules.pickup.mapper.PickupArrivalMapper;
import com.yunshu.modules.pickup.vo.PickupPageVO;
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
 * 客户提货列表查询。
 * 固定口径：到站待提(100) + 自提(2) + 直达(1)，与卸车落库逻辑 TripUnloadService#unloadTargetStatus 对齐。
 * 数据权限（四档）与逻辑删除由拦截器自动追加；筛选/排序走白名单，未知键忽略。
 */
@Service
@RequiredArgsConstructor
public class PickupQueryService {

    private static final int MAX_PAGE_SIZE = 100;

    private static final String DEFAULT_SORT_COLUMN = "create_time";

    /** 应收合计 = 到付运费 + 代收货款（与列表展示、合计行、筛选同口径） */
    private static final String TOTAL_RECEIVABLE_EXPR =
            "(IFNULL(collect_fee,0)+IFNULL(cod_amount,0))";

    private final BizWaybillMapper waybillMapper;

    private final PickupArrivalMapper arrivalMapper;

    /** 列筛选白名单：前端列 key -> 库列/表达式 + 类型 */
    private static final Map<String, FilterField> FILTER_FIELDS = buildFilterFields();

    /** 排序白名单：前端列 key -> 库列 */
    private static final Map<String, String> SORT_FIELDS = buildSortFields();

    /** 合计项：库列/表达式 -> 返回 key */
    private static final String[][] SUMMARY_FIELDS = {
            {"quantity", "quantity"},
            {"weight", "weight"},
            {"volume", "volume"},
            {"collect_fee", "collectFee"},
            {"cod_amount", "codAmount"},
            {TOTAL_RECEIVABLE_EXPR, "totalReceivable"}
    };

    public PickupPageVO page(PickupListQuery query) {
        int pageNum = query.getPage() < 1 ? 1 : query.getPage();
        int pageSize = query.getPageSize() < 1 ? 20 : Math.min(query.getPageSize(), MAX_PAGE_SIZE);
        Map<String, TextFilterMode> modes = TextFilterMode.parse(query.getFilterModes());

        QueryWrapper<BizWaybill> wrapper = fixedWrapper();
        applyFilters(wrapper, query.getFilters(), modes);
        applyArriveTimeFilter(wrapper, query.getFilters());
        applySort(wrapper, query.getSortBy(), query.getSortOrder());
        if (query.getIds() != null && !query.getIds().isEmpty()) {
            wrapper.in("id", query.getIds());
        }

        Page<BizWaybill> page = waybillMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
        List<BizWaybill> records = page.getRecords();
        for (BizWaybill record : records) {
            record.setTotalReceivable(receivable(record.getCollectFee(), record.getCodAmount()));
        }
        enrichArriveTime(records);

        PickupPageVO vo = new PickupPageVO();
        vo.setData(records);
        vo.setTotal(page.getTotal());
        vo.setPage(pageNum);
        vo.setPageSize(pageSize);
        vo.setSummary(summary(query));
        return vo;
    }

    /**
     * 补齐「到站时间」：运单表无该字段，取最近一段车次目的网点实际到站时间。
     * 运单已按数据权限筛过，这里用系统上下文查车次，避免车次归属机构（始发）把末端网点用户过滤掉。
     */
    private void enrichArriveTime(List<BizWaybill> records) {
        if (records == null || records.isEmpty()) {
            return;
        }
        List<Long> ids = records.stream().map(BizWaybill::getId).filter(java.util.Objects::nonNull).toList();
        if (ids.isEmpty()) {
            return;
        }
        Map<Long, LocalDateTime> arrivals = DataScopeContext.runAsSystem(() -> {
            Map<Long, LocalDateTime> map = new LinkedHashMap<>();
            for (PickupArrivalDTO item : arrivalMapper.selectLatestArrival(ids)) {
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
                () -> arrivalMapper.selectWaybillIdsByArriveRange(start, end));
        if (ids.isEmpty()) {
            wrapper.eq("id", -1L);
            return;
        }
        wrapper.in("id", ids);
    }

    /** 固定筛选条件：到站待提 + 自提 + 直达 */
    private QueryWrapper<BizWaybill> fixedWrapper() {
        QueryWrapper<BizWaybill> wrapper = new QueryWrapper<>();
        wrapper.eq("status", 100)
                .eq("delivery_method", 2)
                .eq("route_end_type", 1);
        return wrapper;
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

    private Map<String, BigDecimal> summary(PickupListQuery query) {
        Map<String, TextFilterMode> modes = TextFilterMode.parse(query.getFilterModes());
        QueryWrapper<BizWaybill> wrapper = fixedWrapper();
        applyFilters(wrapper, query.getFilters(), modes);
        applyArriveTimeFilter(wrapper, query.getFilters());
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

    public static BigDecimal receivable(BigDecimal collectFee, BigDecimal codAmount) {
        return (collectFee == null ? BigDecimal.ZERO : collectFee)
                .add(codAmount == null ? BigDecimal.ZERO : codAmount);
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
        for (String key : List.of("waybillNo", "receiverName", "receiverPhone", "receiverAddress",
                "routeName", "destProvinceName", "destCityName", "destName", "customerName",
                "senderName", "goodsName")) {
            map.put(key, new FilterField(camelToSnake(key), FilterType.TEXT));
        }
        map.put("payMethod", new FilterField("pay_method", FilterType.ENUM_MULTI));
        for (String key : List.of("quantity", "weight", "volume", "collectFee", "codAmount",
                "receiptCount")) {
            map.put(key, new FilterField(camelToSnake(key), FilterType.NUMBER_RANGE));
        }
        map.put("totalReceivable", new FilterField(TOTAL_RECEIVABLE_EXPR, FilterType.NUMBER_RANGE));
        map.put("createTime", new FilterField("create_time", FilterType.DATETIME_RANGE));
        map.put("updateTime", new FilterField("update_time", FilterType.DATETIME_RANGE));
        return Map.copyOf(map);
    }

    private static Map<String, String> buildSortFields() {
        Map<String, String> map = new LinkedHashMap<>();
        map.put("waybillNo", "waybill_no");
        map.put("receiverName", "receiver_name");
        map.put("receiverPhone", "receiver_phone");
        map.put("destProvinceName", "dest_province_name");
        map.put("destCityName", "dest_city_name");
        map.put("destName", "dest_name");
        map.put("routeName", "route_name");
        map.put("customerName", "customer_name");
        map.put("quantity", "quantity");
        map.put("weight", "weight");
        map.put("volume", "volume");
        map.put("payMethod", "pay_method");
        map.put("collectFee", "collect_fee");
        map.put("codAmount", "cod_amount");
        map.put("createTime", "create_time");
        map.put("updateTime", "update_time");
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
