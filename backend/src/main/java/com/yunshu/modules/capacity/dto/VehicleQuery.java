package com.yunshu.modules.capacity.dto;

import lombok.Data;

/** 车辆列表查询 */
@Data
public class VehicleQuery {

    private String keyword;

    private Integer vehicleCategory;

    private Boolean status;

    private Integer fleetOwnership;

    private Integer usageScope;

    private Long deptId;

    private String sortBy;

    private String sortOrder;

    private Integer pageNum;

    private Integer pageSize;
}
