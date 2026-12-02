package com.yunshu.modules.customer.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class SalespersonSaveRequest {

    @NotBlank(message = "请输入业务员姓名")
    @Size(max = 50, message = "业务员姓名不能超过 50 个字符")
    private String salespersonName;

    @Size(max = 20, message = "业务员电话不能超过 20 个字符")
    private String phone;

    private Long deptId;

    private Integer status;

    @Size(max = 500, message = "备注不能超过 500 个字符")
    private String remark;
}
