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

/** 收支交易明细（V61；只增台账，冲销走反向退款交易） */
@Data
@TableName("biz_finance_trade")
public class BizFinanceTrade {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String tradeNo;

    /** 1收入 2支出 */
    private Integer tradeType;

    /** 1正常 2退款（反向） */
    private Integer tradeMode;

    /** 1待确认 2已确认 3已冲销 */
    private Integer tradeStatus;

    private LocalDateTime tradeTime;

    /** 带符号金额：收入正、支出负 */
    private BigDecimal amount;

    private String currency;

    private Long billId;

    private String billNo;

    /** 交易类型，沿用账单：1运单收付款 2车次收付款 3手工单据 4承运商对账 5网点对账 */
    private Integer billType;

    private Integer businessType;

    /** 核销账单=明细行ID；对账净额流水=0 */
    private Long billItemId;

    private Long settleId;

    private String settleNo;

    /** 1运单 2车次 3子车次 4手工单据 5对账账单 */
    private Integer sourceType;

    private Long sourceId;

    private String sourceNo;

    private Long feeId;

    private String feeCode;

    private String feeName;

    private Integer feeCategory;

    private Integer counterpartyType;

    private Long counterpartyId;

    private String counterpartyName;

    private Integer counterpartyRole;

    /** 1平台线下 2平台线上 3平台账户 */
    private Integer channelScene;

    private String thirdTradeNo;

    private LocalDateTime thirdPayTime;

    private Long payChannelId;

    private Integer payChannelType;

    private String payChannelName;

    private Long accountId;

    private String accountName;

    private String accountBank;

    private String accountNo;

    private BigDecimal balanceBefore;

    private BigDecimal balanceAfter;

    @TableField(fill = FieldFill.INSERT)
    private Long deptId;

    private Long bizDeptId;

    private Long customerId;

    private String customerName;

    private LocalDate businessDate;

    private LocalDate accountingDate;

    private String period;

    private Long reverseOfId;

    private Long reversedById;

    private Long settleBy;

    private String settleByName;

    private String remark;

    private String idemKey;

    @TableField(fill = FieldFill.INSERT)
    private Long createBy;

    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Long updateBy;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;

    /** 费用归属机构名称（展示用，不入表） */
    @TableField(exist = false)
    private String bizDeptName;
}
