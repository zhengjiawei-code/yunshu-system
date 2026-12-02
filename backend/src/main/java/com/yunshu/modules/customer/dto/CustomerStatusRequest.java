package com.yunshu.modules.customer.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class CustomerStatusRequest {

    @NotNull(message = "请选择状态")
    private Integer status;
}
