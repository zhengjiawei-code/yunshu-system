package com.yunshu.modules.finance.service;

import com.yunshu.common.exception.BizException;
import com.yunshu.modules.finance.constant.FinanceEnums;
import com.yunshu.modules.finance.constant.FinanceEnums.VerifyTab;
import com.yunshu.modules.finance.dto.VerificationListQuery;
import com.yunshu.modules.finance.dto.VerificationSqlQuery;
import com.yunshu.modules.finance.mapper.VerificationQueryMapper;
import com.yunshu.modules.finance.vo.VerificationPageVO;
import com.yunshu.modules.finance.vo.VerificationRowVO;
import com.yunshu.modules.finance.vo.VerificationTabVO;
import com.yunshu.modules.finance.vo.WaybillVerifyInfoVO;
import com.yunshu.modules.finance.vo.WaybillVerifyRowVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.text.Collator;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 核销首页查询：筛选、排序、分页与三态金额聚合全部下推到 SQL。
 * 列表采用两段式：先按条件取当页来源单据 ID，再按 ID 聚合费用/明细，避免整表聚合后回传。
 * 三态金额口径（已核=已审核且已结算；核销中=待审核或已审核未结算；未核=费用−已核−核销中，下限 0）。
 */
@Service
@RequiredArgsConstructor
public class VerificationQueryService {

    /** 运单核销信息：展示顺序即费用项顺序 */
    private static final List<String> WAYBILL_FEE_CODES = List.of(
            "INC01", "INC02", "INC03", "INC04",
            "FEE0024", "FEE0025", "FEE0023", "FEE0027", "FEE0022", "FEE0026", "FEE0029");

    /** 运单核销信息：走 biz_waybill_fee 事实行的费用编码 */
    private static final List<String> WAYBILL_FACT_CODES = List.of(
            "FEE0024", "FEE0025", "FEE0023", "FEE0027", "FEE0022", "FEE0026", "FEE0029");

    private static final int EXPORT_BATCH = 20000;

    private final VerificationQueryMapper queryMapper;

    public VerificationTabVO tab(String key) {
        VerifyTab tab = VerifyTab.of(key);
        VerificationTabVO vo = new VerificationTabVO();
        vo.setKey(tab.name());
        vo.setLabel(tab.getLabel());
        vo.setGroup(tab.getGroup());
        vo.setEntity(tab.getEntity());
        vo.setBillType(tab.getBillType());
        vo.setBusinessType(tab.getBusinessType());
        vo.setDirection(tab.getDirection());
        List<VerificationTabVO.FeeColumnVO> columns = new ArrayList<>();
        for (String code : tab.getCodes()) {
            columns.add(new VerificationTabVO.FeeColumnVO(code, FinanceEnums.feeName(code), tab.signOf(code)));
        }
        vo.setColumns(columns);
        return vo;
    }

    public VerificationPageVO page(VerificationListQuery query) {
        VerifyTab tab = VerifyTab.of(query.getTab());
        int pageSize = query.getPageSize() < 1 ? 20 : Math.min(query.getPageSize(), 100);
        int pageNum = Math.max(query.getPage(), 1);

        VerificationSqlQuery q = buildSqlQuery(tab, query, pageNum, pageSize);
        List<Long> ids = selectPageIds(tab, q);
        List<VerificationRowVO> records = ids.isEmpty()
                ? new ArrayList<>()
                : loadRowsByIds(tab, q, ids);

        long total;
        BigDecimal amount;
        BigDecimal verified;
        BigDecimal pending;
        BigDecimal remaining;
        if (needFallbackSummary(q)) {
            VerificationSqlQuery nq = copy(q);
            nq.setIds(null);
            nq.setNumbersOnly(true);
            nq.setNeedItems(true);
            nq.setNeedGroup(true);
            nq.setOffset(0);
            nq.setLimit(0);
            nq.setOrderBy("NULL");
            List<Map<String, Object>> numbers = selectRows(tab, nq);
            total = numbers.size();
            amount = BigDecimal.ZERO;
            verified = BigDecimal.ZERO;
            pending = BigDecimal.ZERO;
            remaining = BigDecimal.ZERO;
            for (Map<String, Object> row : numbers) {
                amount = amount.add(decimal(row.get("amount")));
                verified = verified.add(decimal(row.get("verified")));
                pending = pending.add(decimal(row.get("pending")));
                remaining = remaining.add(decimal(row.get("remaining")));
            }
        } else if (q.isFactAmount() && "waybill".equals(tab.getEntity())) {
            Map<String, Object> facts = queryMapper.summaryWaybillFacts(q);
            Long factTotal = facts == null ? null : longValue(facts.get("total"));
            total = factTotal == null ? 0L : factTotal;
            amount = decimal(facts == null ? null : facts.get("amount"));
            Map<String, Object> items = summaryItems(tab, q);
            verified = decimal(items.get("verified"));
            pending = decimal(items.get("pending"));
            remaining = totalRemaining(amount, verified, pending);
        } else {
            total = countRows(tab, q);
            amount = summaryAmount(tab, q);
            Map<String, Object> items = summaryItems(tab, q);
            verified = decimal(items.get("verified"));
            pending = decimal(items.get("pending"));
            remaining = totalRemaining(amount, verified, pending);
        }

        VerificationPageVO vo = new VerificationPageVO();
        vo.setRecords(records);
        vo.setTotal(total);
        vo.setPage(pageNum);
        vo.setPageSize(pageSize);
        Map<String, BigDecimal> summary = new LinkedHashMap<>();
        summary.put("amount", amount);
        summary.put("verified", verified);
        summary.put("pending", pending);
        summary.put("remaining", remaining);
        vo.setSummary(summary);
        return vo;
    }

