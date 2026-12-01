package com.yunshu.modules.delivery.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/** 新建/修改派送请求 */
@Data
public class DispatchSaveRequest {

    @NotNull(message = "请选择送货类型")
    @Min(value = 1, message = "送货类型不合法")
    @Max(value = 2, message = "送货类型不合法")
    private Integer deliveryType;

    @NotBlank(message = "请填写送货车型")
    @Size(max = 64, message = "送货车型不能超过64个字符")
    private String deliveryVehicleType;

    @Size(max = 32, message = "配送车辆不能超过32个字符")
    private String vehicleNo;

    /** 车辆档案ID：选择档案时传，手填车牌为空；不校验车辆类型 */
    private Long vehicleId;

    @Size(max = 32, message = "配送司机不能超过32个字符")
    private String driverName;

    @Size(max = 20, message = "司机电话不能超过20个字符")
    private String driverPhone;

    @NotEmpty(message = "请至少选择一个运单")
    @Valid
    private List<DispatchItemRequest> items;
}
