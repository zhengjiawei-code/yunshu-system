package com.yunshu.modules.capacity.vo;

import lombok.Data;

import java.math.BigDecimal;

/** 车型下拉项 */
@Data
public class VehicleModelOptionVO {

    private Long id;

    private String modelName;

    private BigDecimal lengthM;
}
