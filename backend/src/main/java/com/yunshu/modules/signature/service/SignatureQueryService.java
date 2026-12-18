package com.yunshu.modules.signature.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yunshu.common.datascope.DataScopeContext;
import com.yunshu.common.filter.TextFilterMode;
import com.yunshu.modules.delivery.dto.DispatchArrivalDTO;
import com.yunshu.modules.operation.constant.WaybillEnums;
import com.yunshu.modules.operation.entity.BizWaybill;
import com.yunshu.modules.operation.mapper.BizWaybillMapper;
import com.yunshu.modules.signature.constant.SignatureEnums;
import com.yunshu.modules.signature.dto.SignatureListQuery;
import com.yunshu.modules.signature.entity.BizSignCancelApply;
import com.yunshu.modules.signature.mapper.BizSignCancelApplyMapper;
import com.yunshu.modules.signature.mapper.SignatureQueryMapper;
import com.yunshu.modules.signature.vo.CancelApplyPageVO;
import com.yunshu.modules.signature.vo.SignaturePageVO;
import com.yunshu.modules.signature.vo.SignatureWaybillVO;
import com.yunshu.modules.transfer.mapper.TransferOutListMapper;
import com.yunshu.modules.transport.entity.BizWaybillFee;
import com.yunshu.modules.transport.mapper.BizWaybillFeeMapper;
import com.yunshu.modules.transport.service.FeeLedgerService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 签收管理列表查询。
 * 待签收 = 100/110/120；已签收 = 130 + 最新一条未撤销取消申请。
 * 记录表/费用表条件先查 ID 集合再回主查询 IN，避免 WHERE 子查询触发数据权限守卫。
 */
@Service
@RequiredArgsConstructor
public class SignatureQueryService {

    private static final int MAX_PAGE_SIZE = 100;

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final String[] PENDING_SUMMARY_FIELDS = {"quantity", "weight", "volume", "collect_fee", "cod_amount"};

    private static final String[] SIGNED_SUMMARY_FIELDS = {"quantity", "weight", "volume"};

    private final BizWaybillMapper waybillMapper;
    private final BizSignCancelApplyMapper applyMapper;
    private final BizWaybillFeeMapper feeMapper;
    private final SignatureQueryMapper queryMapper;
    private final TransferOutListMapper listMapper;
    private final FeeLedgerService feeLedger;

    /* ============================================================
       待签收
       ============================================================ */

    public SignaturePageVO pagePending(SignatureListQuery query) {
        int pageNum = normalizePage(query.getPage());
        int pageSize = normalizePageSize(query.getPageSize());
        QueryWrapper<BizWaybill> wrapper = buildPendingWrapper(query);

        Page<BizWaybill> page = waybillMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
        List<SignatureWaybillVO> records = toVos(page.getRecords());

        SignaturePageVO vo = new SignaturePageVO();
        vo.setData(records);
        vo.setTotal(page.getTotal());
        vo.setPage(pageNum);
        vo.setPageSize(pageSize);
        vo.setSummary(pendingSummary(query));
        return vo;
    }

    private QueryWrapper<BizWaybill> buildPendingWrapper(SignatureListQuery query) {
        Map<String, TextFilterMode> modes = TextFilterMode.parse(query.getFilterModes());
        QueryWrapper<BizWaybill> wrapper = new QueryWrapper<>();
        wrapper.in("status", SignatureEnums.SIGNABLE_STATUS);
        applyFilters(wrapper, query.getFilters(), modes, "");
        applyArriveTimeFilter(wrapper, query.getFilters(), "");
        applySort(wrapper, query.getSortBy(), query.getSortOrder());
        if (query.getIds() != null && !query.getIds().isEmpty()) {
            wrapper.in("id", query.getIds());
        }
        return wrapper;
    }

