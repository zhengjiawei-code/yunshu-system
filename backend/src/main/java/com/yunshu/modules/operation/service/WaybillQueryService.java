package com.yunshu.modules.operation.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yunshu.common.cache.ShortTtlCache;
import com.yunshu.common.datascope.DataScopeContext;
import com.yunshu.common.filter.TextFilterMode;
import com.yunshu.modules.operation.constant.WaybillEnums;
import com.yunshu.modules.operation.dto.WaybillListQuery;
import com.yunshu.modules.operation.entity.BizWaybill;
import com.yunshu.modules.operation.mapper.BizWaybillMapper;
import com.yunshu.modules.operation.vo.WaybillChildrenVO;
import com.yunshu.modules.operation.vo.WaybillPageVO;
import com.yunshu.modules.transport.entity.BizWaybillFee;
import com.yunshu.modules.transport.mapper.BizWaybillFeeMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 运单列表与子单清单查询（方案第 3–5、12 节）。
 * 只返回母单；筛选字段走白名单，排序字段走白名单，未知键直接忽略。
 * 数据权限（四档）与逻辑删除由 MyBatis-Plus 拦截器自动追加，服务层不重复拼 dept 条件。
 */
@Service
@RequiredArgsConstructor
public class WaybillQueryService {

    private static final int MAX_PAGE_SIZE = 100;

    private static final String DEFAULT_SORT_COLUMN = "create_time";

    /**
     * 列表投影：只取页面列配置可展示的字段，避免整行 90+ 列全部序列化。
     * 计算字段（displayStatus/hasChildren/childCount/车次费用）由后续填充逻辑赋值，不在此列。
     */
    private static final String[] LIST_SELECT_FIELDS = {
            "id", "waybill_no", "related_no", "pre_order_no", "parent_id", "parent_no", "is_child",
            "child_seq", "status", "dept_name", "company_name", "sales_name", "biz_type",
            "dest_province_name", "dest_city_name", "dest_district_name", "dest_name",
            "origin_hub_name", "dest_hub_name", "route_name", "route_node_count", "route_end_type",
            "customer_name", "customer_phone", "sender_name", "sender_phone", "sender_address",
            "receiver_name", "receiver_phone", "receiver_address", "goods_name", "goods_type",
            "package_type", "quantity", "weight", "volume", "goods_remark", "pay_method",
            "freight_fee", "delivery_fee", "pickup_fee", "other_fee", "receipt_fee", "make_bill_fee",
            "insurance_fee", "declared_value", "total_fee", "prepaid_fee", "collect_fee",
            "monthly_fee", "return_fee", "cash_back", "owe_back", "rebate_total", "valid_freight",
            "delivery_method", "cod_amount", "payee_name", "bank_name", "bank_card_no",
            "need_receipt", "receipt_count", "wait_notice", "remark", "create_by_name",
            "create_time", "update_time"
    };

    /** 合计结果缓存：筛选条件不变时翻页复用；合计为全表聚合，放宽到 30s，减少重复扫描 */
    private final ShortTtlCache summaryCache = new ShortTtlCache(30_000);

    /** 已拆母单聚合状态缓存：子单状态变化低频，TTL 15s，避免每次状态筛选都扫全部子单 */
    private final ShortTtlCache childStatusCache = new ShortTtlCache(15_000);

    /** 大批量 id 条件分片大小：单条 IN 过长会拖慢 SQL 解析并触发解析器上限 */
    private static final int ID_CONDITION_CHUNK = 500;

    private final BizWaybillMapper waybillMapper;

    private final BizWaybillFeeMapper waybillFeeMapper;

    /** 列表费用列：前端列 key → sys_fee_type.fee_code（取 biz_waybill_fee 分摊结果） */
    private static final Map<String, String> TRIP_FEE_CODES = buildTripFeeCodes();

    private static final List<String> TRIP_FEE_CODE_LIST = List.copyOf(TRIP_FEE_CODES.values());

    /** 运单级直达成本列：前端列 key → fee_code（取 biz_waybill_fee 来源事实，成本项） */
    private static final Map<String, String> DIRECT_FEE_CODES = Map.of(
            "dispatchFee", "FEE0022",
            "dispatchOtherFee", "FEE0026",
            "transferFee", "FEE0023",
            "transferDeliveryFee", "FEE0027");

    private static final List<String> DIRECT_FEE_CODE_LIST = List.copyOf(DIRECT_FEE_CODES.values());

    /** 子单归属查询分批大小，避免 IN 列表过长 */
    private static final int CHILD_QUERY_CHUNK = 500;

    /** 列筛选白名单：前端列 key -> 库列 + 类型 */
    private static final Map<String, FilterField> FILTER_FIELDS = buildFilterFields();

    /** 排序白名单：前端列 key -> 库列 */
    private static final Map<String, String> SORT_FIELDS = buildSortFields();

    /** 合计项：库列 -> 返回 key；声明价值不参与合计（方案 3.1） */
    private static final String[][] SUMMARY_FIELDS = {
            {"quantity", "quantity"},
            {"weight", "weight"},
            {"volume", "volume"},
            {"freight_fee", "freightFee"},
            {"delivery_fee", "deliveryFee"},
            {"pickup_fee", "pickupFee"},
            {"other_fee", "otherFee"},
            {"receipt_fee", "receiptFee"},
            {"make_bill_fee", "makeBillFee"},
            {"insurance_fee", "insuranceFee"},
            {"total_fee", "totalFee"},
            {"cash_back", "cashBack"},
            {"owe_back", "oweBack"},
            {"rebate_total", "rebateTotal"},
            {"valid_freight", "validFreight"},
            {"prepaid_fee", "prepaidFee"},
            {"collect_fee", "collectFee"},
            {"monthly_fee", "monthlyFee"},
            {"return_fee", "returnFee"},
            {"cod_amount", "codAmount"},
            {"receipt_count", "receiptCount"}
    };

