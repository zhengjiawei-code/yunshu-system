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
