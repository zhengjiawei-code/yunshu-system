package com.yunshu.modules.finance.recon.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/** 财务配置「对账公式」整页数据：结算公式只读展示 + 落货分成公式列表 + 变量字典。 */
@Data
@Schema(description = "对账公式配置")
public class ReconFormulaCatalogVO {

    @Schema(description = "结算公式（系统内置，只读）")
    private ReconFormulaVO settleFormula;

    @Schema(description = "落货分成公式列表，默认公式排第一")
    private List<ReconFormulaVO> shareFormulas;

    @Schema(description = "变量字典")
    private List<ReconFormulaVariableVO> variables;
}