    public WaybillPageVO page(WaybillListQuery query) {
        int pageNum = query.getPage() < 1 ? 1 : query.getPage();
        int pageSize = query.getPageSize() < 1 ? 20 : Math.min(query.getPageSize(), MAX_PAGE_SIZE);
        Map<String, TextFilterMode> modes = TextFilterMode.parse(query.getFilterModes());
        FeeFilterIds feeFilter = resolveFeeFilterIds(query.getFilters());
        StatusFilter statusFilter = resolveStatusFilter(query.getFilters());

        // 状态筛选涉及「子单聚合状态」，SQL 侧只能退化为超大 NOT IN，实测 20 万数据需 2.8s。
        // 首屏（不取合计）改为：按其他条件取出有序 id+自身状态，在内存判定展示状态后分页，再按页取整行。
        if (!query.isIncludeSummary() && statusFilter != null && !statusFilter.progress().isEmpty()) {
            return pageByStatusInJava(query, pageNum, pageSize, modes, feeFilter, statusFilter);
        }

        QueryWrapper<BizWaybill> wrapper = new QueryWrapper<>();
        wrapper.eq("is_child", 0);
        if (query.getIds() != null && !query.getIds().isEmpty()) {
            wrapper.in("id", query.getIds());
        }
        applyFeeFilter(wrapper, feeFilter);
        applyFilters(wrapper, query.getFilters(), modes, statusFilter);
        applySort(wrapper, query.getSortBy(), query.getSortOrder());
        wrapper.select(LIST_SELECT_FIELDS);

        // 合计与总数一次聚合完成，命中缓存时翻页不再重复全量 SUM。
        // 首屏可传 includeSummary=false：跳过全表聚合，只做分页 COUNT，合计由前端异步回填。
        Summary summary = query.isIncludeSummary() ? summary(query, feeFilter, statusFilter) : null;

        Page<BizWaybill> page = new Page<>(pageNum, pageSize, summary == null);
        List<BizWaybill> records = waybillMapper.selectPage(page, wrapper).getRecords();
        fillChildCount(records);
        if (query.isIncludeTripFees()) {
            fillTripFees(records);
        }
        fillDirectFees(records);

        WaybillPageVO vo = new WaybillPageVO();
        vo.setData(records);
        vo.setTotal(summary == null ? page.getTotal() : summary.total());
        vo.setPage(pageNum);
        vo.setPageSize(pageSize);
        vo.setSummary(summary == null ? new LinkedHashMap<>() : new LinkedHashMap<>(summary.values()));
        return vo;
    }

    /**
     * 状态筛选内存分页：避免 SQL 对已拆母单做超大 NOT IN。
     * 先按其他条件 + 排序取出 id/自身状态，用缓存的子单聚合状态计算展示状态，再取当前页整行。
     */
    private WaybillPageVO pageByStatusInJava(WaybillListQuery query, int pageNum, int pageSize,
                                            Map<String, TextFilterMode> modes, FeeFilterIds feeFilter,
                                            StatusFilter statusFilter) {
        List<Integer> sqlStatuses = new ArrayList<>(statusFilter.progress());
        if (statusFilter.includeVoid()) {
            sqlStatuses.add(900);
        }

        QueryWrapper<BizWaybill> base = new QueryWrapper<>();
        base.eq("is_child", 0);
        if (query.getIds() != null && !query.getIds().isEmpty()) {
            base.in("id", query.getIds());
        }
        applyFeeFilter(base, feeFilter);
        applyFilters(base, query.getFilters(), modes, null);
        // 只取自身状态命中选中范围的母单，避免全量 20 万行回传
        base.in("status", sqlStatuses);
        applySort(base, query.getSortBy(), query.getSortOrder());
        base.select("CONCAT(id, ':', UNIX_TIMESTAMP(create_time), ':', status) AS idTimeStatus");
        List<StatusRow> rows = new ArrayList<>();
        parseStatusRows(waybillMapper.selectObjs(base), rows);

        ChildStatusData childStatus = childStatusData();
        // 聚合状态命中、但母单自身状态不在选中范围的例外母单，按 id 单独取回
        Set<Long> exceptionIds = new LinkedHashSet<>();
        for (Long id : statusFilter.includeAggregated()) {
            Integer own = childStatus.parentStatus().get(id);
            if (own == null || !statusFilter.progress().contains(own)) {
                exceptionIds.add(id);
            }
        }
        if (!exceptionIds.isEmpty()) {
            QueryWrapper<BizWaybill> extra = new QueryWrapper<>();
            extra.eq("is_child", 0);
            applyFeeFilter(extra, feeFilter);
            applyFilters(extra, query.getFilters(), modes, null);
            extra.and(x -> applyIdInGroup(x, "id", exceptionIds));
            extra.select("CONCAT(id, ':', UNIX_TIMESTAMP(create_time), ':', status) AS idTimeStatus");
            parseStatusRows(waybillMapper.selectObjs(extra), rows);
        }

        List<StatusRow> matched = new ArrayList<>(rows.size());
        for (StatusRow row : rows) {
            Integer aggregated = childStatus.aggregate().get(row.id());
            int effective = aggregated == null ? row.status() : aggregated;
            boolean hit = effective == 900
                    ? statusFilter.includeVoid()
                    : statusFilter.progress().contains(effective);
            if (hit) {
                matched.add(row);
            }
        }
        matched.sort((a, b) -> {
            int byTime = Long.compare(b.time(), a.time());
            return byTime != 0 ? byTime : Long.compare(b.id(), a.id());
        });

        int total = matched.size();
        int from = (int) Math.min((long) (pageNum - 1) * pageSize, total);
        int to = Math.min(from + pageSize, total);
        List<Long> pageIds = new ArrayList<>(matched.subList(from, to).stream().map(StatusRow::id).toList());
        List<BizWaybill> records;
        if (pageIds.isEmpty()) {
            records = List.of();
        } else {
            QueryWrapper<BizWaybill> full = new QueryWrapper<>();
            full.select(LIST_SELECT_FIELDS);
            full.and(x -> applyIdInGroup(x, "id", pageIds));
            Map<Long, BizWaybill> byId = new HashMap<>();
            for (BizWaybill row : waybillMapper.selectList(full)) {
                byId.put(row.getId(), row);
            }
            List<BizWaybill> ordered = new ArrayList<>(pageIds.size());
            for (Long id : pageIds) {
                BizWaybill row = byId.get(id);
                if (row != null) {
                    ordered.add(row);
                }
            }
            records = ordered;
        }
        fillChildCount(records);
        if (query.isIncludeTripFees()) {
            fillTripFees(records);
        }
        fillDirectFees(records);

        WaybillPageVO vo = new WaybillPageVO();
        vo.setData(records);
        vo.setTotal(total);
        vo.setPage(pageNum);
        vo.setPageSize(pageSize);
        vo.setSummary(new LinkedHashMap<>());
        return vo;
    }

