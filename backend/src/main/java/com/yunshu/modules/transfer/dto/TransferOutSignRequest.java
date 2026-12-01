package com.yunshu.modules.transfer.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/** 外转签收（批量，同一收货人） */
@Data
public class TransferOutSignRequest {

    @NotEmpty(message = "请至少选择一条运单")
    private List<Long> waybillIds;

    @NotBlank(message = "请输入签收人姓名")
    @Size(max = 32, message = "签收人姓名不能超过32个字符")
    private String signName;

    @Size(max = 32, message = "身份证号不能超过32个字符")
    private String signIdCard;

    @Size(max = 500, message = "签收备注不能超过500个字符")
    private String signRemark;

    /** 签收时间，yyyy-MM-dd HH:mm:ss；为空取当前时间 */
    private String signTime;
}
