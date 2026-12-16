package com.yunshu.modules.finance.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** 资金账户（V61；首期只启用 1 条公司归集户，多账户二期） */
@Data
@TableName("biz_finance_account")
public class BizFinanceAccount {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String accountCode;

    private String accountName;

    /** 1公司归集户 2支付通道户 3网点预存户 4其他 */
    private Integer accountType;

    private Long deptId;

    private Long payChannelId;

    private String bankName;

    private String accountNo;

    private String currency;

    private LocalDate openingDate;

    private BigDecimal openingBalance;

    private BigDecimal currentBalance;

    /** 1启用 0停用 */
    private Integer status;

    private String remark;

    private Long createBy;

    private LocalDateTime createTime;

    private Long updateBy;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}