    /** 解析 CONCAT(id, ':', 秒级时间戳, ':', status)，减少大结果集的对象映射开销 */
    private void parseStatusRows(List<Object> values, List<StatusRow> target) {
        for (Object value : values) {
            String text = String.valueOf(value);
            int first = text.indexOf(':');
            int second = text.indexOf(':', first + 1);
            if (first <= 0 || second <= first) {
                continue;
            }
            try {
                target.add(new StatusRow(
                        Long.parseLong(text.substring(0, first)),
                        Long.parseLong(text.substring(first + 1, second)),
                        Integer.parseInt(text.substring(second + 1))));
            } catch (NumberFormatException ignored) {
                // 极端脏数据忽略
            }
        }
    }

    /** 表尾合计单独查询：列表首屏不阻塞，前端渲染后再请求回填 */
    public Map<String, Object> summaryOnly(WaybillListQuery query) {
        FeeFilterIds feeFilter = resolveFeeFilterIds(query.getFilters());
        StatusFilter statusFilter = resolveStatusFilter(query.getFilters());
        Summary summary = summary(query, feeFilter, statusFilter);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("total", summary.total());
        result.put("summary", new LinkedHashMap<>(summary.values()));
        return result;
    }

    public WaybillChildrenVO children(Long parentId) {
        BizWaybill parent = parentId == null ? null : waybillMapper.selectById(parentId);
        if (parent == null) {
            throw new com.yunshu.common.exception.BizException(403, "无权访问该运单");
        }
        if (parent.getIsChild() != null && parent.getIsChild() == 1) {
            // 子单没有下级；返回自身三量，便于统一渲染
            WaybillChildrenVO vo = new WaybillChildrenVO();
            vo.setParentId(parent.getParentId());
            vo.setParentNo(parent.getParentNo());
            vo.setChildren(List.of());
            vo.setParentTotals(totals(parent.getQuantity(), parent.getWeight(), parent.getVolume()));
            vo.setChildTotals(totals(0, BigDecimal.ZERO, BigDecimal.ZERO));
            return vo;
        }
        List<BizWaybill> children = waybillMapper.selectList(new QueryWrapper<BizWaybill>()
                .eq("parent_id", parent.getId())
                // 子单号会回收复用，作废墓碑行不得出现在详情/子单清单
                .ne("status", 900)
                .orderByAsc("child_seq")
                .orderByAsc("id"));
        int quantity = 0;
        BigDecimal weight = BigDecimal.ZERO;
        BigDecimal volume = BigDecimal.ZERO;
        for (BizWaybill child : children) {
            quantity += child.getQuantity() == null ? 0 : child.getQuantity();
            weight = weight.add(child.getWeight() == null ? BigDecimal.ZERO : child.getWeight());
            volume = volume.add(child.getVolume() == null ? BigDecimal.ZERO : child.getVolume());
        }
        WaybillChildrenVO vo = new WaybillChildrenVO();
        vo.setParentId(parent.getId());
        vo.setParentNo(parent.getWaybillNo());
        // 母单作废整票跟随：子单不单独作废，读取时按母单 900 覆盖展示
        boolean parentVoided = WaybillEnums.Status.isVoided(parent.getStatus());
        for (BizWaybill child : children) {
            child.setDisplayStatus(parentVoided ? WaybillEnums.Status.VOIDED.getCode() : child.getStatus());
        }
        vo.setChildren(children);
        vo.setParentTotals(totals(parent.getQuantity(), parent.getWeight(), parent.getVolume()));
        vo.setChildTotals(totals(quantity, weight, volume));
        return vo;
    }