    private Map<String, BigDecimal> pendingSummary(SignatureListQuery query) {
        QueryWrapper<BizWaybill> wrapper = buildPendingWrapper(query);
        String[] selects = new String[PENDING_SUMMARY_FIELDS.length];
        for (int i = 0; i < PENDING_SUMMARY_FIELDS.length; i++) {
            selects[i] = "IFNULL(SUM(" + PENDING_SUMMARY_FIELDS[i] + "), 0) AS " + PENDING_SUMMARY_FIELDS[i];
        }
        wrapper.select(selects);
        List<Map<String, Object>> rows = waybillMapper.selectMaps(wrapper);
        Map<String, Object> row = rows.isEmpty() ? Map.of() : rows.get(0);
        Map<String, BigDecimal> summary = new LinkedHashMap<>();
        for (String field : PENDING_SUMMARY_FIELDS) {
            summary.put(camel(field), toDecimal(row.get(field)));
        }
        return summary;
    }

    /* ============================================================
       已签收
       ============================================================ */

    public SignaturePageVO pageSigned(SignatureListQuery query) {
        int pageNum = normalizePage(query.getPage());
        int pageSize = normalizePageSize(query.getPageSize());
        boolean[] empty = {false};
        QueryWrapper<BizWaybill> wrapper = buildSignedWrapper(query, "", empty);
        if (empty[0]) {
            return emptyPage(pageNum, pageSize, signedZeroSummary());
        }

        Page<BizWaybill> page = waybillMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
        List<SignatureWaybillVO> records = enrichSigned(page.getRecords());

        SignaturePageVO vo = new SignaturePageVO();
        vo.setData(records);
        vo.setTotal(page.getTotal());
        vo.setPage(pageNum);
        vo.setPageSize(pageSize);
        vo.setSummary(signedSummary(query));
        return vo;
    }

    /**
     * @param prefix 运单列前缀：主查询传空串；费用合计 JOIN 查询传 "w."
     * @param empty  出参：筛选条件确定无结果时置 true
     */
    private QueryWrapper<BizWaybill> buildSignedWrapper(SignatureListQuery query, String prefix, boolean[] empty) {
        Map<String, TextFilterMode> modes = TextFilterMode.parse(query.getFilterModes());
        Map<String, String> filters = query.getFilters() == null ? Map.of() : query.getFilters();
        QueryWrapper<BizWaybill> wrapper = new QueryWrapper<>();
        wrapper.eq(prefix + "status", SignatureEnums.SIGNED);
        applyFilters(wrapper, filters, modes, prefix);
        applyArriveTimeFilter(wrapper, filters, prefix);
        applyApproveFilter(wrapper, filters.get("approveStatus"), prefix, empty);
        applyFeeFilter(wrapper, filters, prefix, empty);
        if (prefix.isEmpty()) {
            applySort(wrapper, query.getSortBy(), query.getSortOrder());
        }
        if (query.getIds() != null && !query.getIds().isEmpty()) {
            wrapper.in(prefix + "id", query.getIds());
        }
        return wrapper;
    }

    private Map<String, BigDecimal> signedSummary(SignatureListQuery query) {
        boolean[] empty = {false};
        QueryWrapper<BizWaybill> wrapper = buildSignedWrapper(query, "", empty);
        if (empty[0]) {
            return signedZeroSummary();
        }
        StringBuilder select = new StringBuilder();
        for (String field : SIGNED_SUMMARY_FIELDS) {
            if (!select.isEmpty()) {
                select.append(", ");
            }
            select.append("IFNULL(SUM(").append(field).append("), 0) AS ").append(field);
        }
        wrapper.select(select.toString());
        List<Map<String, Object>> rows = waybillMapper.selectMaps(wrapper);
        Map<String, Object> row = rows.isEmpty() ? Map.of() : rows.get(0);
        Map<String, BigDecimal> summary = new LinkedHashMap<>();
        for (String field : SIGNED_SUMMARY_FIELDS) {
            summary.put(camel(field), toDecimal(row.get(field)));
        }

        boolean[] feeEmpty = {false};
        QueryWrapper<BizWaybill> feeWrapper = buildSignedWrapper(query, "w.", feeEmpty);
        if (!feeEmpty[0]) {
            feeWrapper.apply("f.row_type = 1 AND f.fee_level = 1 AND f.fee_status = 1 AND f.deleted = 0")
                    .apply("w.deleted = 0");
            String segment = feeWrapper.getCustomSqlSegment();
            String onExtra = segment.replaceFirst("^\\s*WHERE\\s*", "");
            Map<String, Object> feeRow = queryMapper.selectSignFeeSummary(onExtra, feeWrapper);
            if (feeRow != null) {
                summary.put("dispatchFee", toDecimal(feeRow.get("dispatch_fee")));
                summary.put("transferFee", toDecimal(feeRow.get("transfer_fee")));
                summary.put("transferDeliveryFee", toDecimal(feeRow.get("transfer_delivery_fee")));
            }
        }
        if (!summary.containsKey("dispatchFee")) {
            summary.put("dispatchFee", BigDecimal.ZERO);
            summary.put("transferFee", BigDecimal.ZERO);
            summary.put("transferDeliveryFee", BigDecimal.ZERO);
        }
        return summary;
    }