    /** 导出用：按批分页取数，避免一次性把全量行读入内存 */
    public List<VerificationRowVO> listAll(VerificationListQuery query) {
        VerifyTab tab = VerifyTab.of(query.getTab());
        VerificationSqlQuery q = buildSqlQuery(tab, query, 1, EXPORT_BATCH);
        q.setIds(null);
        q.setNeedItems(true);
        q.setNeedGroup(q.isFactAmount() || q.isNeedItems());
        List<VerificationRowVO> all = new ArrayList<>();
        int offset = 0;
        while (true) {
            q.setOffset(offset);
            q.setLimit(EXPORT_BATCH);
            List<Map<String, Object>> rows = selectRows(tab, q);
            for (Map<String, Object> row : rows) {
                all.add(toRow(row, tab));
            }
            if (rows.size() < EXPORT_BATCH) {
                break;
            }
            offset += EXPORT_BATCH;
        }
        return all;
    }

    private List<Long> selectPageIds(VerifyTab tab, VerificationSqlQuery q) {
        List<Map<String, Object>> rows = switch (tab.getEntity()) {
            case "trip" -> queryMapper.selectTripPageIds(q);
            case "dest" -> queryMapper.selectDestPageIds(q);
            default -> queryMapper.selectWaybillPageIds(q);
        };
        List<Long> ids = new ArrayList<>(rows.size());
        for (Map<String, Object> row : rows) {
            Long id = longValue(row.get("id"));
            if (id != null) {
                ids.add(id);
            }
        }
        return ids;
    }

    private List<VerificationRowVO> loadRowsByIds(VerifyTab tab, VerificationSqlQuery base, List<Long> ids) {
        VerificationSqlQuery q = copy(base);
        q.setIds(ids);
        q.setNumbersOnly(false);
        q.setNeedItems(true);
        q.setNeedGroup(true);
        q.setOffset(0);
        q.setLimit(0);
        Map<Long, VerificationRowVO> byId = new LinkedHashMap<>();
        for (Map<String, Object> row : selectRows(tab, q)) {
            VerificationRowVO vo = toRow(row, tab);
            if (vo.getId() != null) {
                byId.put(vo.getId(), vo);
            }
        }
        List<VerificationRowVO> rows = new ArrayList<>(ids.size());
        for (Long id : ids) {
            VerificationRowVO vo = byId.get(id);
            if (vo != null) {
                rows.add(vo);
            }
        }
        return rows;
    }

    private List<Map<String, Object>> selectRows(VerifyTab tab, VerificationSqlQuery q) {
        return switch (tab.getEntity()) {
            case "trip" -> queryMapper.selectTripRows(q);
            case "dest" -> queryMapper.selectDestRows(q);
            default -> queryMapper.selectWaybillRows(q);
        };
    }

    private long countRows(VerifyTab tab, VerificationSqlQuery q) {
        return switch (tab.getEntity()) {
            case "trip" -> queryMapper.countTrips(q);
            case "dest" -> queryMapper.countDests(q);
            default -> queryMapper.countWaybills(q);
        };
    }

    private BigDecimal summaryAmount(VerifyTab tab, VerificationSqlQuery q) {
        Map<String, Object> row = switch (tab.getEntity()) {
            case "trip" -> queryMapper.summaryTripAmount(q);
            case "dest" -> queryMapper.summaryDestAmount(q);
            default -> queryMapper.summaryWaybillAmount(q);
        };
        return decimal(row == null ? null : row.get("amount"));
    }

    /** 汇总可核余额：核销写入已保证逐行“已核+核销中 ≤ 应核”，总额差钳零与逐行钳零等价 */
    private BigDecimal totalRemaining(BigDecimal amount, BigDecimal verified, BigDecimal pending) {
        BigDecimal remaining = amount.subtract(verified).subtract(pending);
        return remaining.signum() < 0 ? BigDecimal.ZERO : remaining;
    }

