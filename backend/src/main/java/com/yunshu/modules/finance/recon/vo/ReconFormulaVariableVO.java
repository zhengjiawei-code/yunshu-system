package com.yunshu.modules.finance.recon.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/** 公式变量字典项：前端点击插入到表达式，同时展示取数来源。 */
@Data
@Schema(description = "对账公式变量")
public class ReconFormulaVariableVO {

    private String token;

    private String label;

    @Schema(description = "展示编码：费用项为 fee_code（如 FEE0012 / RCP01），运单字段为 token 本身")
    private String code;

    @Schema(description = "统一展示名：名称(编码)，如 到站付运输费(FEE0012)")
    private String display;

    @Schema(description = "1=仅结算公式 2=仅落货分成公式 3=共用")
    private Integer scope;

    @Schema(description = "是否金额类：可作为落货分成公式的基数变量")
    private Boolean amount;

    @Schema(description = "取数来源说明")
    private String source;
}