    private void applyFilters(QueryWrapper<BizWaybill> wrapper, Map<String, String> filters,
                              Map<String, TextFilterMode> modes, StatusFilter statusFilter) {
        if (filters == null || filters.isEmpty()) {
            return;
        }
        filters.forEach((key, value) -> {
            if ("status".equals(key)) {
                applyStatusFilter(wrapper, statusFilter);
                return;
            }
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
                case ID -> applyId(wrapper, field.column(), raw);
                default -> {
                }
            }
        });
    }

    /**
     * 状态筛选口径：已拆母单按有效子单最落后进度聚合后再匹配，与列表显示保持一致。
     * 数据权限拦截器禁止 JOIN/子查询，故先用一次分组小查询得到「已拆母单 → 聚合状态」。
     */
    private StatusFilter resolveStatusFilter(Map<String, String> filters) {
        String raw = filters == null ? null : filters.get("status");
        if (!StringUtils.hasText(raw)) {
            return null;
        }
        List<Integer> progress = new ArrayList<>();
        boolean includeVoid = false;
        for (String part : raw.split("[,，]")) {
            String item = part.trim();
            if (item.isEmpty()) {
                continue;
            }
            try {
                int code = Integer.parseInt(item);
                if (WaybillEnums.Status.isVoided(code)) {
                    includeVoid = true;
                } else if (!progress.contains(code)) {
                    progress.add(code);
                }
            } catch (NumberFormatException ignored) {
                // 非法码值忽略，避免整页报错
            }
        }
        if (progress.isEmpty() && !includeVoid) {
            return null;
        }
        Set<Long> includeAggregated = new LinkedHashSet<>();
        Set<Long> exclude = new HashSet<>();
        if (!progress.isEmpty()) {
            ChildStatusData data = childStatusData();
            // 仅排除「母单自身状态命中，但子单聚合状态不命中」的已拆母单。
            // 相比排除全部已拆母单，NOT IN 列表通常从数万降到数千，COUNT/分页不再被超长 IN 拖垮。
            data.aggregate().forEach((id, status) -> {
                if (progress.contains(status)) {
                    includeAggregated.add(id);
                } else {
                    Integer own = data.parentStatus().get(id);
                    if (own != null && progress.contains(own)) {
                        exclude.add(id);
                    }
                }
            });
        }
        return new StatusFilter(progress, includeVoid, includeAggregated, exclude);
    }

    /**
     * 已拆母单聚合数据：子单最落后状态 + 母单自身状态。
     * 子单状态变化低频，按数据权限维度缓存 15s，避免每次状态筛选都扫全部子单并回查母单状态。
     */
    private ChildStatusData childStatusData() {
        DataScopeContext context = DataScopeContext.current();
        String cacheKey = "child-status:"
                + (context == null || context.getUserId() == null ? 0L : context.getUserId()) + ":"
                + (context == null || context.getDeptId() == null ? 0L : context.getDeptId()) + ":"
                + (context == null || context.getScope() == null ? 0 : context.getScope());
        ChildStatusData cached = childStatusCache.get(cacheKey);
        if (cached != null) {
            return cached;
        }
        QueryWrapper<BizWaybill> wrapper = new QueryWrapper<>();
        wrapper.select("parent_id AS parentId",
                        "MIN(" + WaybillEnums.Status.rankCaseSql() + ") AS minRank")
                .eq("is_child", 1)
                .ne("status", 900)
                .groupBy("parent_id");
        Map<Long, Integer> map = new LinkedHashMap<>();
        for (Map<String, Object> row : waybillMapper.selectMaps(wrapper)) {
            Object parentId = row.get("parentId");
            Object minRank = row.get("minRank");
            if (parentId instanceof Number id && minRank instanceof Number rank) {
                Integer status = WaybillEnums.Status.statusOfRank(rank.intValue());
                if (status != null) {
                    map.put(id.longValue(), status);
                }
            }
        }
        if (!map.isEmpty()) {
            QueryWrapper<BizWaybill> voided = new QueryWrapper<>();
            voided.select("id").eq("status", 900);
            voided.and(x -> applyIdInGroup(x, "id", map.keySet()));
            for (Map<String, Object> row : waybillMapper.selectMaps(voided)) {
                Object id = row.get("id");
                if (id instanceof Number number) {
                    map.remove(number.longValue());
                }
            }
        }
        // 母单自身状态：只回查已拆母单（通常远少于全量母单），分片避免超长 IN
        Map<Long, Integer> parentStatus = new LinkedHashMap<>();
        if (!map.isEmpty()) {
            List<Long> ids = new ArrayList<>(map.keySet());
            for (int start = 0; start < ids.size(); start += ID_CONDITION_CHUNK) {
                List<Long> chunk = ids.subList(start, Math.min(start + ID_CONDITION_CHUNK, ids.size()));
                QueryWrapper<BizWaybill> own = new QueryWrapper<>();
                own.select("id AS id", "status AS status").eq("is_child", 0).in("id", chunk);
                for (Map<String, Object> row : waybillMapper.selectMaps(own)) {
                    Object id = row.get("id");
                    Object status = row.get("status");
                    if (id instanceof Number number && status instanceof Number code) {
                        parentStatus.put(number.longValue(), code.intValue());
                    }
                }
            }
        }
        ChildStatusData result = new ChildStatusData(Map.copyOf(map), Map.copyOf(parentStatus));
        childStatusCache.put(cacheKey, result);
        return result;
    }

    private void applyStatusFilter(QueryWrapper<BizWaybill> wrapper, StatusFilter filter) {
        if (filter == null) {
            return;
        }
        if (filter.progress().isEmpty()) {
            wrapper.eq("status", 900);
            return;
        }
        wrapper.and(w -> {
            w.nested(x -> {
                x.in("status", filter.progress());
                // 已拆母单排除集可能上千，NOT IN 单条过长会导致 SQL 解析失败/极慢，按 500 分片 AND
                applyIdNotInChunked(x, "id", filter.exclude());
            });
            if (!filter.includeAggregated().isEmpty()) {
                w.or(x -> applyIdInGroup(x, "id", filter.includeAggregated()));
            }
            if (filter.includeVoid()) {
                w.or().eq("status", 900);
            }
        });
    }

    /** 状态筛选上下文：includeAggregated=聚合状态命中；exclude=需从自身状态命中里剔除的已拆母单 */
    private record StatusFilter(List<Integer> progress, boolean includeVoid,
                                Set<Long> includeAggregated, Set<Long> exclude) {
    }

    private record ChildStatusData(Map<Long, Integer> aggregate, Map<Long, Integer> parentStatus) {
    }

    /** 状态筛选轻量行：id + create_time 秒级时间戳 + 母单自身状态 */
    private record StatusRow(long id, long time, int status) {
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

    private void applyId(QueryWrapper<BizWaybill> wrapper, String column, String raw) {
        try {
            wrapper.eq(column, Long.parseLong(raw));
        } catch (NumberFormatException ignored) {
            // 非法 id 忽略
        }
    }

    /** 大批量 id IN：分片后用 OR 合并成一组，避免单条 IN 过长导致 SQL 解析失败 */
    private void applyIdInGroup(QueryWrapper<BizWaybill> wrapper, String column, Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return;
        }
        List<Long> list = new ArrayList<>(ids);
        boolean first = true;
        for (int start = 0; start < list.size(); start += ID_CONDITION_CHUNK) {
            List<Long> chunk = list.subList(start, Math.min(start + ID_CONDITION_CHUNK, list.size()));
            if (first) {
                wrapper.in(column, chunk);
                first = false;
            } else {
                wrapper.or().in(column, chunk);
            }
        }
    }

    /** 大批量 id NOT IN：分片 AND 等价于并集排除，避免单条 NOT IN 过长 */
    private void applyIdNotInChunked(QueryWrapper<BizWaybill> wrapper, String column, Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return;
        }
        List<Long> list = new ArrayList<>(ids);
        for (int start = 0; start < list.size(); start += ID_CONDITION_CHUNK) {
            List<Long> chunk = list.subList(start, Math.min(start + ID_CONDITION_CHUNK, list.size()));
            wrapper.notIn(column, chunk);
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
        // 稳定分页兜底：id 唯一即可保证顺序确定。
        // 不再追加 waybill_no 排序，否则无法命中 idx_child_deleted_time 的有序扫描，会退化为全量 filesort。
        wrapper.orderByDesc("id");
    }

    private void fillChildCount(List<BizWaybill> records) {
        if (records == null || records.isEmpty()) {
            return;
        }
        List<Long> parentIds = records.stream()
                .filter(item -> item.getIsChild() != null && item.getIsChild() == 0)
                .map(BizWaybill::getId)
                .toList();
        if (parentIds.isEmpty()) {
            return;
        }
        QueryWrapper<BizWaybill> wrapper = new QueryWrapper<>();
        wrapper.select("parent_id AS parentId", "COUNT(*) AS cnt",
                        "MIN(" + WaybillEnums.Status.rankCaseSql() + ") AS minRank")
                .in("parent_id", parentIds)
                // 子单号会回收复用，作废墓碑行不计入子单数
                .ne("status", 900)
                .groupBy("parent_id");
        Map<Long, Integer> counts = new LinkedHashMap<>();
        Map<Long, Integer> ranks = new LinkedHashMap<>();
        for (Map<String, Object> row : waybillMapper.selectMaps(wrapper)) {
            Object parentId = row.get("parentId");
            Object cnt = row.get("cnt");
            Object minRank = row.get("minRank");
            if (parentId instanceof Number id) {
                if (cnt instanceof Number number) {
                    counts.put(id.longValue(), number.intValue());
                }
                if (minRank instanceof Number rank) {
                    ranks.put(id.longValue(), rank.intValue());
                }
            }
        }
        for (BizWaybill item : records) {
            int count = counts.getOrDefault(item.getId(), 0);
            item.setChildCount(count);
            item.setHasChildren(count > 0);
            Integer display = item.getStatus();
            if (count > 0 && !WaybillEnums.Status.isVoided(display)) {
                Integer aggregated = WaybillEnums.Status.statusOfRank(ranks.get(item.getId()));
                if (aggregated != null) {
                    display = aggregated;
                }
            }
            item.setDisplayStatus(display);
        }
    }

    /* ---------------- 车次费用分摊（列表派生列） ---------------- */

    /**
     * 填充运单车次费用列：母单行 = 自身 + 未作废子单在全部有效车次上的分摊合计。
     * 取数口径：biz_waybill_fee（V42，row_type=2 分摊结果），按 fee_code 汇总；费用表按 dept_id 参与数据权限过滤。
     */
    private void fillTripFees(List<BizWaybill> records) {
        if (records == null || records.isEmpty()) {
            return;
        }
        List<Long> parentIds = records.stream().map(BizWaybill::getId).toList();
        Map<Long, Long> childToParent = childParents(parentIds);
        List<Long> unitIds = new ArrayList<>(parentIds);
        unitIds.addAll(childToParent.keySet());

        QueryWrapper<BizWaybillFee> wrapper = new QueryWrapper<>();
        wrapper.select("waybill_id", "fee_code", "amount")
                .eq("row_type", 2)
                .eq("fee_status", 1)
                .eq("deleted", 0)
                .in("waybill_id", unitIds)
                .in("fee_code", TRIP_FEE_CODE_LIST);
        Map<Long, Map<String, BigDecimal>> amounts = new HashMap<>();
        for (BizWaybillFee fee : waybillFeeMapper.selectList(wrapper)) {
            Long rootId = childToParent.getOrDefault(fee.getWaybillId(), fee.getWaybillId());
            amounts.computeIfAbsent(rootId, key -> new HashMap<>())
                    .merge(fee.getFeeCode(), nvl(fee.getAmount()), BigDecimal::add);
        }
        for (BizWaybill item : records) {
            Map<String, BigDecimal> byCode = amounts.getOrDefault(item.getId(), Map.of());
            item.setTripPrepaidTransportFee(byCode.getOrDefault("FEE0010", BigDecimal.ZERO));
            item.setTripReturnTransportFee(byCode.getOrDefault("FEE0011", BigDecimal.ZERO));
            item.setTripArrivalTransportFee(byCode.getOrDefault("FEE0012", BigDecimal.ZERO));
            item.setTripPrepaidOilCardFee(byCode.getOrDefault("FEE0013", BigDecimal.ZERO));
            item.setTripWholeInsuranceFee(byCode.getOrDefault("FEE0015", BigDecimal.ZERO));
            item.setTripWholeWeighingFee(byCode.getOrDefault("FEE0014", BigDecimal.ZERO));
            item.setTripBulkLoadFee(byCode.getOrDefault("FEE0016", BigDecimal.ZERO));
            item.setTripBulkUnloadFee(byCode.getOrDefault("FEE0017", BigDecimal.ZERO));
            item.setTripArrivalUnloadFee(byCode.getOrDefault("FEE0019", BigDecimal.ZERO));
            item.setTripArrivalOtherFee(byCode.getOrDefault("FEE0020", BigDecimal.ZERO));
        }
    }

    /**
     * 运单级直达成本列：派送费/派送其他费/外转费/外转送货费。
     * 取 biz_waybill_fee 来源事实（row_type=1、fee_level=1），子单金额归母单展示。
     */
    private void fillDirectFees(List<BizWaybill> records) {
        if (records == null || records.isEmpty()) {
            return;
        }
        List<Long> parentIds = records.stream().map(BizWaybill::getId).toList();
        Map<Long, Long> childToParent = childParents(parentIds);
        List<Long> unitIds = new ArrayList<>(parentIds);
        unitIds.addAll(childToParent.keySet());

        QueryWrapper<BizWaybillFee> wrapper = new QueryWrapper<>();
        wrapper.select("waybill_id", "fee_code", "amount")
                .eq("row_type", 1)
                .eq("fee_level", 1)
                .eq("fee_status", 1)
                .eq("deleted", 0)
                .in("waybill_id", unitIds)
                .in("fee_code", DIRECT_FEE_CODE_LIST);
        Map<Long, Map<String, BigDecimal>> amounts = new HashMap<>();
        for (BizWaybillFee fee : waybillFeeMapper.selectList(wrapper)) {
            Long rootId = childToParent.getOrDefault(fee.getWaybillId(), fee.getWaybillId());
            amounts.computeIfAbsent(rootId, key -> new HashMap<>())
                    .merge(fee.getFeeCode(), nvl(fee.getAmount()), BigDecimal::add);
        }
        for (BizWaybill item : records) {
            Map<String, BigDecimal> byCode = amounts.getOrDefault(item.getId(), Map.of());
            item.setDispatchFee(byCode.getOrDefault("FEE0022", BigDecimal.ZERO));
            item.setDispatchOtherFee(byCode.getOrDefault("FEE0026", BigDecimal.ZERO));
            item.setTransferFee(byCode.getOrDefault("FEE0023", BigDecimal.ZERO));
            item.setTransferDeliveryFee(byCode.getOrDefault("FEE0027", BigDecimal.ZERO));
        }
    }

    /** 未作废子单 id → 母单 id；逻辑删除由拦截器处理 */
    private Map<Long, Long> childParents(Collection<Long> parentIds) {
        Map<Long, Long> map = new LinkedHashMap<>();
        if (parentIds == null || parentIds.isEmpty()) {
            return map;
        }
        List<Long> ids = new ArrayList<>(parentIds);
        for (int start = 0; start < ids.size(); start += CHILD_QUERY_CHUNK) {
            List<Long> chunk = ids.subList(start, Math.min(start + CHILD_QUERY_CHUNK, ids.size()));
            QueryWrapper<BizWaybill> wrapper = new QueryWrapper<>();
            wrapper.select("id AS id", "parent_id AS parentId")
                    .eq("is_child", 1)
                    .ne("status", 900)
                    .in("parent_id", chunk);
            for (Map<String, Object> row : waybillMapper.selectMaps(wrapper)) {
                Object id = row.get("id");
                Object parentId = row.get("parentId");
                if (id instanceof Number childId && parentId instanceof Number pid) {
                    map.put(childId.longValue(), pid.longValue());
                }
            }
        }
        return map;
    }

    /** 子单 id → 母单 id（仅传入 id 中属于未作废子单的部分） */
    private Map<Long, Long> parentByChildIds(Collection<Long> waybillIds) {
        Map<Long, Long> map = new HashMap<>();
        if (waybillIds == null || waybillIds.isEmpty()) {
            return map;
        }
        List<Long> ids = new ArrayList<>(waybillIds);
        for (int start = 0; start < ids.size(); start += CHILD_QUERY_CHUNK) {
            List<Long> chunk = ids.subList(start, Math.min(start + CHILD_QUERY_CHUNK, ids.size()));
            QueryWrapper<BizWaybill> wrapper = new QueryWrapper<>();
            wrapper.select("id AS id", "parent_id AS parentId")
                    .eq("is_child", 1)
                    .ne("status", 900)
                    .in("id", chunk);
            for (Map<String, Object> row : waybillMapper.selectMaps(wrapper)) {
                Object id = row.get("id");
                Object parentId = row.get("parentId");
                if (id instanceof Number childId && parentId instanceof Number pid) {
                    map.put(childId.longValue(), pid.longValue());
                }
            }
        }
        return map;
    }

    /**
     * 费用列表头筛选：按费用表汇总到母单后转成主查询的 id 条件。
     * 口径说明：无分摊记录的运单在列表显示 0，因此区间包含 0 时必须把“无记录”的运单也纳入；
     * 用排除法实现（只排除有记录且金额落在区间外的母单），避免全量扫描运单表。
     * 返回 null 表示本次没有费用筛选；多列同时筛选时 include 取交集、exclude 取并集。
     */
    private FeeFilterIds resolveFeeFilterIds(Map<String, String> filters) {
        if (filters == null || filters.isEmpty()) {
            return null;
        }
        List<String> activeKeys = new ArrayList<>();
        for (String key : TRIP_FEE_CODES.keySet()) {
            if (StringUtils.hasText(filters.get(key))) {
                activeKeys.add(key);
            }
        }
        if (activeKeys.isEmpty()) {
            return null;
        }
        Set<Long> include = null;
        Set<Long> exclude = new HashSet<>();
        for (String key : activeKeys) {
            BigDecimal[] range = parseFeeRange(filters.get(key));
            if (range == null) {
                continue;
            }
            Map<Long, BigDecimal> sums = feeRootSums(TRIP_FEE_CODES.get(key));
            if (inRange(BigDecimal.ZERO, range[0], range[1])) {
                // 区间包含 0：无费用记录的母单默认命中，只需排除金额落区间外的有记录母单
                sums.forEach((rootId, total) -> {
                    if (!inRange(total, range[0], range[1])) {
                        exclude.add(rootId);
                    }
                });
            } else {
                Set<Long> matched = new HashSet<>();
                sums.forEach((rootId, total) -> {
                    if (inRange(total, range[0], range[1])) {
                        matched.add(rootId);
                    }
                });
                if (include == null) {
                    include = matched;
                } else {
                    include.retainAll(matched);
                }
                if (include.isEmpty()) {
                    return new FeeFilterIds(Set.of(), exclude);
                }
            }
        }
        return new FeeFilterIds(include, exclude);
    }

    /** 按费用项汇总到母单（子单归母单），只返回有分摊记录的母单 */
    private Map<Long, BigDecimal> feeRootSums(String feeCode) {
        QueryWrapper<BizWaybillFee> wrapper = new QueryWrapper<>();
        wrapper.select("waybill_id", "amount")
                .eq("row_type", 2)
                .eq("fee_status", 1)
                .eq("deleted", 0)
                .eq("fee_code", feeCode);
        List<BizWaybillFee> rows = waybillFeeMapper.selectList(wrapper);
        if (rows.isEmpty()) {
            return Map.of();
        }
        Set<Long> unitIds = new HashSet<>();
        for (BizWaybillFee row : rows) {
            if (row.getWaybillId() != null) {
                unitIds.add(row.getWaybillId());
            }
        }
        Map<Long, Long> parentByChild = parentByChildIds(unitIds);
        Map<Long, BigDecimal> sums = new HashMap<>();
        for (BizWaybillFee row : rows) {
            Long rootId = parentByChild.getOrDefault(row.getWaybillId(), row.getWaybillId());
            if (rootId == null) {
                continue;
            }
            sums.merge(rootId, nvl(row.getAmount()), BigDecimal::add);
        }
        return sums;
    }

    /** 解析费用区间：空值返回 null；单值按等值；~ 分隔为闭区间 */
    private BigDecimal[] parseFeeRange(String raw) {
        String value = raw == null ? "" : raw.trim();
        if (value.isEmpty()) {
            return null;
        }
        try {
            if (!value.contains("~")) {
                BigDecimal single = new BigDecimal(value);
                return new BigDecimal[]{single, single};
            }
            String[] parts = value.split("~", -1);
            String minText = parts.length > 0 ? parts[0].trim() : "";
            String maxText = parts.length > 1 ? parts[1].trim() : "";
            BigDecimal min = minText.isEmpty() ? null : new BigDecimal(minText);
            BigDecimal max = maxText.isEmpty() ? null : new BigDecimal(maxText);
            if (min == null && max == null) {
                return null;
            }
            return new BigDecimal[]{min, max};
        } catch (NumberFormatException ex) {
            // 非法数值忽略该筛选，避免整页报错
            return null;
        }
    }

    private boolean inRange(BigDecimal value, BigDecimal min, BigDecimal max) {
        BigDecimal amount = value == null ? BigDecimal.ZERO : value;
        return (min == null || amount.compareTo(min) >= 0)
                && (max == null || amount.compareTo(max) <= 0);
    }

    private void applyFeeFilter(QueryWrapper<BizWaybill> wrapper, FeeFilterIds filter) {
        if (filter == null) {
            return;
        }
        if (filter.include() != null) {
            if (filter.include().isEmpty()) {
                wrapper.in("id", List.of(-1L));
            } else {
                wrapper.and(x -> applyIdInGroup(x, "id", filter.include()));
            }
        }
        applyIdNotInChunked(wrapper, "id", filter.exclude());
    }

    /** 费用筛选条件：include=null 表示不限制；exclude 为有记录但金额不匹配的母单 */
    private record FeeFilterIds(Set<Long> include, Set<Long> exclude) {
    }

    private static Map<String, String> buildTripFeeCodes() {
        Map<String, String> map = new LinkedHashMap<>();
        map.put("tripPrepaidTransportFee", "FEE0010");
        map.put("tripReturnTransportFee", "FEE0011");
        map.put("tripArrivalTransportFee", "FEE0012");
        map.put("tripPrepaidOilCardFee", "FEE0013");
        map.put("tripWholeInsuranceFee", "FEE0015");
        map.put("tripWholeWeighingFee", "FEE0014");
        map.put("tripBulkLoadFee", "FEE0016");
        map.put("tripBulkUnloadFee", "FEE0017");
        map.put("tripArrivalUnloadFee", "FEE0019");
        map.put("tripArrivalOtherFee", "FEE0020");
        return Map.copyOf(map);
    }

    private BigDecimal nvl(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private Summary summary(WaybillListQuery query, FeeFilterIds feeFilter,
                            StatusFilter statusFilter) {
        String cacheKey = summaryCacheKey(query, feeFilter);
        if (cacheKey != null) {
            Summary cached = summaryCache.get(cacheKey);
            if (cached != null) {
                return cached;
            }
        }
        Map<String, TextFilterMode> modes = TextFilterMode.parse(query.getFilterModes());
        QueryWrapper<BizWaybill> wrapper = new QueryWrapper<>();
        wrapper.eq("is_child", 0);
        applyFeeFilter(wrapper, feeFilter);
        applyFilters(wrapper, query.getFilters(), modes, statusFilter);
        String[] selects = new String[SUMMARY_FIELDS.length + 1];
        selects[0] = "COUNT(*) AS total_count";
        for (int i = 0; i < SUMMARY_FIELDS.length; i++) {
            selects[i + 1] = "IFNULL(SUM(" + SUMMARY_FIELDS[i][0] + "), 0) AS " + SUMMARY_FIELDS[i][1];
        }
        wrapper.select(selects);
        List<Map<String, Object>> rows = waybillMapper.selectMaps(wrapper);
        Map<String, Object> row = rows.isEmpty() ? Map.of() : rows.get(0);
        Map<String, BigDecimal> summary = new LinkedHashMap<>();
        for (String[] field : SUMMARY_FIELDS) {
            summary.put(field[1], toDecimal(row.get(field[1])));
        }
        Summary result = new Summary(toLong(row.get("total_count")), summary);
        if (cacheKey != null) {
            summaryCache.put(cacheKey, result);
        }
        return result;
    }

    /** 缓存键包含用户、机构、范围与全部筛选条件；超大费用 ID 集不缓存，避免键膨胀 */
    private String summaryCacheKey(WaybillListQuery query, FeeFilterIds feeFilter) {
        if (feeFilter != null
                && feeFilter.include().size() + feeFilter.exclude().size() > 500) {
            return null;
        }
        DataScopeContext context = DataScopeContext.current();
        long userId = context == null || context.getUserId() == null ? 0L : context.getUserId();
        long deptId = context == null || context.getDeptId() == null ? 0L : context.getDeptId();
        int scope = context == null || context.getScope() == null ? 0 : context.getScope();
        int filterHash = Objects.hash(query.getFilters(), query.getFilterModes(), feeFilter);
        return "wb-summary:" + userId + ":" + deptId + ":" + scope + ":" + filterHash;
    }

    private long toLong(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value == null) {
            return 0L;
        }
        try {
            return Long.parseLong(value.toString());
        } catch (NumberFormatException ex) {
            return 0L;
        }
    }

    private record Summary(long total, Map<String, BigDecimal> values) {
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

    private Map<String, BigDecimal> totals(Integer quantity, BigDecimal weight, BigDecimal volume) {
        Map<String, BigDecimal> totals = new LinkedHashMap<>();
        totals.put("quantity", BigDecimal.valueOf(quantity == null ? 0 : quantity));
        totals.put("weight", weight == null ? BigDecimal.ZERO : weight);
        totals.put("volume", volume == null ? BigDecimal.ZERO : volume);
        return totals;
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
        // 文本列（支持 filterModes 六种模式）
        for (String key : List.of("waybillNo", "relatedNo", "customerName", "destName", "senderName",
                "receiverName", "routeName", "createByName", "originHubName", "deptName",
                "destProvinceName", "destCityName", "destDistrictName", "salesName",
                "senderPhone", "senderAddress", "customerPhone", "receiverPhone", "receiverAddress",
                "goodsName", "goodsType", "goodsRemark", "payeeName", "bankName", "bankCardNo",
                "remark", "preOrderNo", "packageType", "companyName")) {
            map.put(key, new FilterField(camelToSnake(key), FilterType.TEXT));
        }
        // 枚举多选
        for (String key : List.of("status", "bizType", "payMethod", "deliveryMethod",
                "needReceipt", "waitNotice", "routeEndType")) {
            map.put(key, new FilterField(camelToSnake(key), FilterType.ENUM_MULTI));
        }
        // 数值区间
        for (String key : List.of("quantity", "weight", "volume", "freightFee", "deliveryFee",
                "pickupFee", "otherFee", "receiptFee", "makeBillFee", "insuranceFee",
                "declaredValue", "totalFee", "cashBack", "oweBack", "rebateTotal", "validFreight",
                "prepaidFee", "collectFee", "monthlyFee", "returnFee", "codAmount",
                "receiptCount", "routeNodeCount", "childSeq")) {
            map.put(key, new FilterField(camelToSnake(key), FilterType.NUMBER_RANGE));
        }
        // 日期区间
        map.put("createTime", new FilterField("create_time", FilterType.DATETIME_RANGE));
        // 网点/机构 id
        for (String key : List.of("destHubId", "originHubId", "deptId", "companyDeptId")) {
            map.put(key, new FilterField(camelToSnake(key), FilterType.ID));
        }
        return Map.copyOf(map);
    }

    private static Map<String, String> buildSortFields() {
        Map<String, String> map = new LinkedHashMap<>();
        map.put("waybillNo", "waybill_no");
        map.put("relatedNo", "related_no");
        map.put("customerName", "customer_name");
        map.put("destName", "dest_name");
        map.put("destHubName", "dest_hub_name");
        map.put("senderName", "sender_name");
        map.put("receiverName", "receiver_name");
        map.put("bizType", "biz_type");
        map.put("routeName", "route_name");
        map.put("quantity", "quantity");
        map.put("weight", "weight");
        map.put("volume", "volume");
        map.put("payMethod", "pay_method");
        map.put("freightFee", "freight_fee");
        map.put("declaredValue", "declared_value");
        map.put("validFreight", "valid_freight");
        map.put("codAmount", "cod_amount");
        map.put("createByName", "create_by_name");
        map.put("companyName", "company_name");
        map.put("createTime", "create_time");
        map.put("totalFee", "total_fee");
        map.put("deliveryFee", "delivery_fee");
        map.put("pickupFee", "pickup_fee");
        map.put("otherFee", "other_fee");
        map.put("receiptFee", "receipt_fee");
        map.put("makeBillFee", "make_bill_fee");
        map.put("insuranceFee", "insurance_fee");
        map.put("cashBack", "cash_back");
        map.put("oweBack", "owe_back");
        map.put("rebateTotal", "rebate_total");
        map.put("prepaidFee", "prepaid_fee");
        map.put("collectFee", "collect_fee");
        map.put("monthlyFee", "monthly_fee");
        map.put("returnFee", "return_fee");
        map.put("receiptCount", "receipt_count");
        map.put("childSeq", "child_seq");
        map.put("routeNodeCount", "route_node_count");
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
        TEXT, ENUM_MULTI, NUMBER_RANGE, DATETIME_RANGE, ID
    }

    private record FilterField(String column, FilterType type) {
    }
}
