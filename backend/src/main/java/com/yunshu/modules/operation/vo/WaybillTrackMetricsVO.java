package com.yunshu.modules.operation.vo;

import lombok.Data;

import java.math.BigDecimal;

/** 运单跟踪汇总指标：总量取母单开单量，多段运输不重复计件 */
@Data
public class WaybillTrackMetricsVO {

    private Integer totalQuantity;

    private BigDecimal totalWeight;

    private BigDecimal totalVolume;

    private Integer loadedQuantity;

    private BigDecimal loadedWeight;

    private BigDecimal loadedVolume;

    private Integer unallocatedQuantity;

    private BigDecimal unallocatedWeight;

    private BigDecimal unallocatedVolume;

    private Integer signedQuantity;

    private BigDecimal signedWeight;

    private BigDecimal signedVolume;

    private Integer undeliveredQuantity;

    private BigDecimal undeliveredWeight;

    private BigDecimal undeliveredVolume;
}
