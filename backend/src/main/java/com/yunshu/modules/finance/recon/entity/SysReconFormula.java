package com.yunshu.modules.finance.recon.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 对账公式：formula_type=1 结算公式（内置只读）、2 落货分成公式（可配置）。
 * 对应 V65__recon_formula_tables.sql。
 */
@Data
@TableName("sys_recon_formula")
public class SysReconFormula {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 1=结算公式 2=落货分成公式 */
    private Integer formulaType;

    /** 适用结算方式：1=一票一议 2=按比例；两类公式当前恒为 2 */
    private Integer settleMode;

    private String formulaName;

    /** 白名单表达式 */
    private String expression;

    /** 基数变量：落货分成公式必填（家伟 2026-12-21 定） */
    private String baseVar;

    private String description;

    private Boolean isBuiltin;

    private Boolean isDefault;

    /** 1=启用 0=停用 */
    private Integer status;

    private Integer version;

    private Long deptId;

    private Long createBy;

    private LocalDateTime createTime;

    private Long updateBy;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}
