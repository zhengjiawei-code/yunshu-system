package com.yunshu.modules.operation.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** 单个运单的跟踪信息：母单或子单一行 */
@Data
public class WaybillTrackWaybillVO {

    private Long id;

    private String waybillNo;

    private String parentNo;

    /** 0=母单 1=子单 */
    private Integer isChild;

    private Integer childSeq;

    /** 展示用标签：母单/子单 */
    private String tag;

    private Integer quantity;

    private BigDecimal weight;

    private BigDecimal volume;

    private Integer status;

    private String statusText;

    private String currentHubName;

    private Integer loadStatus;

    /** 1=送货 2=自提 3=大车直送 */
    private Integer deliveryMethod;

    /** 已发生的运输段数 */
    private Integer legCount;

    private Integer signedQuantity;

    private List<WaybillTrackNodeVO> nodes = new ArrayList<>();

    private LocalDateTime lastUpdateTime;
}
