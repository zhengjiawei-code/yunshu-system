package com.yunshu.modules.finance.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 账单操作日志（V49；只增不删，无 deleted 列） */
@Data
@TableName("biz_verification_oplog")
public class BizVerificationOplog {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String billNo;

    private Long billId;

    /** 1发起 2审核通过 3驳回 4取消审核 5结算 6取消结算 7撤销 */
    private Integer action;

    private Long operatorId;

    private String operatorName;

    private LocalDateTime opTime;

    private BigDecimal amount;

    private BigDecimal billTotal;

    private String itemSnapshot;

    private String remark;

    private String idemKey;

    @TableField(fill = FieldFill.INSERT)
    private Long deptId;

    @TableField(fill = FieldFill.INSERT)
    private Long createBy;

    private LocalDateTime createTime;
}
