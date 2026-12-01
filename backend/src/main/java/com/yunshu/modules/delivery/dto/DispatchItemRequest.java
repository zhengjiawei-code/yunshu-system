package com.yunshu.modules.delivery.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

/** 单条运单的派送登记（新建/修改共用） */
@Data
public class DispatchItemRequest {

    @NotNull(message = "运单ID不能为空")
    private Long waybillId;

    @NotNull(message = "派送费不能为空")
    @DecimalMin(value = "0", message = "派送费不能为负数")
    private BigDecimal dispatchFee;

    /** 派送其他费：选填，默认 0；落 biz_waybill_fee FEE0026 */
    @DecimalMin(value = "0", message = "派送其他费不能为负数")
    private BigDecimal dispatchOtherFee;

    @Size(max = 200, message = "送货备注不能超过200个字符")
    private String deliveryRemark;
}