    private Map<String, Object> summaryItems(VerifyTab tab, VerificationSqlQuery q) {
        Map<String, Object> row = switch (tab.getEntity()) {
            case "trip" -> queryMapper.summaryTripItems(q);
            case "dest" -> queryMapper.summaryDestItems(q);
            default -> queryMapper.summaryWaybillItems(q);
        };
        return row == null ? Map.of() : row;
    }

    private boolean needFallbackSummary(VerificationSqlQuery q) {
        boolean itemFilter = (q.getVerifyStatuses() != null && !q.getVerifyStatuses().isEmpty())
                || q.hasItemRange();
        // 金额/费用区间在分页 SQL 已下推；但汇总明细口径无法直接复用该条件，需走兜底汇总
        boolean valueFilter = q.hasAmountRange() || q.hasFeeRange();
        return itemFilter || valueFilter;
    }

    private String idColumn(VerifyTab tab) {
        return switch (tab.getEntity()) {
            case "trip" -> "t.id";
            case "dest" -> "d.id";
            default -> "w.id";
        };
    }

    private VerificationSqlQuery buildSqlQuery(VerifyTab tab, VerificationListQuery query, int pageNum, int pageSize) {
        VerificationSqlQuery q = new VerificationSqlQuery();
        q.setTab(tab.name());
        q.setEntity(tab.getEntity());
        q.setCodes(tab.getCodes());
        boolean factAmount = !"waybill".equals(tab.getEntity())
                || tab == VerifyTab.TRANSFER || tab == VerifyTab.DISPATCH;
        q.setFactAmount(factAmount);
        parseFilters(q, query.getFilters());

        boolean itemSort = isItemSort(query.getSortBy());
        boolean itemFilter = (q.getVerifyStatuses() != null && !q.getVerifyStatuses().isEmpty())
                || q.hasItemRange();
        q.setNeedItems(itemSort || itemFilter);
        q.setNeedGroup(factAmount || q.isNeedItems());
        q.setExistenceOnly(factAmount && "waybill".equals(tab.getEntity())
                && !q.isNeedItems() && !q.hasAmountRange() && !q.hasFeeRange()
                && !"amount".equals(query.getSortBy()) && !isFeeSort(query.getSortBy()));
        q.setOrderBy(buildOrderBy(tab, query.getSortBy(), query.getSortOrder()));
        q.setOffset((pageNum - 1) * pageSize);
        q.setLimit(pageSize);
        return q;
    }

    private boolean isItemSort(String sortBy) {
        return "verifyStatus".equals(sortBy) || "verified".equals(sortBy)
                || "pending".equals(sortBy) || "remaining".equals(sortBy);
    }

    private boolean isFeeSort(String sortBy) {
        return sortBy != null && sortBy.startsWith("fee_");
    }

    private String buildOrderBy(VerifyTab tab, String sortBy, String sortOrder) {
        boolean desc = "desc".equalsIgnoreCase(sortOrder);
        String dir = desc ? "DESC" : "ASC";
        String entity = tab.getEntity();
        String idCol = "trip".equals(entity) ? "t.id" : "dest".equals(entity) ? "d.id" : "w.id";
        String timeCol = "trip".equals(entity) ? "t.depart_time"
                : "dest".equals(entity) ? "d.arrive_time" : "w.create_time";
        if (!StringUtils.hasText(sortBy)) {
            return timeCol + " " + dir + ", " + idCol + " " + dir;
        }
        String column = switch (sortBy) {
            case "sourceNo" -> "trip".equals(entity) ? "t.trip_no"
                    : "dest".equals(entity) ? "d.sub_trip_no" : "w.waybill_no";
            case "sourceName" -> "trip".equals(entity) ? "t.trip_name"
                    : "dest".equals(entity) ? "d.dest_dept_name" : "w.customer_name";
            case "statusCode" -> "trip".equals(entity) ? "t.trip_status"
                    : "dest".equals(entity) ? "d.sub_status" : "w.status";
            case "deptName" -> "waybill".equals(entity) ? "w.dept_name" : "MAX(sd.dept_name)";
            case "createTime" -> timeCol;
            case "verifyStatus", "amount", "verified", "pending", "remaining" -> sortBy;
            default -> null;
        };
        if (column == null) {
            if (sortBy.startsWith("fee_")) {
                String code = sortBy.substring(4);
                int index = tab.getCodes().indexOf(code);
                if (index >= 0) {
                    column = "fee_" + index;
                }
            }
        }
        if (column == null) {
            return timeCol + " " + dir + ", " + idCol + " " + dir;
        }
        return column + " " + dir + ", " + idCol + " " + dir;
    }

