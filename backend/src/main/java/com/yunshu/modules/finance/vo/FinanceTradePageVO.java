package com.yunshu.modules.finance.vo;

import com.yunshu.modules.finance.entity.BizFinanceTrade;
import lombok.Data;

import java.util.List;
import java.util.Map;

/** 收支交易明细列表结果 */
@Data
public class FinanceTradePageVO {

    private List<BizFinanceTrade> records;

    private long total;

    private long page;

    private long pageSize;

    /** totalCount / incomeAmount / expenseAmount / netAmount / refundAmount / refundCount / accountBalance */
    private Map<String, Object> summary;
}
