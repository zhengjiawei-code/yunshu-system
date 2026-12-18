package com.yunshu.modules.finance.service;

import com.baomidou.dynamic.datasource.annotation.DS;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yunshu.common.datascope.DataScopeContext;
import com.yunshu.common.exception.BizException;
import com.yunshu.modules.finance.constant.FinanceEnums;
import com.yunshu.modules.finance.dto.BillActionRequest;
import com.yunshu.modules.finance.dto.BillListQuery;
import com.yunshu.modules.finance.entity.BizVerificationBill;
import com.yunshu.modules.finance.entity.BizVerificationItem;
import com.yunshu.modules.finance.entity.BizVerificationOplog;
import com.yunshu.modules.finance.entity.BizVerificationSettle;
import com.yunshu.modules.finance.mapper.BizVerificationBillMapper;
import com.yunshu.modules.finance.mapper.BizVerificationItemMapper;
import com.yunshu.modules.finance.mapper.BizVerificationOplogMapper;
import com.yunshu.modules.finance.mapper.BizVerificationSettleMapper;
import com.yunshu.modules.finance.vo.BillDetailVO;
import com.yunshu.modules.finance.vo.BillPageVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 账单中心：查询、审核/驳回/取消审核、结算/取消结算、撤销、操作日志。
 * 状态推进全部用条件更新，保证并发下只有一次动作成功。
 */
@Service
@RequiredArgsConstructor
public class BillService {

    private static final int MAX_PAGE_SIZE = 100;

    private final BizVerificationBillMapper billMapper;
    private final BizVerificationItemMapper itemMapper;
    private final BizVerificationSettleMapper settleMapper;
    private final BizVerificationOplogMapper oplogMapper;
    private final FinanceNoGenerator noGenerator;
    private final VerificationTotalsService totalsService;
    private final FinanceTradeGenerateService tradeGenerateService;
    private final ObjectMapper objectMapper;

    public BillPageVO page(BillListQuery query) {
        QueryWrapper<BizVerificationBill> wrapper = buildWrapper(query);
        applySort(wrapper, query.getSortBy(), query.getSortOrder());
        int pageNum = Math.max(query.getPage(), 1);
        int pageSize = query.getPageSize() < 1 ? 20 : Math.min(query.getPageSize(), MAX_PAGE_SIZE);
        Page<BizVerificationBill> page = billMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);

        BillPageVO vo = new BillPageVO();
        vo.setRecords(page.getRecords());
        vo.setTotal(page.getTotal());
        vo.setPage(pageNum);
        vo.setPageSize(pageSize);

