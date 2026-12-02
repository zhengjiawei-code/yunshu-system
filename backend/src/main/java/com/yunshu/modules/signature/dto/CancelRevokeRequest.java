package com.yunshu.modules.signature.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** 撤销待审批的取消签收申请 */
@Data
public class CancelRevokeRequest {

    @NotNull(message = "请选择申请单")
    private Long applyId;
}
