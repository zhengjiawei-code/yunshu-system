package com.yunshu.modules.finance.recon.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** 回滚到指定历史版本：以快照为入参走保存，生成新版本，不覆盖历史。 */
@Data
@Schema(description = "对账公式回滚请求")
public class ReconFormulaRollbackRequest {

    @NotNull(message = "请选择要回滚的版本")
    @Min(value = 1, message = "版本号必须大于 0")
    @Schema(description = "目标历史版本号")
    private Integer targetVersion;

    @Schema(description = "当前版本号（乐观锁，建议携带）")
    private Integer version;
}
