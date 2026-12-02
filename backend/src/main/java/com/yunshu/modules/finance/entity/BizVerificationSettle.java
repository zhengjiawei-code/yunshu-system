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

/** 结算记录（V49；取消结算作废旧号，重结新号） */
@Data
@TableName("biz_verification_settle")
public class BizVerificationSettle {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long billId;

    private String settleNo;

    private String billNo;

    private BigDecimal settleAmount;

    /** 1有效 2已作废（取消结算） */
    private Integer status;

    private Long settleBy;

    private String settleByName;

    private LocalDateTime settleTime;

    private Long cancelBy;

    private String cancelByName;

    private LocalDateTime cancelTime;

    private String cancelReason;

    @TableField(fill = FieldFill.INSERT)
    private Long deptId;

    private LocalDateTime createTime;

    @TableLogic
    private Integer deleted;
}