    private void parseFilters(VerificationSqlQuery q, Map<String, String> filters) {
        if (filters == null || filters.isEmpty()) {
            return;
        }
        for (Map.Entry<String, String> entry : filters.entrySet()) {
            String key = entry.getKey();
            String value = entry.getValue();
            if (!StringUtils.hasText(value)) {
                continue;
            }
            switch (key) {
                case "sourceNo" -> q.setSourceNo(value.trim().toLowerCase(Locale.ROOT));
                case "sourceName" -> q.setSourceName(value.trim().toLowerCase(Locale.ROOT));
                case "statusCode" -> q.setStatusCodes(parseInts(value));
                case "deptName" -> q.setDeptNames(parseStrings(value));
                case "verifyStatus" -> q.setVerifyStatuses(parseInts(value));
                case "createTime" -> parseDates(q, value);
                case "amount" -> applyRange(value, q::setAmountMin, q::setAmountMax);
                case "verified" -> applyRange(value, q::setVerifiedMin, q::setVerifiedMax);
                case "pending" -> applyRange(value, q::setPendingMin, q::setPendingMax);
                case "remaining" -> applyRange(value, q::setRemainingMin, q::setRemainingMax);
                default -> {
                    if (key.startsWith("fee_") && key.length() > 4) {
                        String code = key.substring(4);
                        parseFeeRange(q, code, value);
                    }
                }
            }
        }
    }

    private void parseFeeRange(VerificationSqlQuery q, String code, String value) {
        BigDecimal[] holder = new BigDecimal[2];
        applyRange(value, min -> holder[0] = min, max -> holder[1] = max);
        if (holder[0] != null) {
            q.getFeeMin().put(code, holder[0]);
        }
        if (holder[1] != null) {
            q.getFeeMax().put(code, holder[1]);
        }
    }

    private void applyRange(String value, java.util.function.Consumer<BigDecimal> minSetter,
                            java.util.function.Consumer<BigDecimal> maxSetter) {
        String[] parts = value.split("~", -1);
        if (parts.length > 0 && StringUtils.hasText(parts[0])) {
            BigDecimal min = decimal(parts[0].trim());
            minSetter.accept(min);
        }
        if (parts.length > 1 && StringUtils.hasText(parts[1])) {
            BigDecimal max = decimal(parts[1].trim());
            maxSetter.accept(max);
        }
    }

    private void parseDates(VerificationSqlQuery q, String value) {
        String[] parts = value.split("~", -1);
        if (parts.length > 0 && StringUtils.hasText(parts[0])) {
            q.setCreateStart(parseDate(parts[0]));
        }
        if (parts.length > 1 && StringUtils.hasText(parts[1])) {
            q.setCreateEnd(parseDate(parts[1]));
        }
    }

    private List<Integer> parseInts(String value) {
        List<Integer> result = new ArrayList<>();
        for (String part : value.split("[,，]")) {
            if (!StringUtils.hasText(part)) {
                continue;
            }
            try {
                result.add(Integer.parseInt(part.trim()));
            } catch (NumberFormatException ignored) {
                // 非数字忽略
            }
        }
        return result;
    }

    private List<String> parseStrings(String value) {
        List<String> result = new ArrayList<>();
        for (String part : value.split("[,，]")) {
            if (StringUtils.hasText(part)) {
                result.add(part.trim());
            }
        }
        return result;
    }

    private VerificationSqlQuery copy(VerificationSqlQuery source) {
        VerificationSqlQuery q = new VerificationSqlQuery();
        q.setTab(source.getTab());
        q.setEntity(source.getEntity());
        q.setCodes(source.getCodes());
        q.setFactAmount(source.isFactAmount());
        q.setSourceNo(source.getSourceNo());
        q.setSourceName(source.getSourceName());
        q.setStatusCodes(new ArrayList<>(source.getStatusCodes()));
        q.setDeptNames(new ArrayList<>(source.getDeptNames()));
        q.setVerifyStatuses(new ArrayList<>(source.getVerifyStatuses()));
        q.setCreateStart(source.getCreateStart());
        q.setCreateEnd(source.getCreateEnd());
        q.setAmountMin(source.getAmountMin());
        q.setAmountMax(source.getAmountMax());
        q.setVerifiedMin(source.getVerifiedMin());
        q.setVerifiedMax(source.getVerifiedMax());
        q.setPendingMin(source.getPendingMin());
        q.setPendingMax(source.getPendingMax());
        q.setRemainingMin(source.getRemainingMin());
        q.setRemainingMax(source.getRemainingMax());
        q.setFeeMin(new LinkedHashMap<>(source.getFeeMin()));
        q.setFeeMax(new LinkedHashMap<>(source.getFeeMax()));
        q.setIds(source.getIds() == null ? null : new ArrayList<>(source.getIds()));
        q.setNeedItems(source.isNeedItems());
        q.setNeedGroup(source.isNeedGroup());
        q.setExistenceOnly(source.isExistenceOnly());
        q.setNumbersOnly(source.isNumbersOnly());
        q.setOrderBy(source.getOrderBy());
        q.setOffset(source.getOffset());
        q.setLimit(source.getLimit());
        return q;
    }

