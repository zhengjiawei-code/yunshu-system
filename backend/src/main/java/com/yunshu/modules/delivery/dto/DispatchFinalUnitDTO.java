package com.yunshu.modules.delivery.dto;

import lombok.Data;

/** 运单最后一段配载（末端到车）单元，用于派送费只归属最后一段，避免多段重复计费 */
@Data
public class DispatchFinalUnitDTO {

    private Long waybillId;

    private Long unitId;

    private Long tripId;
}
