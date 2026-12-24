package com.yunshu.modules.finance.recon.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.Map;

/**
 * 公式试算（不落库）：允许草稿表达式，也允许用已保存公式 + 真实运单。
 * 未传的变量按 0 参与求值，便于前端边录入边预览。
 */
@Data
@Schema(description = "对账公式试算请求")
public class ReconFormulaTrialRequest {

    @Schema(description = "公式类型：1=结算公式 2=落货分成公式；默认按 2 处理")
    private Integer formulaType;

    @Schema(description = "已保存公式ID：传了就不必再传 expression")
    private Long formulaId;

    @Schema(description = "草稿表达式：优先于 formulaId")
    private String expression;

    @Schema(description = "结算比例(%)：输入 20 表示 20%，落货分成公式里的 RATIO 取 0.2")
    private BigDecimal ratio;

    @Schema(description = "样例运单ID：落货分成试算按该票金额字段取数")
    private Long waybillId;

    @Schema(description = "手工指定的变量值，优先级最高")
    private Map<String, BigDecimal> variables;
}
