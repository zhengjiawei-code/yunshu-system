package com.yunshu.modules.delivery.dto;

import lombok.Data;

import java.time.LocalDateTime;

/** 派送列表「到站时间」辅助查询结果 */
@Data
public class DispatchArrivalDTO {

    private Long waybillId;

    private LocalDateTime arriveTime;
}
