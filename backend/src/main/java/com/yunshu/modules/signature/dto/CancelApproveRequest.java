package com.yunshu.modules.signature.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/** 取消签收审批：1=通过 2=驳回 */
@Data
public class CancelApproveRequest {

    @NotEmpty(message = "请至少选择一条申请单")
    private List<Long> applyIds;

    @NotNull(message = "请选择审批结论")
    private Integer approveResult;

    @Size(max = 500, message = "审批意见不能超过500个字符")
    private String approveRemark;
}
