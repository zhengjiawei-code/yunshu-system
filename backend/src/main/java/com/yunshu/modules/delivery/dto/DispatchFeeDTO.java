package com.yunshu.modules.delivery.dto;

import lombok.Data;

import java.math.BigDecimal;

/** 运单派送费：从派送明细按运单聚合（毛利/费用统计取数用） */
@Data
public class DispatchFeeDTO {

    private Long waybillId;

    private BigDecimal dispatchFee;

    private BigDecimal dispatchOtherFee;
}
