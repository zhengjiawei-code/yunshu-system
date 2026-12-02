package com.yunshu.modules.finance.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 账单明细（V49；一行 = 一个单据的一个费用项） */
@Data
@TableName("biz_verification_item")
public class BizVerificationItem {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long billId;

    private Long feeId;

    /** 1运单 2车次 3子车次 */
    private Integer sourceType;

    private Long sourceId;

    private String sourceNo;

    private Long tripDestId;

    private Long destDeptId;

    private String destDeptName;

    @TableField(fill = FieldFill.INSERT)
    private Long deptId;

    private Long customerId;

    private String customerName;

    private Integer sourceStatus;

    private String sourceStatusName;

    private String sourceRelateNo;

    private String sourceShipNo;

    private String sourceDestName;

    private String sourceCargo;

    private Long transferId;

    private String transferTaskNo;

    private String transferNo;

    private LocalDateTime transferTime;

    private Integer signStatus;

    private LocalDateTime signTime;

    private String feeCode;

    private String feeName;

    private Integer feeCategory;

    private Integer sign;

    private BigDecimal feeAmount;

    private BigDecimal verifiedBefore;

    private BigDecimal pendingBefore;

    private BigDecimal actualAmount;

    private LocalDateTime verifyTime;

    private LocalDateTime settleTime;

    private String verifyByName;

    private String auditByName;

    private String settleByName;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}