        // 合计查询不能带 ORDER BY（聚合 SQL 下会触发 ONLY_FULL_GROUP_BY）
        QueryWrapper<BizVerificationBill> sumWrapper = buildWrapper(query);
        sumWrapper.select("IFNULL(SUM(total_amount),0) AS total_amount");
        List<Map<String, Object>> maps = billMapper.selectMaps(sumWrapper);
        BigDecimal total = BigDecimal.ZERO;
        if (!maps.isEmpty()) {
            Object value = maps.get(0).get("total_amount");
            if (value instanceof BigDecimal decimal) {
                total = decimal;
            } else if (value instanceof Number number) {
                total = new BigDecimal(number.toString());
            }
        }
        Map<String, BigDecimal> summary = new LinkedHashMap<>();
        summary.put("totalAmount", total);
        vo.setSummary(summary);
        return vo;
    }

    public List<BizVerificationBill> listAll(BillListQuery query) {
        QueryWrapper<BizVerificationBill> wrapper = buildWrapper(query);
        applySort(wrapper, query.getSortBy(), query.getSortOrder());
        return billMapper.selectList(wrapper);
    }

    public BillDetailVO detail(Long id) {
        BizVerificationBill bill = billMapper.selectById(id);
        if (bill == null) {
            throw new BizException(403, "账单不存在或无权访问");
        }
        List<BizVerificationItem> items = itemMapper.selectList(new QueryWrapper<BizVerificationItem>()
                .eq("bill_id", id).orderByAsc("id"));
        List<BizVerificationOplog> oplogs = oplogMapper.selectList(new QueryWrapper<BizVerificationOplog>()
                .eq("bill_id", id).orderByDesc("id"));
        BillDetailVO vo = new BillDetailVO();
        vo.setBill(bill);
        vo.setItems(items);
        vo.setOplogs(oplogs);
        return vo;
    }

    public List<BizVerificationOplog> oplogs(String billNo) {
        return oplogMapper.selectList(new QueryWrapper<BizVerificationOplog>()
                .eq("bill_no", billNo).orderByDesc("id"));
    }

    @DS("master")
    @Transactional(rollbackFor = Exception.class)
    public BillDetailVO audit(Long id, BillActionRequest request) {
        DataScopeContext context = DataScopeContext.require("账单审核");
        BizVerificationBill bill = requireBill(id);
        if (bill.getAuditStatus() == null || bill.getAuditStatus() != FinanceEnums.AUDIT_PENDING) {
            throw new BizException(409, "仅待审核账单可审核");
        }
        Integer result = request.getResult();
        if (result == null || (result != 1 && result != 2)) {
            throw new BizException(400, "审核结果非法");
        }
        if (result == 2 && !StringUtils.hasText(request.getRemark())) {
            throw new BizException(400, "驳回必须填写审核意见");
        }
        LocalDateTime now = LocalDateTime.now();
        String operator = operatorName(context);
        int updated = billMapper.update(null, new LambdaUpdateWrapper<BizVerificationBill>()
                .eq(BizVerificationBill::getId, id)
                .eq(BizVerificationBill::getAuditStatus, FinanceEnums.AUDIT_PENDING)
                .eq(BizVerificationBill::getSettleStatus, FinanceEnums.SETTLE_NONE)
                .set(BizVerificationBill::getAuditStatus, result == 1 ? FinanceEnums.AUDIT_PASSED : FinanceEnums.AUDIT_REJECTED)
                .set(BizVerificationBill::getAuditTime, now)
                .set(BizVerificationBill::getAuditBy, context.getUserId())
                .set(BizVerificationBill::getAuditByName, operator)
                .set(BizVerificationBill::getAuditRemark, request.getRemark()));
        if (updated == 0) {
            throw new BizException(409, "账单状态已变化，请刷新后重试");
        }
        totalsService.refreshBill(id);
        writeLog(bill, result == 1 ? FinanceEnums.OP_AUDIT_PASS : FinanceEnums.OP_REJECT,
                bill.getTotalAmount(), operator, context, request.getRemark());
        return detail(id);
    }

    @DS("master")
    @Transactional(rollbackFor = Exception.class)
    public BillDetailVO cancelAudit(Long id, BillActionRequest request) {
        DataScopeContext context = DataScopeContext.require("取消审核");
        BizVerificationBill bill = requireBill(id);
        if (!StringUtils.hasText(request.getReason())) {
            throw new BizException(400, "请填写取消审核原因");
        }
        LocalDateTime now = LocalDateTime.now();
        String operator = operatorName(context);
        int updated = billMapper.update(null, new LambdaUpdateWrapper<BizVerificationBill>()
                .eq(BizVerificationBill::getId, id)
                .eq(BizVerificationBill::getAuditStatus, FinanceEnums.AUDIT_PASSED)
                .eq(BizVerificationBill::getSettleStatus, FinanceEnums.SETTLE_NONE)
                .set(BizVerificationBill::getAuditStatus, FinanceEnums.AUDIT_PENDING)
                .set(BizVerificationBill::getCancelAuditTime, now)
                .set(BizVerificationBill::getCancelAuditBy, context.getUserId())
                .set(BizVerificationBill::getCancelAuditByName, operator)
                .set(BizVerificationBill::getCancelAuditReason, request.getReason()));
        if (updated == 0) {
            throw new BizException(409, "仅已审核且未结算的账单可取消审核");
        }
        totalsService.refreshBill(id);
        writeLog(bill, FinanceEnums.OP_CANCEL_AUDIT, bill.getTotalAmount(), operator, context, request.getReason());
        return detail(id);
    }

    @DS("master")
    @Transactional(rollbackFor = Exception.class)
    public BillDetailVO settle(Long id, BillActionRequest request) {
        DataScopeContext context = DataScopeContext.require("账单结算");
        BizVerificationBill bill = requireBill(id);
        if (bill.getAuditStatus() == null || bill.getAuditStatus() != FinanceEnums.AUDIT_PASSED
                || bill.getSettleStatus() == null || bill.getSettleStatus() != FinanceEnums.SETTLE_NONE) {
            throw new BizException(409, "仅已审核且未结算的账单可结算");
        }
        LocalDateTime now = LocalDateTime.now();
        String operator = operatorName(context);
        String settleNo = noGenerator.next("RAB");
        int updated = billMapper.update(null, new LambdaUpdateWrapper<BizVerificationBill>()
                .eq(BizVerificationBill::getId, id)
                .eq(BizVerificationBill::getAuditStatus, FinanceEnums.AUDIT_PASSED)
                .eq(BizVerificationBill::getSettleStatus, FinanceEnums.SETTLE_NONE)
                .set(BizVerificationBill::getSettleStatus, FinanceEnums.SETTLE_DONE)
                .set(BizVerificationBill::getSettleNo, settleNo)
                .set(BizVerificationBill::getSettleTime, now)
                .set(BizVerificationBill::getSettleBy, context.getUserId())
                .set(BizVerificationBill::getSettleByName, operator)
                .set(BizVerificationBill::getSettleRemark, request == null ? null : request.getRemark()));
        if (updated == 0) {
            throw new BizException(409, "账单状态已变化，请刷新后重试");
        }

        BizVerificationSettle settle = new BizVerificationSettle();
        settle.setBillId(id);
        settle.setBillNo(bill.getBillNo());
        settle.setSettleNo(settleNo);
        settle.setSettleAmount(bill.getTotalAmount());
        settle.setStatus(1);
        settle.setSettleBy(context.getUserId());
        settle.setSettleByName(operator);
        settle.setSettleTime(now);
        settle.setDeptId(bill.getDeptId());
        settleMapper.insert(settle);

        itemMapper.update(null, new LambdaUpdateWrapper<BizVerificationItem>()
                .eq(BizVerificationItem::getBillId, id)
                .set(BizVerificationItem::getSettleTime, now)
                .set(BizVerificationItem::getSettleByName, operator));

        // 同事务生成资金流水：核销账单按明细逐条、对账账单整单一条净额
        tradeGenerateService.generateForSettle(bill, settle, now, context.getUserId(), operator,
                request == null ? null : request.getRemark());

        totalsService.refreshBill(id);

        writeLog(bill, FinanceEnums.OP_SETTLE, bill.getTotalAmount(), operator, context,
                request == null ? null : request.getRemark());
        return detail(id);
    }

    @DS("master")
    @Transactional(rollbackFor = Exception.class)
    public BillDetailVO cancelSettle(Long id, BillActionRequest request) {
        DataScopeContext context = DataScopeContext.require("取消结算");
        BizVerificationBill bill = requireBill(id);
        if (!StringUtils.hasText(request.getReason())) {
            throw new BizException(400, "请填写取消结算原因");
        }
        LocalDateTime now = LocalDateTime.now();
        String operator = operatorName(context);
        BizVerificationSettle activeSettle = settleMapper.selectOne(new QueryWrapper<BizVerificationSettle>()
                .eq("bill_id", id)
                .eq("status", 1)
                .orderByDesc("id")
                .last("LIMIT 1"));
        int updated = billMapper.update(null, new LambdaUpdateWrapper<BizVerificationBill>()
                .eq(BizVerificationBill::getId, id)
                .eq(BizVerificationBill::getSettleStatus, FinanceEnums.SETTLE_DONE)
                .set(BizVerificationBill::getSettleStatus, FinanceEnums.SETTLE_NONE)
                .set(BizVerificationBill::getSettleNo, null)
                .set(BizVerificationBill::getSettleTime, null)
                .set(BizVerificationBill::getSettleBy, null)
                .set(BizVerificationBill::getSettleByName, null)
                .set(BizVerificationBill::getCancelSettleTime, now)
                .set(BizVerificationBill::getCancelSettleBy, context.getUserId())
                .set(BizVerificationBill::getCancelSettleByName, operator)
                .set(BizVerificationBill::getCancelSettleReason, request.getReason()));
        if (updated == 0) {
            throw new BizException(409, "仅已结算账单可取消结算");
        }

        settleMapper.update(null, new LambdaUpdateWrapper<BizVerificationSettle>()
                .eq(BizVerificationSettle::getBillId, id)
                .eq(BizVerificationSettle::getStatus, 1)
                .set(BizVerificationSettle::getStatus, 2)
                .set(BizVerificationSettle::getCancelBy, context.getUserId())
                .set(BizVerificationSettle::getCancelByName, operator)
                .set(BizVerificationSettle::getCancelTime, now)
                .set(BizVerificationSettle::getCancelReason, request.getReason()));

        itemMapper.update(null, new LambdaUpdateWrapper<BizVerificationItem>()
                .eq(BizVerificationItem::getBillId, id)
                .set(BizVerificationItem::getSettleTime, null)
                .set(BizVerificationItem::getSettleByName, null));

        // 同事务冲销：原流水置已冲销 + 生成等额反向退款流水
        if (activeSettle != null) {
            tradeGenerateService.reverseForCancelSettle(bill, activeSettle, now, context.getUserId(), operator,
                    request.getReason());
        }

        totalsService.refreshBill(id);

        writeLog(bill, FinanceEnums.OP_CANCEL_SETTLE, bill.getTotalAmount(), operator, context, request.getReason());
        return detail(id);
    }

    @DS("master")
    @Transactional(rollbackFor = Exception.class)
    public void revoke(Long id, BillActionRequest request) {
        DataScopeContext context = DataScopeContext.require("撤销账单");
        BizVerificationBill bill = requireBill(id);
        if (!StringUtils.hasText(request.getReason())) {
            throw new BizException(400, "请填写撤销原因");
        }
        if (bill.getSettleStatus() != null && bill.getSettleStatus() == FinanceEnums.SETTLE_DONE) {
            throw new BizException(409, "已结算账单不能撤销，请先取消结算");
        }
        if (bill.getAuditStatus() != null && bill.getAuditStatus() == FinanceEnums.AUDIT_PASSED) {
            throw new BizException(409, "已审核账单不能撤销，请先取消审核");
        }
        List<BizVerificationItem> items = itemMapper.selectList(new QueryWrapper<BizVerificationItem>()
                .eq("bill_id", id));
        int updated = billMapper.update(null, new LambdaUpdateWrapper<BizVerificationBill>()
                .eq(BizVerificationBill::getId, id)
                .eq(BizVerificationBill::getDeleted, 0)
                .in(BizVerificationBill::getAuditStatus, FinanceEnums.AUDIT_PENDING, FinanceEnums.AUDIT_REJECTED)
                .eq(BizVerificationBill::getSettleStatus, FinanceEnums.SETTLE_NONE)
                .set(BizVerificationBill::getDeleted, 1));
        if (updated == 0) {
            throw new BizException(409, "账单状态已变化，仅待审核或已驳回账单可撤销");
        }
        itemMapper.update(null, new LambdaUpdateWrapper<BizVerificationItem>()
                .eq(BizVerificationItem::getBillId, id)
                .set(BizVerificationItem::getDeleted, 1));

        totalsService.refreshSources(items);

        BizVerificationOplog log = buildLog(bill, FinanceEnums.OP_REVOKE, bill.getTotalAmount(),
                operatorName(context), context, request.getReason());
        log.setItemSnapshot(snapshot(items));
        oplogMapper.insert(log);
    }

    /**
     * 自动核销写入入口：在线支付回写时调用，将账单核销方式置为自动核销。
     * 本次仅预留入口，不接入在线支付逻辑。
     */
    @DS("master")
    @Transactional(rollbackFor = Exception.class)
    public void markAutoVerify(Long billId) {
        BizVerificationBill bill = requireBill(billId);
        if (bill.getVerifyMode() != null && bill.getVerifyMode() == FinanceEnums.VERIFY_MODE_AUTO) {
            return;
        }
        billMapper.update(null, new LambdaUpdateWrapper<BizVerificationBill>()
                .eq(BizVerificationBill::getId, billId)
                .set(BizVerificationBill::getVerifyMode, FinanceEnums.VERIFY_MODE_AUTO));
    }

    private QueryWrapper<BizVerificationBill> buildWrapper(BillListQuery query) {
        QueryWrapper<BizVerificationBill> wrapper = new QueryWrapper<>();
        if (query.getIds() != null && !query.getIds().isEmpty()) {
            wrapper.in("id", query.getIds());
        }
        if ("settle".equalsIgnoreCase(query.getTab())) {
            wrapper.eq("audit_status", FinanceEnums.AUDIT_PASSED);
        }
        Map<String, String> filters = query.getFilters();
        if (filters != null) {
            filters.forEach((key, value) -> {
                if (!StringUtils.hasText(value)) {
                    return;
                }
                String text = value.trim();
                switch (key) {
                    case "billNo" -> wrapper.like("bill_no", text);
                    case "summary" -> wrapper.like("summary", text);
                    case "billType" -> applyIn(wrapper, "bill_type", text);
                    case "businessType" -> applyIn(wrapper, "business_type", text);
                    case "payDirection" -> applyIn(wrapper, "pay_direction", text);
                    case "amount" -> applyRange(wrapper, "total_amount", text);
                    case "auditStatus" -> applyIn(wrapper, "audit_status", text);
                    case "settleStatus" -> applyIn(wrapper, "settle_status", text);
                    case "verifyMode" -> applyIn(wrapper, "verify_mode", text);
                    case "payChannelName" -> wrapper.like("pay_channel_name", text);
                    case "counterpartyName" -> wrapper.like("counterparty_name", text);
                    case "verifyByName" -> wrapper.like("verify_by_name", text);
                    case "verifyTime" -> applyDateRange(wrapper, "verify_time", text);
                    case "settleNo" -> wrapper.like("settle_no", text);
                    default -> {
                    }
                }
            });
        }
        return wrapper;
    }

    private void applyRange(QueryWrapper<BizVerificationBill> wrapper, String column, String value) {
        String[] parts = value.split("~", -1);
        if (parts.length > 0 && StringUtils.hasText(parts[0])) {
            wrapper.ge(column, parts[0].trim());
        }
        if (parts.length > 1 && StringUtils.hasText(parts[1])) {
            wrapper.le(column, parts[1].trim());
        }
    }

    private void applyIn(QueryWrapper<BizVerificationBill> wrapper, String column, String value) {
        List<Long> values = numbers(value);
        if (!values.isEmpty()) {
            wrapper.in(column, values);
        }
    }

    private void applyDateRange(QueryWrapper<BizVerificationBill> wrapper, String column, String value) {
        String[] parts = value.split("~", -1);
        if (parts.length > 0 && StringUtils.hasText(parts[0])) {
            wrapper.ge(column, parts[0].trim() + " 00:00:00");
        }
        if (parts.length > 1 && StringUtils.hasText(parts[1])) {
            wrapper.le(column, parts[1].trim() + " 23:59:59");
        }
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

    private void applySort(QueryWrapper<BizVerificationBill> wrapper, String sortBy, String sortOrder) {
        String column = switch (sortBy == null ? "" : sortBy) {
            case "billNo" -> "bill_no";
            case "summary" -> "summary";
            case "billType" -> "bill_type";
            case "businessType" -> "business_type";
            case "payDirection" -> "pay_direction";
            case "amount" -> "total_amount";
            case "auditStatus" -> "audit_status";
            case "settleStatus" -> "settle_status";
            case "verifyMode" -> "verify_mode";
            case "payChannelName" -> "pay_channel_name";
            case "counterpartyName" -> "counterparty_name";
            case "verifyByName" -> "verify_by_name";
            case "verifyTime" -> "verify_time";
            default -> "verify_time";
        };
        boolean asc = "asc".equalsIgnoreCase(sortOrder);
        wrapper.orderBy(true, asc, column).orderByDesc("id");
    }

    private BizVerificationBill requireBill(Long id) {
        BizVerificationBill bill = billMapper.selectById(id);
        if (bill == null) {
            throw new BizException(403, "账单不存在或无权访问");
        }
        return bill;
    }

    private String operatorName(DataScopeContext context) {
        return StringUtils.hasText(context.getUsername()) ? context.getUsername() : "系统";
    }

    private void writeLog(BizVerificationBill bill, int action, BigDecimal amount, String operator,
                          DataScopeContext context, String remark) {
        oplogMapper.insert(buildLog(bill, action, amount, operator, context, remark));
    }

    private BizVerificationOplog buildLog(BizVerificationBill bill, int action, BigDecimal amount,
                                          String operator, DataScopeContext context, String remark) {
        BizVerificationOplog log = new BizVerificationOplog();
        log.setBillNo(bill.getBillNo());
        log.setBillId(bill.getId());
        log.setAction(action);
        log.setOperatorId(context.getUserId());
        log.setOperatorName(operator);
        log.setOpTime(LocalDateTime.now());
        log.setAmount(amount);
        log.setBillTotal(bill.getTotalAmount());
        log.setRemark(remark);
        log.setDeptId(bill.getDeptId());
        log.setCreateBy(context.getUserId());
        return log;
    }

    private String snapshot(List<BizVerificationItem> items) {
        try {
            return objectMapper.writeValueAsString(items);
        } catch (JsonProcessingException ex) {
            return "[]";
        }
    }
}
