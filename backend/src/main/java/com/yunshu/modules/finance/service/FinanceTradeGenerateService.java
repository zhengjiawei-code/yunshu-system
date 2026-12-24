package com.yunshu.modules.finance.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.yunshu.common.datascope.DataScopeContext;
import com.yunshu.common.exception.BizException;
import com.yunshu.modules.finance.constant.FinanceEnums;
import com.yunshu.modules.finance.entity.BizFinanceAccount;
import com.yunshu.modules.finance.entity.BizFinanceTrade;
import com.yunshu.modules.finance.entity.BizVerificationBill;
import com.yunshu.modules.finance.entity.BizVerificationItem;
import com.yunshu.modules.finance.entity.BizVerificationSettle;
import com.yunshu.modules.finance.mapper.BizFinanceTradeMapper;
import com.yunshu.modules.finance.mapper.BizVerificationItemMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * 交易流水生成与冲销（必须与结算动作同事务）。
 * 粒度：核销账单（bill_type 1–3）按明细逐行生成；对账账单（4–5）整单一条净额流水。
 * 冲销：原流水置已冲销 + 生成等额反向退款流水，余额随之回退。
 */
@Service
@RequiredArgsConstructor
public class FinanceTradeGenerateService {

    private static final DateTimeFormatter PERIOD = DateTimeFormatter.ofPattern("yyyy-MM");
    private static final String RECON_FEE_NAME = "往来对账净额";
    private static final int MODE_NORMAL = 1;
    private static final int MODE_REFUND = 2;
    private static final int STATUS_CONFIRMED = 2;
    private static final int STATUS_REVERSED = 3;
    private static final int TYPE_INCOME = 1;
    private static final int TYPE_EXPENSE = 2;
    private static final int SCENE_OFFLINE = 1;
    private static final int SOURCE_RECON_BILL = 5;

    private final BizFinanceTradeMapper tradeMapper;
    private final BizVerificationItemMapper itemMapper;
    private final FinanceAccountService accountService;
    private final FinanceNoGenerator noGenerator;

    /** 结算后生成流水；重复结算（同 settle_id 已有正常流水）直接幂等返回 */
    public void generateForSettle(BizVerificationBill bill, BizVerificationSettle settle,
                                  LocalDateTime now, Long operatorId, String operatorName, String remark) {
        DataScopeContext.runAsSystem(() -> doGenerateForSettle(bill, settle, now, operatorId, operatorName, remark));
    }

    /** 取消结算：原流水置已冲销 + 生成等额退款流水；已冲销过的结算单幂等返回 */
    public void reverseForCancelSettle(BizVerificationBill bill, BizVerificationSettle settle,
                                       LocalDateTime now, Long operatorId, String operatorName, String reason) {
        DataScopeContext.runAsSystem(() -> doReverse(bill, settle, now, operatorId, operatorName, reason));
    }

    private void doGenerateForSettle(BizVerificationBill bill, BizVerificationSettle settle,
                                     LocalDateTime now, Long operatorId, String operatorName, String remark) {
        long exists = tradeMapper.selectCount(new QueryWrapper<BizFinanceTrade>()
                .eq("settle_id", settle.getId())
                .eq("trade_mode", MODE_NORMAL));
        if (exists > 0) {
            return;
        }
        List<BizFinanceTrade> drafts = buildDrafts(bill, settle, now, operatorId, operatorName, remark);
        if (drafts.isEmpty()) {
            return;
        }
        BigDecimal total = sum(drafts);
        BigDecimal expected = expectedAmount(bill);
        if (total.compareTo(expected) != 0) {
            throw new BizException(500, "结算流水金额与账单金额不一致：流水 " + total.toPlainString()
                    + "，账单 " + expected.toPlainString());
        }
        writeTrades(bill, drafts, total, now, operatorId);
    }

    private void doReverse(BizVerificationBill bill, BizVerificationSettle settle,
                           LocalDateTime now, Long operatorId, String operatorName, String reason) {
        List<BizFinanceTrade> originals = tradeMapper.selectList(new QueryWrapper<BizFinanceTrade>()
                .eq("settle_id", settle.getId())
                .eq("trade_mode", MODE_NORMAL)
                .isNull("reversed_by_id")
                .orderByAsc("id"));
        if (originals.isEmpty()) {
            return;
        }
        List<BizFinanceTrade> refunds = new ArrayList<>();
        for (BizFinanceTrade original : originals) {
            BizFinanceTrade refund = copyForRefund(original, now, operatorId, operatorName, reason);
            refunds.add(refund);
        }
        BigDecimal total = sum(refunds);
        writeTrades(bill, refunds, total, now, operatorId);
        for (int i = 0; i < originals.size(); i++) {
            BizFinanceTrade original = originals.get(i);
            BizFinanceTrade refund = refunds.get(i);
            tradeMapper.update(null, new LambdaUpdateWrapper<BizFinanceTrade>()
                    .eq(BizFinanceTrade::getId, original.getId())
                    .set(BizFinanceTrade::getTradeStatus, STATUS_REVERSED)
                    .set(BizFinanceTrade::getReversedById, refund.getId())
                    .set(BizFinanceTrade::getUpdateBy, operatorId));
        }
    }

