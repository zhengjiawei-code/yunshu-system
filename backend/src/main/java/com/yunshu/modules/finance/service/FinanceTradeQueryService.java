package com.yunshu.modules.finance.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yunshu.common.exception.BizException;
import com.yunshu.modules.finance.dto.FinanceTradeQuery;
import com.yunshu.modules.finance.entity.BizFinanceTrade;
import com.yunshu.modules.finance.entity.BizVerificationBill;
import com.yunshu.modules.finance.entity.BizVerificationItem;
import com.yunshu.modules.finance.entity.BizVerificationOplog;
import com.yunshu.modules.finance.mapper.BizFinanceTradeMapper;
import com.yunshu.modules.finance.mapper.BizVerificationBillMapper;
import com.yunshu.modules.finance.mapper.BizVerificationItemMapper;
import com.yunshu.modules.finance.mapper.BizVerificationOplogMapper;
import com.yunshu.modules.finance.mapper.BizVerificationSettleMapper;
import com.yunshu.modules.finance.mapper.VerificationSourceMapper;
import com.yunshu.modules.finance.vo.FinanceTradeDetailVO;
import com.yunshu.modules.finance.vo.FinanceTradePageVO;
import com.yunshu.modules.system.dept.entity.SysDept;
import com.yunshu.modules.system.dept.mapper.SysDeptMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** 收支交易明细：只读查询、统计、详情（数据权限由 dept_id 自动过滤） */
@Service
@RequiredArgsConstructor
public class FinanceTradeQueryService {

    private static final int MAX_PAGE_SIZE = 100;

    /** 各来源类型可核销的费用编码白名单：决定三态冗余列名，禁止外部拼接 */
    private static final Set<String> WAYBILL_FEE_CODES = Set.of(
            "INC01", "INC02", "INC03", "INC04",
            "FEE0022", "FEE0023", "FEE0024", "FEE0025", "FEE0026", "FEE0027", "FEE0029");
    private static final Set<String> TRIP_FEE_CODES = Set.of("FEE0010", "FEE0011", "FEE0013");
    private static final Set<String> DEST_FEE_CODES = Set.of("FEE0012", "FEE0019", "FEE0020");

    private final BizFinanceTradeMapper tradeMapper;
    private final BizVerificationBillMapper billMapper;
    private final BizVerificationItemMapper itemMapper;
    private final BizVerificationSettleMapper settleMapper;
    private final BizVerificationOplogMapper oplogMapper;
    private final SysDeptMapper deptMapper;
    private final FinanceAccountService accountService;
    private final VerificationSourceMapper sourceMapper;

    public FinanceTradePageVO page(FinanceTradeQuery query) {
        QueryWrapper<BizFinanceTrade> wrapper = buildWrapper(query);
        applySort(wrapper, query.getSortBy(), query.getSortOrder());
        int pageNum = Math.max(query.getPage(), 1);
        int pageSize = query.getPageSize() < 1 ? 20 : Math.min(query.getPageSize(), MAX_PAGE_SIZE);
        Page<BizFinanceTrade> page = tradeMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
        fillDeptNames(page.getRecords());

        FinanceTradePageVO vo = new FinanceTradePageVO();
        vo.setRecords(page.getRecords());
        vo.setTotal(page.getTotal());
        vo.setPage(pageNum);
        vo.setPageSize(pageSize);
        vo.setSummary(summary(query));
        return vo;
    }

    public List<BizFinanceTrade> listAll(FinanceTradeQuery query) {
        QueryWrapper<BizFinanceTrade> wrapper = buildWrapper(query);
        applySort(wrapper, query.getSortBy(), query.getSortOrder());
        List<BizFinanceTrade> records = tradeMapper.selectList(wrapper);
        fillDeptNames(records);
        return records;
    }

