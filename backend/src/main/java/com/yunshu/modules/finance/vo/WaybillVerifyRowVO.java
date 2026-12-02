package com.yunshu.modules.finance.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** 运单核销信息行（一行 = 一个费用项） */
@Data
public class WaybillVerifyRowVO {

    private String feeCode;

    private String feeName;

    /** 覆盖该费用的账单号，按发起时间倒序；空表示未发起 */
    private List<String> billNos;

    /** 核销金额 = 费用合计 */
    private BigDecimal amount;

    /** 已核金额 = 已审核且已结算的明细实核合计 */
    private BigDecimal settledAmount;

    /** 未核金额 = 核销金额 − 已核金额（下限 0） */
    private BigDecimal unsettledAmount;

    /** 费用级核销状态：2未核销 3核销中 4部分核销 5已核销 */
    private Integer verifyStatus;

    /** 最近一张账单的审核状态；未发起为空 */
    private Integer auditStatus;

    /** 最近一张账单的结算状态；未发起为空 */
    private Integer settleStatus;

    /** 核销方式：1人工核销 2自动核销；未发起为空 */
    private Integer verifyMode;

    private LocalDateTime verifyTime;

    private String verifyByName;

    private LocalDateTime auditTime;

    private String auditByName;

    private LocalDateTime settleTime;

    private String settleByName;

    private String summary;
}
