package com.yunshu.modules.signature.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/** 运单签收（批量，按状态分流到提货/派送/外转三套签收） */
@Data
public class SignatureSignRequest {

    @NotEmpty(message = "请至少选择一条运单")
    private List<Long> waybillIds;

    @NotBlank(message = "请输入签收人姓名")
    @Size(max = 32, message = "签收人姓名不能超过32个字符")
    private String signName;

    @Size(max = 32, message = "身份证号不能超过32个字符")
    private String signIdCard;

    @Size(max = 500, message = "签收备注不能超过500个字符")
    private String signRemark;
}
