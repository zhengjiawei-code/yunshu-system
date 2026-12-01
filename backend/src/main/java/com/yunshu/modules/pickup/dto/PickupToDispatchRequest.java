package com.yunshu.modules.pickup.dto;

import lombok.Data;

import java.util.List;

/** 自提改送货请求（批量） */
@Data
public class PickupToDispatchRequest {

    private List<Long> waybillIds;

    /** 转换原因（选填，≤200） */
    private String reason;
}
