package com.yunshu.modules.delivery.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** 派送任务详情（抽屉回显） */
@Data
public class DispatchDetailVO {

    private Long id;

    private Integer deliveryType;

    private String deliveryTypeText;

    private String deliveryVehicleType;

    private String vehicleNo;

    private Long vehicleId;

    private String driverName;

    private String driverPhone;

    private Integer taskStatus;

    private String taskStatusText;

    private Integer waybillCount;

    private BigDecimal totalDispatchFee;

    private BigDecimal totalDispatchOtherFee;

    private LocalDateTime dispatchTime;

    private LocalDateTime finishTime;

    private String remark;

    private List<DispatchItemVO> items;
}
