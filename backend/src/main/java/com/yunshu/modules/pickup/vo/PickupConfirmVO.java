package com.yunshu.modules.pickup.vo;

import lombok.Data;

import java.time.LocalDateTime;

/** 确认提货结果 */
@Data
public class PickupConfirmVO {

    private Long recordId;

    private LocalDateTime pickupTime;

    private int waybillCount;

    private String receiverName;
}
