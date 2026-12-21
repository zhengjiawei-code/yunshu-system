package com.yunshu.modules.finance.recon.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/** 公式变更历史行：支持回滚到指定版本（生成新版本，不覆盖）。 */
@Data
@Schema(description = "对账公式变更历史")
public class ReconFormulaHistoryVO {

    private Long id;

    private Long formulaId;

    private Integer version;

    private String formulaName;

    private String expression;

    private String baseVar;

    private String description;

    private Boolean isDefault;

    private Integer status;

    @Schema(description = "1=新增 2=编辑 3=设为默认 4=停用 5=启用 6=回滚 7=删除")
    private Integer changeType;

    private String changeTypeName;

    private String changeByName;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime changeTime;

    private String changeRemark;
}