    private VerificationRowVO toRow(Map<String, Object> row, VerifyTab tab) {
        VerificationRowVO vo = new VerificationRowVO();
        vo.setId(longValue(row.get("id")));
        vo.setSourceType("waybill".equals(tab.getEntity()) ? 1 : "trip".equals(tab.getEntity()) ? 2 : 3);
        vo.setSourceNo(str(row.get("source_no")));
        vo.setRelatedNo(str(row.get("related_no")));
        vo.setSourceName(str(row.get("source_name")));
        vo.setStatusCode(intValue(row.get("status_code")));
        vo.setDeptName(str(row.get("dept_name")));
        vo.setCreateTime(dateTime(row.get("create_time")));

        List<VerificationRowVO.FeeAmountVO> fees = new ArrayList<>();
        List<String> codes = tab.getCodes();
        for (int i = 0; i < codes.size(); i++) {
            String code = codes.get(i);
            fees.add(new VerificationRowVO.FeeAmountVO(code, FinanceEnums.feeName(code), decimal(row.get("fee_" + i))));
        }
        vo.setFees(fees);
        vo.setAmount(decimal(row.get("amount")));
        vo.setVerified(decimal(row.get("verified")));
        vo.setPending(decimal(row.get("pending")));
        vo.setRawAmount(decimal(row.get("raw_amount")));

        BigDecimal remaining = row.get("remaining") == null
                ? vo.getAmount().subtract(vo.getVerified()).subtract(vo.getPending())
                : decimal(row.get("remaining"));
        if (remaining.signum() < 0) {
            remaining = BigDecimal.ZERO;
        }
        vo.setRemaining(remaining);
        Integer status = intValue(row.get("verify_status"));
        vo.setVerifyStatus(status == null
                ? verifyStatus(vo.getRawAmount(), decimal(row.get("verified_raw")), decimal(row.get("pending_raw")))
                : status);
        vo.setSelectable(remaining.signum() > 0 && vo.getRawAmount().signum() > 0);
        return vo;
    }

    private int verifyStatus(BigDecimal rawAmount, BigDecimal rawVerified, BigDecimal rawPending) {
        if (rawAmount.signum() == 0) {
            return FinanceEnums.VERIFY_NONE;
        }
        if (rawPending.signum() > 0) {
            return FinanceEnums.VERIFY_PENDING;
        }
        if (rawVerified.signum() > 0 && rawVerified.compareTo(rawAmount) >= 0) {
            return FinanceEnums.VERIFY_DONE;
        }
        if (rawVerified.signum() > 0) {
            return FinanceEnums.VERIFY_PARTIAL;
        }
        return FinanceEnums.VERIFY_UNVERIFIED;
    }

    /* ------------------------- 运单详情 · 核销信息 ------------------------- */

    public WaybillVerifyInfoVO waybillInfo(Long waybillId, VerificationListQuery query) {
        Map<String, Object> base = requireWaybillBase(waybillId);
        List<WaybillVerifyRowVO> all = loadWaybillRows(waybillId, base);
        List<WaybillVerifyRowVO> records = filterAndSortWaybill(all, query);

        WaybillVerifyInfoVO vo = new WaybillVerifyInfoVO();
        vo.setWaybillId(longValue(base.get("waybill_id")));
        vo.setWaybillNo(str(base.get("waybill_no")));
        vo.setCustomerName(str(base.get("customer_name")));
        vo.setStatus(intValue(base.get("status")));
        vo.setRecords(records);
        vo.setTotal(records.size());
        vo.setAllTotal(all.size());

        int rejected = 0;
        int unstarted = 0;
        for (WaybillVerifyRowVO row : all) {
            if (row.getAuditStatus() != null && row.getAuditStatus() == FinanceEnums.AUDIT_REJECTED) {
                rejected++;
            }
            if (row.getBillNos() == null || row.getBillNos().isEmpty()) {
                unstarted++;
            }
        }
        vo.setRejectedCount(rejected);
        vo.setUnstartedCount(unstarted);

        Map<String, BigDecimal> summary = new LinkedHashMap<>();
        summary.put("amount", BigDecimal.ZERO);
        summary.put("settledAmount", BigDecimal.ZERO);
        summary.put("unsettledAmount", BigDecimal.ZERO);
        for (WaybillVerifyRowVO row : records) {
            summary.merge("amount", row.getAmount(), BigDecimal::add);
            summary.merge("settledAmount", row.getSettledAmount(), BigDecimal::add);
            summary.merge("unsettledAmount", row.getUnsettledAmount(), BigDecimal::add);
        }
        vo.setSummary(summary);
        return vo;
    }

    /** 导出用：返回当前筛选与排序下的全量费用行 */
    public List<WaybillVerifyRowVO> waybillRows(Long waybillId, VerificationListQuery query) {
        return filterAndSortWaybill(loadWaybillRows(waybillId, requireWaybillBase(waybillId)), query);
    }

