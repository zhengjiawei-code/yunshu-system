package com.yunshu.modules.delivery.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/** 派送签收（批量，同一收货人、同一派送任务） */
@Data
public class DispatchSignRequest {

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
