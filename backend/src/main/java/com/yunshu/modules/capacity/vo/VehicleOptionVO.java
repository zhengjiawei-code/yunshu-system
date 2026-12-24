package com.yunshu.modules.capacity.vo;

import lombok.Data;

import java.math.BigDecimal;

/** 车辆下拉项：干线配载、货物派送共用 */
@Data
public class VehicleOptionVO {

    private Long id;

    private String plateNo;

    private Integer vehicleCategory;

    private Long modelId;

    private String modelName;

    private String vehicleType;

    private BigDecimal vehicleLoad;

    private BigDecimal vehicleVolume;

    /** 默认司机（车次选车时自动带出） */
    private Long driverId;

    private String driverName;

    private String driverPhone;
}