    private Map<String, Object> requireWaybillBase(Long waybillId) {
        Map<String, Object> base = queryMapper.selectWaybillFeeBase(waybillId);
        if (base == null) {
            throw new BizException(403, "运单不存在或无权访问");
        }
        return base;
    }

    private List<WaybillVerifyRowVO> loadWaybillRows(Long waybillId, Map<String, Object> base) {
        Map<String, BigDecimal> baseFees = new LinkedHashMap<>();
        baseFees.put("INC01", decimal(base.get("prepaid_fee")));
        baseFees.put("INC02", decimal(base.get("collect_fee")));
        baseFees.put("INC03", decimal(base.get("return_fee")));
        baseFees.put("INC04", decimal(base.get("monthly_fee")));

        Map<String, BigDecimal> factFees = new LinkedHashMap<>();
        for (Map<String, Object> fact : queryMapper.selectWaybillFeeFacts(waybillId, WAYBILL_FACT_CODES)) {
            factFees.put(str(fact.get("fee_code")), decimal(fact.get("amount")));
        }

        Map<String, List<Map<String, Object>>> billMap = new LinkedHashMap<>();
        for (Map<String, Object> bill : queryMapper.selectWaybillVerifyBills(waybillId)) {
            billMap.computeIfAbsent(str(bill.get("fee_code")), key -> new ArrayList<>()).add(bill);
        }

        List<WaybillVerifyRowVO> rows = new ArrayList<>();
        for (String code : WAYBILL_FEE_CODES) {
            BigDecimal amount = baseFees.containsKey(code)
                    ? baseFees.get(code)
                    : factFees.getOrDefault(code, BigDecimal.ZERO);
            List<Map<String, Object>> bills = billMap.getOrDefault(code, List.of());

            BigDecimal settled = BigDecimal.ZERO;
            BigDecimal pending = BigDecimal.ZERO;
            BigDecimal actualTotal = BigDecimal.ZERO;
            for (Map<String, Object> bill : bills) {
                BigDecimal actual = decimal(bill.get("actual_amount"));
                actualTotal = actualTotal.add(actual);
                Integer audit = intValue(bill.get("audit_status"));
                Integer settle = intValue(bill.get("settle_status"));
                int auditCode = audit == null ? -1 : audit;
                int settleCode = settle == null ? -1 : settle;
                if (auditCode == FinanceEnums.AUDIT_PASSED && settleCode == FinanceEnums.SETTLE_DONE) {
                    settled = settled.add(actual);
                } else if ((auditCode == FinanceEnums.AUDIT_PENDING || auditCode == FinanceEnums.AUDIT_PASSED)
                        && settleCode == FinanceEnums.SETTLE_NONE) {
                    pending = pending.add(actual);
                }
            }
            // 费用基数为 0 但已有明细时，按明细实核合计兜底
            if (amount.signum() <= 0 && !bills.isEmpty()) {
                amount = actualTotal;
            }
            if (amount.signum() <= 0 && bills.isEmpty()) {
                continue;
            }

            WaybillVerifyRowVO row = new WaybillVerifyRowVO();
            row.setFeeCode(code);
            row.setFeeName(FinanceEnums.feeName(code));
            row.setAmount(amount);
            row.setSettledAmount(settled);
            BigDecimal unsettled = amount.subtract(settled);
            row.setUnsettledAmount(unsettled.signum() < 0 ? BigDecimal.ZERO : unsettled);
            row.setVerifyStatus(waybillVerifyStatus(amount, settled, pending));

            List<String> billNos = new ArrayList<>();
            Map<String, Object> recent = null;
            for (Map<String, Object> bill : bills) {
                String billNo = str(bill.get("bill_no"));
                if (billNo != null && !billNos.contains(billNo)) {
                    billNos.add(billNo);
                }
                Integer audit = intValue(bill.get("audit_status"));
                if (recent == null && (audit == null || audit != FinanceEnums.AUDIT_REJECTED)) {
                    recent = bill;
                }
            }
            // 全部驳回时取第一条，保证审核状态能显示“已驳回”
            if (recent == null && !bills.isEmpty()) {
                recent = bills.get(0);
            }
            row.setBillNos(billNos);
            if (recent != null) {
                row.setAuditStatus(intValue(recent.get("audit_status")));
                row.setSettleStatus(intValue(recent.get("settle_status")));
                row.setVerifyMode(intValue(recent.get("verify_mode")));
                row.setVerifyTime(dateTime(recent.get("verify_time")));
                row.setVerifyByName(str(recent.get("verify_by_name")));
                row.setAuditTime(dateTime(recent.get("audit_time")));
                row.setAuditByName(str(recent.get("audit_by_name")));
                row.setSettleTime(dateTime(recent.get("settle_time")));
                row.setSettleByName(str(recent.get("settle_by_name")));
                row.setSummary(str(recent.get("summary")));
            }
            rows.add(row);
        }
        return rows;
    }