    private void applyApproveFilter(QueryWrapper<BizWaybill> wrapper, String raw, String prefix,
                                    boolean[] empty) {
        List<Integer> values = parseInts(raw);
        if (values.isEmpty()) {
            return;
        }
        Map<Long, BizSignCancelApply> latest = latestApplyMap(null);
        List<Long> matched = new ArrayList<>();
        for (Map.Entry<Long, BizSignCancelApply> entry : latest.entrySet()) {
            if (values.contains(entry.getValue().getApproveStatus())) {
                matched.add(entry.getKey());
            }
        }
        boolean includeNone = values.contains(-1);
        if (includeNone) {
            if (latest.isEmpty()) {
                return;
            }
            if (matched.isEmpty()) {
                wrapper.notIn(prefix + "id", latest.keySet());
            } else {
                wrapper.and(w -> w.notIn(prefix + "id", latest.keySet()).or().in(prefix + "id", matched));
            }
            return;
        }
        if (matched.isEmpty()) {
            empty[0] = true;
            wrapper.eq(prefix + "id", -1L);
        } else {
            wrapper.in(prefix + "id", matched);
        }
    }

    /** 三项费用筛选：费用表按运单聚合后与运单主查询取交集 */
    private void applyFeeFilter(QueryWrapper<BizWaybill> wrapper, Map<String, String> filters,
                                String prefix, boolean[] empty) {
        Set<Long> matched = null;
        matched = intersect(matched, feeMatchedIds(filters, "dispatchFee", FeeLedgerService.DISPATCH_FEE));
        matched = intersect(matched, feeMatchedIds(filters, "transferFee", FeeLedgerService.TRANSFER_FEE));
        matched = intersect(matched, feeMatchedIds(filters, "transferDeliveryFee", FeeLedgerService.TRANSFER_DELIVERY_FEE));
        if (matched == null) {
            return;
        }
        if (matched.isEmpty()) {
            empty[0] = true;
            wrapper.eq(prefix + "id", -1L);
        } else {
            wrapper.in(prefix + "id", matched);
        }
    }

    private Set<Long> intersect(Set<Long> current, Set<Long> next) {
        if (next == null) {
            return current;
        }
        if (current == null) {
            return next;
        }
        current.retainAll(next);
        return current;
    }

    private Set<Long> feeMatchedIds(Map<String, String> filters, String key, String feeCode) {
        String raw = trimToNull(filters.get(key));
        if (raw == null) {
            return null;
        }
        BigDecimal[] range = parseNumberRange(raw);
        if (range == null) {
            return null;
        }
        QueryWrapper<BizWaybillFee> wrapper = new QueryWrapper<>();
        wrapper.select("waybill_id", "IFNULL(SUM(amount), 0) AS total")
                .eq("row_type", 1)
                .eq("fee_level", 1)
                .eq("fee_status", 1)
                .eq("fee_code", feeCode)
                .groupBy("waybill_id");
        applyHaving(wrapper, "IFNULL(SUM(amount), 0)", range);
        Set<Long> ids = new LinkedHashSet<>();
        for (Map<String, Object> row : feeMapper.selectMaps(wrapper)) {
            Object id = row.get("waybill_id");
            if (id instanceof Number number) {
                ids.add(number.longValue());
            }
        }
        return ids;
    }

