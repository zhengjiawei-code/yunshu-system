package com.yunshu.modules.finance.recon.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** 启用/停用公式：停用后不可被新机构引用，已引用机构发起对账时阻断提示重配。 */
@Data
@Schema(description = "对账公式启停请求")
public class ReconFormulaStatusRequest {

    @NotNull(message = "请选择状态")
    @Min(value = 0, message = "状态只能是 0 停用 1 启用")
    @Max(value = 1, message = "状态只能是 0 停用 1 启用")
    @Schema(description = "1=启用 0=停用")
    private Integer status;
}
