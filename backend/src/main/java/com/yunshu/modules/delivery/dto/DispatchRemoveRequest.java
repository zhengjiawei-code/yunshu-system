package com.yunshu.modules.delivery.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/** 取消派送：把勾选运单移出派送任务 */
@Data
public class DispatchRemoveRequest {

    @NotEmpty(message = "请至少选择一条运单")
    private List<Long> waybillIds;

    @Size(max = 500, message = "取消原因不能超过500个字符")
    private String reason;
}
