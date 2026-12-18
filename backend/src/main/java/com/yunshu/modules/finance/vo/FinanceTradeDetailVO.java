package com.yunshu.modules.finance.vo;

import com.yunshu.modules.finance.entity.BizFinanceTrade;
import com.yunshu.modules.finance.entity.BizVerificationBill;
import com.yunshu.modules.finance.entity.BizVerificationItem;
import com.yunshu.modules.finance.entity.BizVerificationOplog;
import com.yunshu.modules.finance.entity.BizVerificationSettle;
import lombok.Data;

import java.util.List;

/** 收支交易明细详情：交易 + 关联账单/结算/费用行 + 原交易/退款交易 + 账单操作日志 */
@Data
public class FinanceTradeDetailVO {

    private BizFinanceTrade trade;

    private BizVerificationBill bill;

    private BizVerificationSettle settle;

    private BizVerificationItem item;

    /** 费用行未核金额：取自来源单据三态冗余列（费用金额 - 已核 - 核销中，后端计算） */
    private java.math.BigDecimal itemRemaining;

    /** 退款交易对应的原交易 */
    private BizFinanceTrade originalTrade;

    /** 原交易对应的退款交易 */
    private BizFinanceTrade refundTrade;

    private List<BizVerificationOplog> oplogs;
}
