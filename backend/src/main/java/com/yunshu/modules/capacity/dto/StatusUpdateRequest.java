package com.yunshu.modules.capacity.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** 启停请求 */
@Data
public class StatusUpdateRequest {

    @NotNull(message = "状态不能为空")
    private Boolean status;
}
