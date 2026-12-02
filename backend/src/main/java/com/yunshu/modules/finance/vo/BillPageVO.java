package com.yunshu.modules.finance.vo;

import com.yunshu.modules.finance.entity.BizVerificationBill;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** 账单中心列表结果 */
@Data
public class BillPageVO {

    private List<BizVerificationBill> records;

    private long total;

    private long page;

    private long pageSize;

    private Map<String, BigDecimal> summary;
}
