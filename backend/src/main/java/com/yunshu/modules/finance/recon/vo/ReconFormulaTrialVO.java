package com.yunshu.modules.finance.recon.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/** 公式试算结果：不落库，逐项回填变量值并给出计算结果。 */
@Data
@Schema(description = "对账公式试算结果")
public class ReconFormulaTrialVO {

    @Schema(description = "1=结算公式 2=落货分成公式")
    private Integer formulaType;

    private String expression;

    @Schema(description = "基数变量（仅落货分成公式）")
    private String baseVar;

    @Schema(description = "本次试算使用的结算比例(%)")
    private BigDecimal ratio;

    @Schema(description = "计算结果：落货分成为该票分成；结算公式为整单净额")
    private BigDecimal result;

    private Long waybillId;

    private String waybillNo;

    @Schema(description = "变量逐项取值")
    private List<Line> variables;

    @Data
    @Schema(description = "变量取值")
    public static class Line {
        private String token;
        private String label;
        private BigDecimal value;
    }
}