    private int waybillVerifyStatus(BigDecimal amount, BigDecimal settled, BigDecimal pending) {
        if (pending.signum() > 0) {
            return FinanceEnums.VERIFY_PENDING;
        }
        if (settled.signum() > 0 && settled.compareTo(amount) >= 0) {
            return FinanceEnums.VERIFY_DONE;
        }
        if (settled.signum() > 0) {
            return FinanceEnums.VERIFY_PARTIAL;
        }
        return FinanceEnums.VERIFY_UNVERIFIED;
    }

    private List<WaybillVerifyRowVO> filterAndSortWaybill(List<WaybillVerifyRowVO> rows, VerificationListQuery query) {
        List<WaybillVerifyRowVO> filtered = rows.stream()
                .filter(row -> matchWaybill(row, query.getFilters()))
                .collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        if (StringUtils.hasText(query.getSortBy())) {
            filtered.sort(waybillComparator(query.getSortBy(), query.getSortOrder()));
        }
        return filtered;
    }

    private boolean matchWaybill(WaybillVerifyRowVO row, Map<String, String> filters) {
        if (filters == null || filters.isEmpty()) {
            return true;
        }
        for (Map.Entry<String, String> entry : filters.entrySet()) {
            String key = entry.getKey();
            String value = entry.getValue();
            if (!StringUtils.hasText(value)) {
                continue;
            }
            switch (key) {
                case "feeCode" -> {
                    if (!multiMatch(value, row.getFeeCode())) {
                        return false;
                    }
                }
                case "billNo" -> {
                    String text = value.trim().toLowerCase(Locale.ROOT);
                    boolean hit = false;
                    for (String billNo : row.getBillNos()) {
                        if (contains(billNo, text)) {
                            hit = true;
                            break;
                        }
                    }
                    if (!hit) {
                        return false;
                    }
                }
                case "amount" -> {
                    if (!rangeMatch(value, row.getAmount())) {
                        return false;
                    }
                }
                case "settledAmount" -> {
                    if (!rangeMatch(value, row.getSettledAmount())) {
                        return false;
                    }
                }
                case "unsettledAmount" -> {
                    if (!rangeMatch(value, row.getUnsettledAmount())) {
                        return false;
                    }
                }
                case "verifyStatus" -> {
                    if (!multiMatch(value, String.valueOf(row.getVerifyStatus()))) {
                        return false;
                    }
                }
                case "auditStatus" -> {
                    if (!multiMatch(value, row.getAuditStatus() == null ? "" : String.valueOf(row.getAuditStatus()))) {
                        return false;
                    }
                }
                case "settleStatus" -> {
                    if (!multiMatch(value, row.getSettleStatus() == null ? "" : String.valueOf(row.getSettleStatus()))) {
                        return false;
                    }
                }
                case "verifyMode" -> {
                    if (!multiMatch(value, row.getVerifyMode() == null ? "" : String.valueOf(row.getVerifyMode()))) {
                        return false;
                    }
                }
                case "verifyTime" -> {
                    if (!dateMatch(value, row.getVerifyTime())) {
                        return false;
                    }
                }
                case "auditTime" -> {
                    if (!dateMatch(value, row.getAuditTime())) {
                        return false;
                    }
                }
                case "settleTime" -> {
                    if (!dateMatch(value, row.getSettleTime())) {
                        return false;
                    }
                }
                case "verifyByName" -> {
                    if (!contains(row.getVerifyByName(), value.trim().toLowerCase(Locale.ROOT))) {
                        return false;
                    }
                }
                case "auditByName" -> {
                    if (!contains(row.getAuditByName(), value.trim().toLowerCase(Locale.ROOT))) {
                        return false;
                    }
                }
                case "settleByName" -> {
                    if (!contains(row.getSettleByName(), value.trim().toLowerCase(Locale.ROOT))) {
                        return false;
                    }
                }
                case "summary" -> {
                    if (!contains(row.getSummary(), value.trim().toLowerCase(Locale.ROOT))) {
                        return false;
                    }
                }
                default -> {
                }
            }
        }
        return true;
    }

