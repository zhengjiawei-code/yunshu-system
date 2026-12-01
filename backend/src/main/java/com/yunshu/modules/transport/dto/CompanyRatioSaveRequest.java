package com.yunshu.modules.transport.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/** 保存公司级重泡比：单公司或总部批量；分公司只能改本公司（服务端校验）。 */
@Data
public class CompanyRatioSaveRequest {

    @NotNull(message = "公司ID不能为空")
    private Long companyDeptId;

    @NotNull(message = "公司重泡比不能为空")
    @DecimalMin(value = "0", inclusive = false, message = "公司重泡比必须大于0")
    private BigDecimal volumeWeightRatio;

    /** 总部批量保存用 */
    @Data
    public static class Batch {
        @NotEmpty(message = "请至少提交一个公司")
        private List<CompanyRatioSaveRequest> rows;
    }
}