    private void applyHaving(QueryWrapper<BizWaybillFee> wrapper, String expression, BigDecimal[] range) {
        StringBuilder having = new StringBuilder();
        if (range[0] != null) {
            having.append(expression).append(" >= ").append(range[0].toPlainString());
        }
        if (range[1] != null) {
            if (!having.isEmpty()) {
                having.append(" AND ");
            }
            having.append(expression).append(" <= ").append(range[1].toPlainString());
        }
        if (!having.isEmpty()) {
            wrapper.having(having.toString());
        }
    }

    private List<SignatureWaybillVO> enrichSigned(List<BizWaybill> records) {
        List<SignatureWaybillVO> result = toVos(records);
        List<Long> ids = records.stream().map(BizWaybill::getId).filter(Objects::nonNull).toList();
        if (ids.isEmpty()) {
            return result;
        }
        Map<Long, Map<String, BigDecimal>> costs = feeLedger.waybillDirectCosts(ids);
        Map<Long, LocalDateTime> arrivals = latestArrivals(ids);
        Map<Long, BizSignCancelApply> latest = latestApplyMap(ids);
        for (SignatureWaybillVO vo : result) {
            Map<String, BigDecimal> amounts = costs.get(vo.getId());
            if (amounts != null) {
                vo.setDispatchFee(amounts.get(FeeLedgerService.DISPATCH_FEE));
                vo.setTransferFee(amounts.get(FeeLedgerService.TRANSFER_FEE));
                vo.setTransferDeliveryFee(amounts.get(FeeLedgerService.TRANSFER_DELIVERY_FEE));
            }
            vo.setArriveTime(arrivals.get(vo.getId()));
            BizSignCancelApply apply = latest.get(vo.getId());
            if (apply != null) {
                vo.setApproveStatus(apply.getApproveStatus());
                vo.setApproveText(SignatureEnums.ApproveStatus.labelOf(apply.getApproveStatus()));
                vo.setApproveTip(apply.getApproveTip());
                vo.setBeforeStatus(apply.getBeforeStatus());
                vo.setBeforeStatusText(WaybillEnums.Status.labelOf(apply.getBeforeStatus()));
            } else {
                vo.setApproveStatus(-1);
                vo.setApproveText("无申请");
            }
        }
        return result;
    }

    /** 运单最近一段车次目的网点到站时间，归属车次机构，固定系统上下文取数 */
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

    /* ============================================================
       取消签收申请列表
       ============================================================ */

    public CancelApplyPageVO pageCancelApplies(SignatureListQuery query) {
        int pageNum = normalizePage(query.getPage());
        int pageSize = normalizePageSize(query.getPageSize());
        QueryWrapper<BizSignCancelApply> wrapper = buildApplyWrapper(query);
        Page<BizSignCancelApply> page = applyMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
        enrichApplies(page.getRecords());

        CancelApplyPageVO vo = new CancelApplyPageVO();
        vo.setData(page.getRecords());
        vo.setTotal(page.getTotal());
        vo.setPage(pageNum);
        vo.setPageSize(pageSize);
        return vo;
    }

    private QueryWrapper<BizSignCancelApply> buildApplyWrapper(SignatureListQuery query) {
        Map<String, TextFilterMode> modes = TextFilterMode.parse(query.getFilterModes());
        Map<String, String> filters = query.getFilters() == null ? Map.of() : query.getFilters();
        QueryWrapper<BizSignCancelApply> wrapper = new QueryWrapper<>();

        applyText(wrapper, "apply_no", filters.get("applyNo"), mode(modes, "applyNo"));
        applyText(wrapper, "waybill_no", filters.get("waybillNo"), mode(modes, "waybillNo"));
        applyText(wrapper, "apply_reason", filters.get("applyReason"), mode(modes, "applyReason"));
        applyText(wrapper, "apply_user_name", filters.get("applyUserName"), mode(modes, "applyUserName"));
        applyText(wrapper, "approve_user_name", filters.get("approveUserName"), mode(modes, "approveUserName"));
        applyText(wrapper, "approve_remark", filters.get("approveRemark"), mode(modes, "approveRemark"));
        applyMulti(wrapper, "approve_status", filters.get("approveStatus"));
        applyDateRange(wrapper, "apply_time", filters.get("applyTime"));
        applyDateRange(wrapper, "approve_time", filters.get("approveTime"));

        List<Integer> statuses = parseInts(filters.get("status"));
        if (!statuses.isEmpty()) {
            List<Long> ids = waybillIdsByStatus(statuses);
            if (ids.isEmpty()) {
                wrapper.eq("id", -1L);
            } else {
                wrapper.in("waybill_id", ids);
            }
        }
        applyApplySort(wrapper, query.getSortBy(), query.getSortOrder());
        return wrapper;
    }