    private java.util.Comparator<WaybillVerifyRowVO> waybillComparator(String sortBy, String sortOrder) {
        boolean desc = "desc".equalsIgnoreCase(sortOrder);
        Collator collator = Collator.getInstance(Locale.CHINA);
        java.util.Comparator<WaybillVerifyRowVO> comparator = switch (sortBy == null ? "" : sortBy) {
            case "feeCode", "feeName" -> java.util.Comparator.comparing(row -> WAYBILL_FEE_CODES.indexOf(row.getFeeCode()));
            case "billNo" -> java.util.Comparator.comparing(
                    row -> row.getBillNos().isEmpty() ? "" : row.getBillNos().get(0), collator);
            case "amount" -> java.util.Comparator.comparing(WaybillVerifyRowVO::getAmount);
            case "settledAmount" -> java.util.Comparator.comparing(WaybillVerifyRowVO::getSettledAmount);
            case "unsettledAmount" -> java.util.Comparator.comparing(WaybillVerifyRowVO::getUnsettledAmount);
            case "verifyStatus" -> java.util.Comparator.comparing(WaybillVerifyRowVO::getVerifyStatus);
            case "auditStatus" -> java.util.Comparator.comparing(
                    row -> row.getAuditStatus() == null ? -1 : row.getAuditStatus());
            case "settleStatus" -> java.util.Comparator.comparing(
                    row -> row.getSettleStatus() == null ? -1 : row.getSettleStatus());
            case "verifyMode" -> java.util.Comparator.comparing(
                    row -> row.getVerifyMode() == null ? -1 : row.getVerifyMode());
            case "verifyTime" -> java.util.Comparator.comparing(
                    row -> row.getVerifyTime() == null ? LocalDateTime.MIN : row.getVerifyTime());
            case "auditTime" -> java.util.Comparator.comparing(
                    row -> row.getAuditTime() == null ? LocalDateTime.MIN : row.getAuditTime());
            case "settleTime" -> java.util.Comparator.comparing(
                    row -> row.getSettleTime() == null ? LocalDateTime.MIN : row.getSettleTime());
            case "verifyByName" -> java.util.Comparator.comparing(row -> nullSafe(row.getVerifyByName()), collator);
            case "auditByName" -> java.util.Comparator.comparing(row -> nullSafe(row.getAuditByName()), collator);
            case "settleByName" -> java.util.Comparator.comparing(row -> nullSafe(row.getSettleByName()), collator);
            case "summary" -> java.util.Comparator.comparing(row -> nullSafe(row.getSummary()), collator);
            default -> java.util.Comparator.comparing(row -> WAYBILL_FEE_CODES.indexOf(row.getFeeCode()));
        };
        return desc ? comparator.reversed() : comparator;
    }

    private boolean contains(String source, String text) {
        return source != null && source.toLowerCase(Locale.ROOT).contains(text);
    }

    private boolean multiMatch(String filter, String value) {
        for (String part : filter.split("[,，]")) {
            if (part.trim().equals(value)) {
                return true;
            }
        }
        return false;
    }

    private boolean dateMatch(String value, LocalDateTime time) {
        if (time == null) {
            return false;
        }
        String[] parts = value.split("~", -1);
        LocalDate day = time.toLocalDate();
        if (parts.length > 0 && StringUtils.hasText(parts[0])) {
            LocalDate start = parseDate(parts[0]);
            if (start != null && day.isBefore(start)) {
                return false;
            }
        }
        if (parts.length > 1 && StringUtils.hasText(parts[1])) {
            LocalDate end = parseDate(parts[1]);
            if (end != null && day.isAfter(end)) {
                return false;
            }
        }
        return true;
    }

    private LocalDate parseDate(String text) {
        try {
            return LocalDate.parse(text.trim().substring(0, 10));
        } catch (Exception ex) {
            return null;
        }
    }

    private boolean rangeMatch(String value, BigDecimal actual) {
        String[] parts = value.split("~", -1);
        BigDecimal target = actual == null ? BigDecimal.ZERO : actual;
        if (parts.length > 0 && StringUtils.hasText(parts[0])) {
            BigDecimal min = decimal(parts[0].trim());
            if (target.compareTo(min) < 0) {
                return false;
            }
        }
        if (parts.length > 1 && StringUtils.hasText(parts[1])) {
            BigDecimal max = decimal(parts[1].trim());
            if (target.compareTo(max) > 0) {
                return false;
            }
        }
        return true;
    }

    private String nullSafe(String value) {
        return value == null ? "" : value;
    }

    private BigDecimal decimal(Object value) {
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
        } catch (Exception ex) {
            return BigDecimal.ZERO;
        }
    }

    private Long longValue(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        try {
            return value == null ? null : Long.parseLong(value.toString());
        } catch (Exception ex) {
            return null;
        }
    }

    private Integer intValue(Object value) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        try {
            return value == null ? null : Integer.parseInt(value.toString());
        } catch (Exception ex) {
            return null;
        }
    }

    private String str(Object value) {
        return value == null ? null : value.toString();
    }

    private LocalDateTime dateTime(Object value) {
        if (value instanceof LocalDateTime time) {
            return time;
        }
        if (value instanceof Timestamp timestamp) {
            return timestamp.toLocalDateTime();
        }
        if (value instanceof java.util.Date date) {
            return new Timestamp(date.getTime()).toLocalDateTime();
        }
        if (value instanceof String text && text.length() >= 19) {
            try {
                return LocalDateTime.parse(text.substring(0, 19).replace(' ', 'T'));
            } catch (Exception ex) {
                return null;
            }
        }
        return null;
    }
}