    /** 按账单类型构建待写流水（余额字段此时为空，统一在写库前一次锁定账户） */
    private List<BizFinanceTrade> buildDrafts(BizVerificationBill bill, BizVerificationSettle settle,
                                              LocalDateTime now, Long operatorId, String operatorName, String remark) {
        List<BizFinanceTrade> drafts = new ArrayList<>();
        boolean recon = bill.getBillType() != null && bill.getBillType() >= 4;
        if (recon) {
            BigDecimal net = bill.getNetAmount() == null ? bill.getTotalAmount() : bill.getNetAmount();
            if (net == null || net.signum() == 0) {
                return drafts;
            }
            BizFinanceTrade trade = baseTrade(bill, settle, now, operatorId, operatorName, remark);
            trade.setBillItemId(0L);
            trade.setSourceType(SOURCE_RECON_BILL);
            trade.setSourceId(bill.getId());
            trade.setSourceNo(bill.getBillNo());
            trade.setFeeId(null);
            trade.setFeeCode(null);
            trade.setFeeName(RECON_FEE_NAME);
            trade.setFeeCategory(null);
            trade.setAmount(net.setScale(2, java.math.RoundingMode.HALF_UP));
            trade.setTradeType(net.signum() > 0 ? TYPE_INCOME : TYPE_EXPENSE);
            trade.setBizDeptId(bill.getDeptId());
            trade.setIdemKey(settle.getId() + ":0:" + MODE_NORMAL);
            drafts.add(trade);
            return drafts;
        }

        List<BizVerificationItem> items = itemMapper.selectList(new QueryWrapper<BizVerificationItem>()
                .eq("bill_id", bill.getId())
                .orderByAsc("id"));
        for (BizVerificationItem item : items) {
            BigDecimal actual = item.getActualAmount() == null ? BigDecimal.ZERO : item.getActualAmount();
            if (actual.signum() == 0) {
                continue;
            }
            BigDecimal signed = item.getSign() != null && item.getSign() == 2 ? actual.negate() : actual;
            if (bill.getPayDirection() != null && bill.getPayDirection() == FinanceEnums.DIRECTION_PAY) {
                signed = signed.negate();
            }
            BigDecimal amount = signed.setScale(2, java.math.RoundingMode.HALF_UP);
            BizFinanceTrade trade = baseTrade(bill, settle, now, operatorId, operatorName, remark);
            trade.setBillItemId(item.getId());
            trade.setSourceType(item.getSourceType());
            trade.setSourceId(item.getSourceId());
            trade.setSourceNo(item.getSourceNo());
            trade.setFeeId(item.getFeeId());
            trade.setFeeCode(item.getFeeCode());
            trade.setFeeName(item.getFeeName());
            trade.setFeeCategory(item.getFeeCategory());
            trade.setCustomerId(item.getCustomerId());
            trade.setCustomerName(item.getCustomerName());
            trade.setBizDeptId(item.getDeptId() == null ? bill.getDeptId() : item.getDeptId());
            trade.setAmount(amount);
            trade.setTradeType(amount.signum() > 0 ? TYPE_INCOME : TYPE_EXPENSE);
            trade.setIdemKey(settle.getId() + ":" + item.getId() + ":" + MODE_NORMAL);
            drafts.add(trade);
        }
        return drafts;
    }

    /** 账单级公共快照：账单、结算、往来单位、收支方式、机构、日期 */
    private BizFinanceTrade baseTrade(BizVerificationBill bill, BizVerificationSettle settle,
                                      LocalDateTime now, Long operatorId, String operatorName, String remark) {
        BizFinanceTrade trade = new BizFinanceTrade();
        trade.setTradeMode(MODE_NORMAL);
        trade.setTradeStatus(STATUS_CONFIRMED);
        trade.setTradeTime(now);
        trade.setCurrency("CNY");
        trade.setBillId(bill.getId());
        trade.setBillNo(bill.getBillNo());
        trade.setBillType(bill.getBillType());
        trade.setBusinessType(bill.getBusinessType());
        trade.setSettleId(settle.getId());
        trade.setSettleNo(settle.getSettleNo());
        trade.setCounterpartyType(bill.getCounterpartyType());
        trade.setCounterpartyId(bill.getCounterpartyId());
        trade.setCounterpartyName(bill.getCounterpartyName());
        trade.setCounterpartyRole(bill.getCounterpartyRole());
        trade.setChannelScene(SCENE_OFFLINE);
        trade.setPayChannelId(bill.getPayChannelId());
        trade.setPayChannelType(bill.getPayChannelType());
        trade.setPayChannelName(bill.getPayChannelName());
        trade.setDeptId(bill.getDeptId());
        LocalDateTime bizTime = bill.getVerifyTime() != null ? bill.getVerifyTime()
                : (bill.getCreateTime() != null ? bill.getCreateTime() : now);
        trade.setBusinessDate(bizTime.toLocalDate());
        trade.setAccountingDate(now.toLocalDate());
        trade.setPeriod(now.format(PERIOD));
        trade.setSettleBy(operatorId);
        trade.setSettleByName(operatorName);
        trade.setRemark(remark);
        trade.setCreateBy(operatorId);
        return trade;
    }

