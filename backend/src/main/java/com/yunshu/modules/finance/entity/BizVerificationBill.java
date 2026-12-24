package com.yunshu.modules.finance.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** 账单主表（V49，核销 + 承运商对账 + 网点对账共用） */
@Data
@TableName("biz_verification_bill")
public class BizVerificationBill {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String billNo;

    @TableField(fill = FieldFill.INSERT)
    private Long deptId;

    /** 1运单收付款 2车次收付款 3手工单据 4承运商对账 5网点对账 */
    private Integer billType;

    /** 1运费 2返款 3运输费 4落货费 5外转费 6派送费 7代收款 8承运商往来 9网点往来 */
    private Integer businessType;

    /** 1收款/应收 2付款/应付 3无需收付 */
    private Integer payDirection;

    private BigDecimal totalAmount;

    private BigDecimal netAmount;

    private BigDecimal grossReceivable;

    private BigDecimal grossPayable;

    private LocalDate periodStart;

    private LocalDate periodEnd;

    private Long counterpartyId;

    private Integer counterpartyType;

    private String counterpartyName;

    private String counterpartyPhone;

    private Integer counterpartyRole;

    private String agentName;

    private Integer auditStatus;

    private Integer settleStatus;

    private Long payChannelId;

    private Integer payChannelType;

    private String payChannelName;

    private String accountName;

    private String bankName;

    private String accountNo;

    private String summary;

    private Integer itemCount;

    /* ---------- 网点对账口径快照（V73，仅 bill_type=5 使用） ---------- */

    /** 结算方式快照：1一票一议 2按比例 */
    private Integer settleMode;

    private BigDecimal settleRatio;

    private Long settleFormulaId;

    private String settleFormulaName;

    private Integer settleFormulaVer;

    private String settleExpression;

    private Long landingShareFormulaId;

    private String landingShareFormulaName;

    private Integer landingShareFormulaVer;

    private String landingShareExpression;

    private BigDecimal landingShareTotal;

    /** 到站费用分摊规则快照：1按重量 2按体积 3按重泡比计费重量 */
    private Integer allocRule;

    private String allocRuleName;

    private BigDecimal allocSourceTotal;

    private BigDecimal allocAmountTotal;

    private String excludedSummary;

    private Integer excludedCount;

    /** 对账对应子车次ID（多子车次合批时取首个，其余见明细） */
    private Long tripDestId;

    private Long destDeptId;

    /** 对账分组号：同一运达网点多子车次合批 */
    private String reconGroupNo;

    /** 核销方式：1人工核销 2自动核销 */
    private Integer verifyMode;

    private LocalDateTime verifyTime;

    private Long verifyBy;

    private String verifyByName;

    private LocalDateTime auditTime;

    private Long auditBy;

    private String auditByName;

    private String auditRemark;

    private LocalDateTime cancelAuditTime;

    private Long cancelAuditBy;

    private String cancelAuditByName;

    private String cancelAuditReason;

    private String settleNo;

    private LocalDateTime settleTime;

    private Long settleBy;

    private String settleByName;

    private String settleRemark;

    private LocalDateTime cancelSettleTime;

    private Long cancelSettleBy;

    private String cancelSettleByName;

    private String cancelSettleReason;

    @TableField(fill = FieldFill.INSERT)
    private Long createBy;

    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Long updateBy;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}
