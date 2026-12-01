package com.yunshu.modules.delivery.dto;

import lombok.Data;

import java.time.LocalDateTime;

/** 派送列表辅助查询：运单当前所属派送任务与明细快照 */
@Data
public class DispatchInfoDTO {

    private Long waybillId;

    private Long dispatchId;

    private Integer taskStatus;

    private String vehicleNo;

    private String driverName;

    private String driverPhone;

    private Integer itemStatus;

    /** 派送费：派送明细唯一落点（FEE0022 取数来源） */
    private java.math.BigDecimal dispatchFee;

    /** 派送其他费：派送明细唯一落点（FEE0026 取数来源） */
    private java.math.BigDecimal dispatchOtherFee;

    private String signName;

    private LocalDateTime signTime;
}
