package com.yunshu.modules.transfer.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

/** 外转逐票费用明细（新建/修改） */
@Data
public class TransferOutItemRequest {

    @NotNull(message = "运单不能为空")
    private Long waybillId;

    @NotNull(message = "外转费不能为空")
    @DecimalMin(value = "0.00", message = "外转费不能为负数")
    private BigDecimal transferFee;

    /** 外转送货费：运单送货方式=1 时必填且 >0；自提/大车直送强制 0 */
    private BigDecimal transferDeliveryFee;

    @Size(max = 32, message = "外转单号不能超过32个字符")
    private String transferNo;

    @Size(max = 200, message = "外转备注不能超过200个字符")
    private String transferRemark;
}
