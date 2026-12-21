package com.yunshu.modules.finance.recon.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 对账公式变更历史：每次新增/编辑/设默认/启停/回滚/删除均留痕。
 */
@Data
@TableName("sys_recon_formula_history")
public class SysReconFormulaHistory {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long formulaId;

    private Integer version;

    private String formulaName;

    private String expression;

    private String baseVar;

    private String description;

    private Boolean isDefault;

    private Integer status;

    /** 1=新增 2=编辑 3=设为默认 4=停用 5=启用 6=回滚 7=删除 */
    private Integer changeType;

    private Long changeBy;

    private LocalDateTime changeTime;

    private String changeRemark;
}
