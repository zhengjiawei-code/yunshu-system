package com.yunshu.modules.transfer.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 外转详情逐票明细（修改/签收回显） */
@Data
public class TransferOutItemVO {

    private Long recordId;

    private Long waybillId;

    private String waybillNo;

    private BigDecimal transferFee;

    private BigDecimal transferDeliveryFee;

    private String transferNo;

    private String transferRemark;

    private String receiverName;

    private String receiverPhone;

    private String receiverAddress;

    private String goodsName;

    private Integer quantity;

    private BigDecimal weight;

    private BigDecimal volume;

    /** 运单送货方式：1 送货 / 2 自提 / 3 大车直送 */
    private Integer deliveryMethod;

    private Integer recordStatus;

    private String recordStatusText;

    private LocalDateTime transferTime;

    private String signName;

    private LocalDateTime signTime;
}