    public FinanceTradeDetailVO detail(Long id) {
        BizFinanceTrade trade = tradeMapper.selectById(id);
        if (trade == null) {
            throw new BizException(403, "交易流水不存在或无权访问");
        }
        FinanceTradeDetailVO vo = new FinanceTradeDetailVO();
        vo.setTrade(trade);
        BizVerificationBill bill = billMapper.selectById(trade.getBillId());
        vo.setBill(bill);
        vo.setSettle(settleMapper.selectById(trade.getSettleId()));
        if (trade.getBillItemId() != null && trade.getBillItemId() > 0) {
            BizVerificationItem item = itemMapper.selectById(trade.getBillItemId());
            vo.setItem(item);
            vo.setItemRemaining(resolveItemRemaining(item));
        }
        if (trade.getReverseOfId() != null) {
            vo.setOriginalTrade(tradeMapper.selectById(trade.getReverseOfId()));
        }
        if (trade.getReversedById() != null) {
            vo.setRefundTrade(tradeMapper.selectById(trade.getReversedById()));
        }
        if (bill != null) {
            List<BizVerificationOplog> logs = oplogMapper.selectList(new QueryWrapper<BizVerificationOplog>()
                    .eq("bill_id", bill.getId()).orderByDesc("id"));
            vo.setOplogs(logs);
        } else {
            vo.setOplogs(new ArrayList<>());
        }
        List<BizFinanceTrade> trades = new ArrayList<>();
        trades.add(trade);
        if (vo.getOriginalTrade() != null) {
            trades.add(vo.getOriginalTrade());
        }
        if (vo.getRefundTrade() != null) {
            trades.add(vo.getRefundTrade());
        }
        fillDeptNames(trades);
        return vo;
    }

    /**
     * 费用行未核金额：取来源单据的已核 / 核销中三态冗余列，用当前费用金额在后端一次算清。
     * 前端不再用「费用金额 - 已核 - 核销中」自行相减，避免口径分叉。
     */
    private BigDecimal resolveItemRemaining(BizVerificationItem item) {
        if (item == null || item.getSourceType() == null || item.getSourceId() == null
                || !StringUtils.hasText(item.getFeeCode())) {
            return null;
        }
        String code = item.getFeeCode().toUpperCase(Locale.ROOT);
        String suffix = code.toLowerCase(Locale.ROOT);
        BigDecimal amount;
        Map<String, Object> totals;
        switch (item.getSourceType()) {
            case 1 -> {
                if (!WAYBILL_FEE_CODES.contains(code)) {
                    return null;
                }
                totals = sourceMapper.waybillTripleTotals(item.getSourceId(),
                        "verified_" + suffix, "pending_" + suffix);
                amount = resolveWaybillAmount(item.getSourceId(), code);
            }
            case 2 -> {
                if (!TRIP_FEE_CODES.contains(code)) {
                    return null;
                }
                totals = sourceMapper.tripTripleTotals(item.getSourceId(),
                        "verified_" + suffix, "pending_" + suffix);
                BigDecimal fee = sourceMapper.tripFeeAmount(item.getSourceId(), code);
                amount = fee == null ? BigDecimal.ZERO : fee;
            }
            case 3 -> {
                if (!DEST_FEE_CODES.contains(code)) {
                    return null;
                }
                totals = sourceMapper.destTripleTotals(item.getSourceId(),
                        "verified_" + suffix, "pending_" + suffix);
                BigDecimal fee = sourceMapper.destFeeAmount(item.getSourceId(), code);
                amount = fee == null ? BigDecimal.ZERO : fee;
            }
            default -> {
                return null;
            }
        }
        BigDecimal verified = decimal(totals == null ? null : totals.get("verified"));
        BigDecimal pending = decimal(totals == null ? null : totals.get("pending"));
        BigDecimal remaining = amount.subtract(verified).subtract(pending);
        return remaining.signum() < 0 ? BigDecimal.ZERO : remaining;
    }

    /** 运单费用金额：INC01–INC04 取运单自带列，其余取费用事实行 */
    private BigDecimal resolveWaybillAmount(Long waybillId, String code) {
        if ("INC01".equals(code) || "INC02".equals(code)
                || "INC03".equals(code) || "INC04".equals(code)) {
            Map<String, Object> columns = sourceMapper.waybillFeeColumns(waybillId);
            String key = switch (code) {
                case "INC01" -> "prepaid_fee";
                case "INC02" -> "collect_fee";
                case "INC03" -> "return_fee";
                default -> "monthly_fee";
            };
            return decimal(columns == null ? null : columns.get(key));
        }
        BigDecimal fee = sourceMapper.waybillFeeAmount(waybillId, code);
        return fee == null ? BigDecimal.ZERO : fee;
    }

