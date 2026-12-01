package com.yunshu.modules.delivery.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/** 派送签收结果 */
@Data
public class DispatchSignVO {

    private String signName;

    private LocalDateTime signTime;

    private Integer waybillCount;

    private String receiverName;

    private List<String> waybillNos;
}