    /** 退款交易：金额取反、模式退款、回指原交易，其余快照与原交易一致 */
    private BizFinanceTrade copyForRefund(BizFinanceTrade original, LocalDateTime now,
                                          Long operatorId, String operatorName, String reason) {
        BizFinanceTrade refund = new BizFinanceTrade();
        refund.setTradeMode(MODE_REFUND);
        refund.setTradeStatus(STATUS_CONFIRMED);
        refund.setTradeTime(now);
        BigDecimal amount = original.getAmount().negate().setScale(2, java.math.RoundingMode.HALF_UP);
        refund.setAmount(amount);
        refund.setTradeType(amount.signum() > 0 ? TYPE_INCOME : TYPE_EXPENSE);
        refund.setCurrency(original.getCurrency());
        refund.setBillId(original.getBillId());
        refund.setBillNo(original.getBillNo());
        refund.setBillType(original.getBillType());
        refund.setBusinessType(original.getBusinessType());
        refund.setBillItemId(original.getBillItemId());
        refund.setSettleId(original.getSettleId());
        refund.setSettleNo(original.getSettleNo());
        refund.setSourceType(original.getSourceType());
        refund.setSourceId(original.getSourceId());
        refund.setSourceNo(original.getSourceNo());
        refund.setFeeId(original.getFeeId());
        refund.setFeeCode(original.getFeeCode());
        refund.setFeeName(original.getFeeName());
        refund.setFeeCategory(original.getFeeCategory());
        refund.setCounterpartyType(original.getCounterpartyType());
        refund.setCounterpartyId(original.getCounterpartyId());
        refund.setCounterpartyName(original.getCounterpartyName());
        refund.setCounterpartyRole(original.getCounterpartyRole());
        refund.setChannelScene(original.getChannelScene());
        refund.setThirdTradeNo(original.getThirdTradeNo());
        refund.setPayChannelId(original.getPayChannelId());
        refund.setPayChannelType(original.getPayChannelType());
        refund.setPayChannelName(original.getPayChannelName());
        refund.setAccountId(original.getAccountId());
        refund.setAccountName(original.getAccountName());
        refund.setAccountBank(original.getAccountBank());
        refund.setAccountNo(original.getAccountNo());
        refund.setDeptId(original.getDeptId());
        refund.setBizDeptId(original.getBizDeptId());
        refund.setCustomerId(original.getCustomerId());
        refund.setCustomerName(original.getCustomerName());
        refund.setBusinessDate(original.getBusinessDate());
        refund.setAccountingDate(now.toLocalDate());
        refund.setPeriod(now.format(PERIOD));
        refund.setReverseOfId(original.getId());
        refund.setSettleBy(operatorId);
        refund.setSettleByName(operatorName);
        refund.setRemark(reason);
        refund.setCreateBy(operatorId);
        refund.setIdemKey(original.getSettleId() + ":" + original.getBillItemId() + ":" + MODE_REFUND);
        return refund;
    }

    /**
     * 写流水：整批只锁一次账户、只累加一次余额，再按顺序回填每行前后余额。
     * 账户口径为首期唯一公司归集户。
     */
    private void writeTrades(BizVerificationBill bill, List<BizFinanceTrade> drafts,
                             BigDecimal total, LocalDateTime now, Long operatorId) {
        BizFinanceAccount account = accountService.defaultAccount();
        BizFinanceAccount latest = accountService.lockAndApply(account.getId(), total);
        BigDecimal running = latest.getCurrentBalance().subtract(total);
        for (BizFinanceTrade trade : drafts) {
            trade.setAccountId(account.getId());
            trade.setAccountName(account.getAccountName());
            trade.setAccountBank(account.getBankName());
            trade.setAccountNo(account.getAccountNo());
            trade.setBalanceBefore(running.setScale(2, java.math.RoundingMode.HALF_UP));
            running = running.add(trade.getAmount());
            trade.setBalanceAfter(running.setScale(2, java.math.RoundingMode.HALF_UP));
            trade.setTradeNo(noGenerator.next(trade.getAmount().signum() > 0 ? "RE" : "PY", 6));
            trade.setCreateTime(now);
            trade.setDeptId(trade.getDeptId() == null ? bill.getDeptId() : trade.getDeptId());
            tradeMapper.insert(trade);
        }
    }

    private BigDecimal sum(List<BizFinanceTrade> trades) {
        return trades.stream()
                .map(BizFinanceTrade::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private BigDecimal expectedAmount(BizVerificationBill bill) {
        boolean recon = bill.getBillType() != null && bill.getBillType() >= 4;
        if (recon) {
            BigDecimal net = bill.getNetAmount() == null ? bill.getTotalAmount() : bill.getNetAmount();
            return net == null ? BigDecimal.ZERO : net;
        }
        return bill.getTotalAmount() == null ? BigDecimal.ZERO : bill.getTotalAmount();
    }
}
