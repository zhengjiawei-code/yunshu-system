package com.yunshu.modules.capacity.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/** 车型新增/编辑请求 */
@Data
public class VehicleModelSaveRequest {

    @NotBlank(message = "车型名称不能为空")
    @Size(max = 20, message = "车型名称不能超过20个字符")
    private String modelName;

    @NotNull(message = "车长不能为空")
    @DecimalMin(value = "0.1", message = "车长需在 0.1-99.9 米之间")
    @DecimalMax(value = "99.9", message = "车长需在 0.1-99.9 米之间")
    private BigDecimal lengthM;

    @NotNull(message = "请选择使用范围")
    @Min(value = 1, message = "使用范围不合法")
    @Max(value = 4, message = "使用范围不合法")
    private Integer usageScope;

    /** 使用范围=4 时必填 */
    private List<Long> scopeDeptIds;

    private Integer sortOrder;

    private Boolean status;

    @Size(max = 500, message = "备注不能超过500个字符")
    private String remark;
}
