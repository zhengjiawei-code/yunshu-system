package com.yunshu.modules.pickup.dto;

import lombok.Data;

import java.time.LocalDateTime;

/** 运单到站时间（按运单聚合最近一段车次目的网点的实际到站时间） */
@Data
public class PickupArrivalDTO {

    private Long waybillId;

    private LocalDateTime arriveTime;
}
