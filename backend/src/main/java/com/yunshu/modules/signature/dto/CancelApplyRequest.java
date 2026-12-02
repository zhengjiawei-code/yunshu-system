package com.yunshu.modules.signature.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/** 申请取消签收（批量） */
@Data
public class CancelApplyRequest {

    @NotEmpty(message = "请至少选择一条运单")
    private List<Long> waybillIds;

    @NotBlank(message = "取消原因不能为空")
    @Size(max = 500, message = "取消原因不能超过500个字符")
    private String applyReason;
}
