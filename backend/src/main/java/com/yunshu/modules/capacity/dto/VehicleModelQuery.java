package com.yunshu.modules.capacity.dto;

import lombok.Data;

/** 车型列表查询 */
@Data
public class VehicleModelQuery {

    private String keyword;

    private Integer usageScope;

    private Boolean status;

    private String sortBy;

    private String sortOrder;

    private Integer pageNum;

    private Integer pageSize;
}
