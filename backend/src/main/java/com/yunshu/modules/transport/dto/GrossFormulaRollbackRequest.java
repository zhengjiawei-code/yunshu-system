package com.yunshu.modules.transport.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** 毛利公式版本回滚：以历史版本快照生成新版本，历史保留。 */
@Data
public class GrossFormulaRollbackRequest {

    /** 当前版本，用于乐观锁 */
    @NotNull(message = "当前版本不能为空")
    private Integer version;

    /** 目标历史版本 */
    @NotNull(message = "目标版本不能为空")
    private Integer targetVersion;
}