    private List<Long> waybillIdsByStatus(List<Integer> statuses) {
        QueryWrapper<BizWaybill> wrapper = new QueryWrapper<>();
        wrapper.select("id").in("status", statuses);
        List<Long> ids = new ArrayList<>();
        for (BizWaybill row : waybillMapper.selectList(wrapper)) {
            if (row.getId() != null) {
                ids.add(row.getId());
            }
        }
        return ids;
    }

    private void enrichApplies(List<BizSignCancelApply> records) {
        if (records == null || records.isEmpty()) {
            return;
        }
        List<Long> ids = records.stream().map(BizSignCancelApply::getWaybillId)
                .filter(Objects::nonNull).distinct().toList();
        Map<Long, BizWaybill> waybills = new HashMap<>();
        if (!ids.isEmpty()) {
            for (BizWaybill waybill : waybillMapper.selectBatchIds(ids)) {
                waybills.put(waybill.getId(), waybill);
            }
        }
        for (BizSignCancelApply apply : records) {
            BizWaybill waybill = waybills.get(apply.getWaybillId());
            if (waybill != null) {
                apply.setStatus(waybill.getStatus());
                apply.setStatusText(WaybillEnums.Status.labelOf(waybill.getStatus()));
            }
            apply.setBeforeStatusText(WaybillEnums.Status.labelOf(apply.getBeforeStatus()));
            apply.setApproveStatusText(SignatureEnums.ApproveStatus.labelOf(apply.getApproveStatus()));
        }
    }

    /* ============================================================
       公共
       ============================================================ */

    /** 最新一条未撤销申请：waybillId -> apply。不对已通过/已驳回做过滤。 */
    public Map<Long, BizSignCancelApply> latestApplyMap(List<Long> waybillIds) {
        QueryWrapper<BizSignCancelApply> wrapper = new QueryWrapper<>();
        wrapper.ne("approve_status", SignatureEnums.ApproveStatus.REVOKED.getCode());
        if (waybillIds != null && !waybillIds.isEmpty()) {
            wrapper.in("waybill_id", waybillIds);
        }
        wrapper.orderByDesc("apply_time").orderByDesc("id");
        Map<Long, BizSignCancelApply> map = new LinkedHashMap<>();
        List<BizSignCancelApply> rows = applyMapper.selectList(wrapper);
        for (BizSignCancelApply row : rows) {
            if (row.getWaybillId() != null) {
                map.putIfAbsent(row.getWaybillId(), row);
            }
        }
        return map;
    }

    private List<SignatureWaybillVO> toVos(List<BizWaybill> records) {
        List<SignatureWaybillVO> result = new ArrayList<>();
        if (records == null) {
            return result;
        }
        for (BizWaybill record : records) {
            SignatureWaybillVO vo = new SignatureWaybillVO();
            BeanUtils.copyProperties(record, vo);
            result.add(vo);
        }
        return result;
    }

    private SignaturePageVO emptyPage(long page, long pageSize, Map<String, BigDecimal> summary) {
        SignaturePageVO vo = new SignaturePageVO();
        vo.setData(List.of());
        vo.setTotal(0);
        vo.setPage(page);
        vo.setPageSize(pageSize);
        vo.setSummary(summary);
        return vo;
    }

    private Map<String, BigDecimal> signedZeroSummary() {
        Map<String, BigDecimal> summary = new LinkedHashMap<>();
        for (String field : SIGNED_SUMMARY_FIELDS) {
            summary.put(camel(field), BigDecimal.ZERO);
        }
        summary.put("dispatchFee", BigDecimal.ZERO);
        summary.put("transferFee", BigDecimal.ZERO);
        summary.put("transferDeliveryFee", BigDecimal.ZERO);
        return summary;
    }