    /** 统计口径：当前筛选命中集合（不受分页影响）；已冲销原交易与退款均计入发生额 */    private Map<String, Object> summary(FinanceTradeQuery query) {
        QueryWrapper<BizFinanceTrade> wrapper = buildWrapper(query);
        wrapper.select("COUNT(*) AS total_count",
                "IFNULL(SUM(CASE WHEN amount > 0 THEN amount ELSE 0 END),0) AS income_amount",
                "IFNULL(SUM(CASE WHEN amount < 0 THEN -amount ELSE 0 END),0) AS expense_amount",
                "IFNULL(SUM(CASE WHEN trade_mode = 2 THEN ABS(amount) ELSE 0 END),0) AS refund_amount",
                "IFNULL(SUM(CASE WHEN trade_mode = 2 THEN 1 ELSE 0 END),0) AS refund_count");
        List<Map<String, Object>> maps = tradeMapper.selectMaps(wrapper);
        Map<String, Object> row = maps.isEmpty() ? Map.of() : maps.get(0);
        BigDecimal income = decimal(row.get("income_amount"));
        BigDecimal expense = decimal(row.get("expense_amount"));
        BigDecimal refund = decimal(row.get("refund_amount"));
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("totalCount", number(row.get("total_count")));
        summary.put("incomeAmount", income);
        summary.put("expenseAmount", expense);
        summary.put("netAmount", income.subtract(expense));
        summary.put("refundAmount", refund);
        summary.put("refundCount", number(row.get("refund_count")));
        summary.put("accountBalance", accountService.currentBalance());
        return summary;
    }

    private QueryWrapper<BizFinanceTrade> buildWrapper(FinanceTradeQuery query) {
        QueryWrapper<BizFinanceTrade> wrapper = new QueryWrapper<>();
        if (query.getIds() != null && !query.getIds().isEmpty()) {
            wrapper.in("id", query.getIds());
        }
        String keyword = query.getKeyword();
        if (StringUtils.hasText(keyword)) {
            String text = keyword.trim();
            wrapper.and(w -> w.like("trade_no", text)
                    .or().like("source_no", text)
                    .or().like("settle_no", text)
                    .or().like("bill_no", text));
        }
        Map<String, String> filters = query.getFilters();
        if (filters != null) {
            filters.forEach((key, value) -> {
                if (!StringUtils.hasText(value)) {
                    return;
                }
                String text = value.trim();
                switch (key) {
                    case "tradeNo" -> wrapper.like("trade_no", text);
                    case "tradeTime" -> applyDateTimeRange(wrapper, "trade_time", text);
                    case "tradeType" -> applyIn(wrapper, "trade_type", text);
                    case "tradeMode" -> applyIn(wrapper, "trade_mode", text);
                    case "tradeStatus" -> applyIn(wrapper, "trade_status", text);
                    case "amount" -> applyRange(wrapper, "amount", text);
                    case "feeName" -> wrapper.like("fee_name", text);
                    case "sourceNo" -> wrapper.like("source_no", text);
                    case "settleNo" -> wrapper.like("settle_no", text);
                    case "billType" -> applyIn(wrapper, "bill_type", text);
                    case "businessType" -> applyIn(wrapper, "business_type", text);
                    case "channelScene" -> applyIn(wrapper, "channel_scene", text);
                    case "payChannelName" -> wrapper.like("pay_channel_name", text);
                    case "counterpartyName" -> wrapper.like("counterparty_name", text);
                    case "accountingDate" -> applyDateRange(wrapper, "accounting_date", text);
                    case "balanceAfter" -> applyRange(wrapper, "balance_after", text);
                    case "thirdTradeNo" -> wrapper.like("third_trade_no", text);
                    case "remark" -> wrapper.like("remark", text);
                    case "bizDeptId" -> applyDeptName(wrapper, text);
                    default -> {
                    }
                }
            });
        }
        return wrapper;
    }

    /** 归属机构按机构名称模糊匹配后转 ID 过滤（禁止子查询，避免触发数据权限形态校验） */
    private void applyDeptName(QueryWrapper<BizFinanceTrade> wrapper, String name) {
        List<SysDept> depts = deptMapper.selectList(new QueryWrapper<SysDept>().like("dept_name", name));
        List<Long> ids = depts.stream().map(SysDept::getId).toList();
        if (ids.isEmpty()) {
            wrapper.eq("biz_dept_id", -1L);
            return;
        }
        wrapper.in("biz_dept_id", ids);
    }

