package com.yunshu.modules.delivery.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 派送任务明细（修改抽屉回显） */
@Data
public class DispatchItemVO {

    private Long id;

    private Long waybillId;

    private String waybillNo;

    private BigDecimal dispatchFee;

    private BigDecimal dispatchOtherFee;

    private String deliveryRemark;

    private String receiverName;

    private String receiverPhone;

    private String receiverAddress;

    private Integer quantity;

    private BigDecimal weight;

    private BigDecimal volume;

    private Integer itemStatus;

    private String itemStatusText;

    private LocalDateTime signTime;

    private String signName;
}