    private void applyFilters(QueryWrapper<BizWaybill> wrapper, Map<String, String> filters,
                              Map<String, TextFilterMode> modes, String prefix) {
        if (filters == null || filters.isEmpty()) {
            return;
        }
        for (Map.Entry<String, FilterField> entry : FILTER_FIELDS.entrySet()) {
            String key = entry.getKey();
            FilterField field = entry.getValue();
            String raw = trimToNull(filters.get(key));
            if (raw == null) {
                continue;
            }
            String column = prefix + field.column();
            switch (field.type()) {
                case TEXT -> applyText(wrapper, column, raw, mode(modes, key));
                case ENUM_MULTI -> applyMulti(wrapper, column, raw);
                case NUMBER_RANGE -> applyNumberRange(wrapper, column, raw);
                case DATETIME_RANGE -> applyDateRange(wrapper, column, raw);
                default -> {
                }
            }
        }
    }

    private void applyText(QueryWrapper<?> wrapper, String column, String raw, TextFilterMode textMode) {
        String value = trimToNull(raw);
        if (value == null) {
            return;
        }
        switch (textMode == null ? TextFilterMode.LIKE : textMode) {
            case EXACT -> wrapper.eq(column, value);
            case NE -> wrapper.ne(column, value);
            case LEFT -> wrapper.likeRight(column, value);
            case RIGHT -> wrapper.likeLeft(column, value);
            case BATCH -> {
                List<String> values = TextFilterMode.batchValues(value);
                if (!values.isEmpty()) {
                    wrapper.in(column, values);
                }
            }
            default -> wrapper.like(column, value);
        }
    }

    private void applyMulti(QueryWrapper<?> wrapper, String column, String raw) {
        List<Integer> values = parseInts(raw);
        if (!values.isEmpty()) {
            wrapper.in(column, values);
        }
    }

    private void applyNumberRange(QueryWrapper<?> wrapper, String column, String raw) {
        BigDecimal[] range = parseNumberRange(raw);
        if (range == null) {
            return;
        }
        if (range[0] != null) {
            wrapper.ge(column, range[0]);
        }
        if (range[1] != null) {
            wrapper.le(column, range[1]);
        }
    }

    private void applyDateRange(QueryWrapper<?> wrapper, String column, String raw) {
        String value = trimToNull(raw);
        if (value == null) {
            return;
        }
        String[] parts = value.split("~", -1);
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

    /** 表头「到货时间」筛选：运单表无该字段，先按车次目的网点到货时间取运单 ID，再 IN 落主查询 */
    private void applyArriveTimeFilter(QueryWrapper<BizWaybill> wrapper, Map<String, String> filters,
                                       String prefix) {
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
                () -> queryMapper.selectWaybillIdsByArriveRange(start, end));
        if (ids.isEmpty()) {
            wrapper.eq(prefix + "id", -1L);
            return;
        }
        wrapper.in(prefix + "id", ids);
    }

    private void applySort(QueryWrapper<BizWaybill> wrapper, String sortBy, String sortOrder) {
        String column = sortBy == null ? null : SORT_FIELDS.get(sortBy);
        if (column == null) {
            wrapper.orderByDesc("update_time").orderByDesc("id");
            return;
        }
        if ("asc".equalsIgnoreCase(sortOrder)) {
            wrapper.orderByAsc(column);
        } else {
            wrapper.orderByDesc(column);
        }
        wrapper.orderByDesc("id");
    }

    private void applyApplySort(QueryWrapper<BizSignCancelApply> wrapper, String sortBy, String sortOrder) {
        String column = sortBy == null ? null : APPLY_SORT_FIELDS.get(sortBy);
        if (column == null) {
            wrapper.orderByDesc("apply_time").orderByDesc("id");
            return;
        }
        if ("asc".equalsIgnoreCase(sortOrder)) {
            wrapper.orderByAsc(column);
        } else {
            wrapper.orderByDesc(column);
        }
        wrapper.orderByDesc("id");
    }

    private TextFilterMode mode(Map<String, TextFilterMode> modes, String key) {
        return modes == null ? TextFilterMode.LIKE : TextFilterMode.modeOf(modes, key);
    }

