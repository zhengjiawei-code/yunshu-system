package com.yunshu.modules.delivery.vo;

import lombok.Data;

import java.math.BigDecimal;

/** 新建/修改/取消派送结果 */
@Data
public class DispatchSaveVO {

    private Long dispatchId;

    private Integer waybillCount;

    private BigDecimal totalDispatchFee;

    private BigDecimal totalDispatchOtherFee;

    private Integer taskStatus;
}
