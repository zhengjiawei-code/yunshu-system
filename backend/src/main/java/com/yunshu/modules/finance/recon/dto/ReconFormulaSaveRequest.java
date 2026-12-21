package com.yunshu.modules.finance.recon.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 新增/编辑落货分成公式（formula_type=2）。结算公式为内置只读，不接受保存。
 * version 为乐观锁：编辑时必须携带当前版本，不一致返回 409。
 */
@Data
@Schema(description = "对账公式保存请求")
public class ReconFormulaSaveRequest {

    @NotBlank(message = "请输入公式名称")
    @Size(max = 64, message = "公式名称不能超过 64 个字符")
    @Schema(description = "公式名称，同类型内唯一")
    private String formulaName;

    @NotBlank(message = "请输入公式表达式")
    @Size(max = 1000, message = "公式表达式不能超过 1000 个字符")
    @Schema(description = "表达式：变量 + 四则运算 + 括号 + ROUND/MAX/MIN/ABS")
    private String expression;

    @NotBlank(message = "请选择基数变量")
    @Size(max = 32, message = "基数变量不能超过 32 个字符")
    @Schema(description = "基数变量（金额类 token），用于明细 calc_base 与「基数×比例」展示")
    private String baseVar;

    @Size(max = 500, message = "说明不能超过 500 个字符")
    @Schema(description = "业务说明：口径来源、生效范围、调整原因")
    private String description;

    @Schema(description = "是否设为默认：同 formula_type 全公司唯一")
    private Boolean isDefault;

    @Schema(description = "当前版本号（编辑时必传，新增不传）")
    private Integer version;
}
