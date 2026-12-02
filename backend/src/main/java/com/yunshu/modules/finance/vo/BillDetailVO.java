package com.yunshu.modules.finance.vo;

import com.yunshu.modules.finance.entity.BizVerificationBill;
import com.yunshu.modules.finance.entity.BizVerificationItem;
import com.yunshu.modules.finance.entity.BizVerificationOplog;
import lombok.Data;

import java.util.List;

/** 账单详情：主表 + 明细 + 操作日志 */
@Data
public class BillDetailVO {

    private BizVerificationBill bill;

    private List<BizVerificationItem> items;

    private List<BizVerificationOplog> oplogs;
}