    private BigDecimal[] parseNumberRange(String raw) {
        String value = trimToNull(raw);
        if (value == null) {
            return null;
        }
        String[] parts = value.split("~", -1);
        if (parts.length != 2) {
            return null;
        }
        BigDecimal min = parseDecimal(parts[0].trim());
        BigDecimal max = parseDecimal(parts[1].trim());
        if (min == null && max == null) {
            return null;
        }
        return new BigDecimal[]{min, max};
    }

    private BigDecimal parseDecimal(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        try {
            return new BigDecimal(value);
        } catch (Exception ex) {
            return null;
        }
    }

    private List<Integer> parseInts(String raw) {
        List<Integer> values = new ArrayList<>();
        if (!StringUtils.hasText(raw)) {
            return values;
        }
        for (String part : raw.split(",")) {
            String item = part.trim();
            if (item.isEmpty()) {
                continue;
            }
            try {
                values.add(Integer.parseInt(item));
            } catch (NumberFormatException ignored) {
                // 非法值忽略
            }
        }
        return values;
    }

    private LocalDateTime parseStart(String value) {
        if (value.isEmpty()) {
            return null;
        }
        if (value.length() <= 10) {
            return LocalDate.parse(value.substring(0, 10)).atStartOfDay();
        }
        return LocalDateTime.parse(value, DATE_TIME);
    }

    private LocalDateTime parseEnd(String value) {
        if (value.isEmpty()) {
            return null;
        }
        if (value.length() <= 10) {
            return LocalDate.parse(value.substring(0, 10)).atTime(23, 59, 59);
        }
        return LocalDateTime.parse(value, DATE_TIME);
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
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

    private int normalizePage(int page) {
        return page < 1 ? 1 : page;
    }

    private int normalizePageSize(int pageSize) {
        if (pageSize < 1) {
            return 20;
        }
        return Math.min(pageSize, MAX_PAGE_SIZE);
    }

    private static String camel(String snake) {
        StringBuilder builder = new StringBuilder();
        boolean upper = false;
        for (char ch : snake.toCharArray()) {
            if (ch == '_') {
                upper = true;
            } else {
                builder.append(upper ? Character.toUpperCase(ch) : ch);
                upper = false;
            }
        }
        return builder.toString();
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

    private static final Map<String, FilterField> FILTER_FIELDS = buildFilterFields();

    private static final Map<String, String> SORT_FIELDS = buildSortFields();

    private static final Map<String, String> APPLY_SORT_FIELDS = buildApplySortFields();

    private static Map<String, FilterField> buildFilterFields() {
        Map<String, FilterField> map = new LinkedHashMap<>();
        for (String key : List.of("waybillNo", "receiverName", "receiverPhone", "receiverAddress",
                "customerName", "goodsName", "routeName", "destName", "signName")) {
            map.put(key, new FilterField(camelToSnake(key), FilterType.TEXT));
        }
        for (String key : List.of("status", "routeEndType", "deliveryMethod", "bizType",
                "payMethod", "needReceipt")) {
            map.put(key, new FilterField(camelToSnake(key), FilterType.ENUM_MULTI));
        }
        for (String key : List.of("quantity", "weight", "volume", "collectFee", "codAmount")) {
            map.put(key, new FilterField(camelToSnake(key), FilterType.NUMBER_RANGE));
        }
        for (String key : List.of("createTime", "updateTime", "signTime")) {
            map.put(key, new FilterField(camelToSnake(key), FilterType.DATETIME_RANGE));
        }
        return Map.copyOf(map);
    }

    private static Map<String, String> buildSortFields() {
        Map<String, String> map = new LinkedHashMap<>();
        for (String key : List.of("waybillNo", "receiverName", "receiverPhone", "customerName",
                "goodsName", "routeName", "destName", "signName", "quantity", "weight", "volume",
                "collectFee", "codAmount", "createTime", "updateTime", "signTime")) {
            map.put(key, camelToSnake(key));
        }
        return Map.copyOf(map);
    }

    private static Map<String, String> buildApplySortFields() {
        Map<String, String> map = new LinkedHashMap<>();
        for (String key : List.of("applyNo", "waybillNo", "applyReason", "applyUserName",
                "applyTime", "approveStatus", "approveUserName", "approveTime", "approveRemark",
                "updateTime")) {
            map.put(key, camelToSnake(key));
        }
        return Map.copyOf(map);
    }
}