    private void applyRange(QueryWrapper<BizFinanceTrade> wrapper, String column, String value) {
        String[] parts = value.split("~", -1);
        if (parts.length > 0 && StringUtils.hasText(parts[0])) {
            BigDecimal min = decimalOrNull(parts[0].trim());
            if (min != null) {
                wrapper.ge(column, min);
            }
        }
        if (parts.length > 1 && StringUtils.hasText(parts[1])) {
            BigDecimal max = decimalOrNull(parts[1].trim());
            if (max != null) {
                wrapper.le(column, max);
            }
        }
    }

    private void applyIn(QueryWrapper<BizFinanceTrade> wrapper, String column, String value) {
        List<Long> values = numbers(value);
        if (!values.isEmpty()) {
            wrapper.in(column, values);
        }
    }

    private void applyDateTimeRange(QueryWrapper<BizFinanceTrade> wrapper, String column, String value) {
        String[] parts = value.split("~", -1);
        if (parts.length > 0 && StringUtils.hasText(parts[0])) {
            wrapper.ge(column, parts[0].trim() + " 00:00:00");
        }
        if (parts.length > 1 && StringUtils.hasText(parts[1])) {
            wrapper.le(column, parts[1].trim() + " 23:59:59");
        }
    }

    private void applyDateRange(QueryWrapper<BizFinanceTrade> wrapper, String column, String value) {
        String[] parts = value.split("~", -1);
        if (parts.length > 0 && StringUtils.hasText(parts[0])) {
            wrapper.ge(column, parts[0].trim());
        }
        if (parts.length > 1 && StringUtils.hasText(parts[1])) {
            wrapper.le(column, parts[1].trim());
        }
    }

    private void applySort(QueryWrapper<BizFinanceTrade> wrapper, String sortBy, String sortOrder) {
        String column = switch (sortBy == null ? "" : sortBy) {
            case "tradeNo" -> "trade_no";
            case "tradeTime" -> "trade_time";
            case "tradeType" -> "trade_type";
            case "tradeMode" -> "trade_mode";
            case "amount" -> "amount";
            case "feeName" -> "fee_name";
            case "sourceNo" -> "source_no";
            case "settleNo" -> "settle_no";
            case "billType" -> "bill_type";
            case "channelScene" -> "channel_scene";
            case "payChannelName" -> "pay_channel_name";
            case "counterpartyName" -> "counterparty_name";
            case "tradeStatus" -> "trade_status";
            case "businessType" -> "business_type";
            case "bizDeptId" -> "biz_dept_id";
            case "accountingDate" -> "accounting_date";
            case "balanceAfter" -> "balance_after";
            case "thirdTradeNo" -> "third_trade_no";
            case "remark" -> "remark";
            default -> "trade_time";
        };
        boolean asc = "asc".equalsIgnoreCase(sortOrder);
        wrapper.orderBy(true, asc, column).orderByDesc("id");
    }

    private void fillDeptNames(List<BizFinanceTrade> records) {
        Set<Long> ids = records.stream()
                .map(BizFinanceTrade::getBizDeptId)
                .filter(java.util.Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (ids.isEmpty()) {
            return;
        }
        Map<Long, String> names = deptMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(SysDept::getId, SysDept::getDeptName, (a, b) -> a));
        records.forEach(item -> item.setBizDeptName(names.get(item.getBizDeptId())));
    }

    private List<Long> numbers(String value) {
        return java.util.Arrays.stream(value.split("[,，]"))
                .map(String::trim)
                .filter(StringUtils::hasText)
                .map(item -> {
                    try {
                        return Long.parseLong(item);
                    } catch (NumberFormatException ex) {
                        return null;
                    }
                })
                .filter(java.util.Objects::nonNull)
                .toList();
    }

    private BigDecimal decimalOrNull(String value) {
        try {
            return new BigDecimal(value);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private BigDecimal decimal(Object value) {
        if (value instanceof BigDecimal decimal) {
            return decimal;
        }
        if (value instanceof Number number) {
            return new BigDecimal(number.toString());
        }
        return BigDecimal.ZERO;
    }

    private long number(Object value) {
        if (value instanceof Number num) {
            return num.longValue();
        }
        return 0L;
    }
}
