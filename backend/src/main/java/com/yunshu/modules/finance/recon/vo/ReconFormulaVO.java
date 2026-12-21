package com.yunshu.modules.finance.recon.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/** 对账公式行：结算公式（type=1）与落货分成公式（type=2）共用。 */
@Data
@Schema(description = "对账公式")
public class ReconFormulaVO {

    private Long id;

    @Schema(description = "1=结算公式 2=落货分成公式")
    private Integer formulaType;

    @Schema(description = "适用结算方式：1=一票一议 2=按比例")
    private Integer settleMode;

    private String formulaName;

    private String expression;

    @Schema(description = "基数变量：落货分成公式必填")
    private String baseVar;

    private String description;

    @Schema(description = "是否系统内置：内置公式只读，禁止编辑/停用/删除")
    private Boolean isBuiltin;

    @Schema(description = "是否默认：同 formula_type 全公司唯一")
    private Boolean isDefault;

    @Schema(description = "1=启用 0=停用")
    private Integer status;

    private Integer version;

    @Schema(description = "当前登录人是否可编辑该行：内置公式恒为 false")
    private Boolean editable;

    @Schema(description = "被多少个网点引用（sys_dept.landing_share_formula_id）")
    private Long referencedDeptCount;

    @Schema(description = "依赖该默认公式的按比例网点数（留空跟随默认的也算）；非默认公式为 null")
    private Long dependentDeptCount;

    private String createByName;

    private String updateByName;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime updateTime;
}
