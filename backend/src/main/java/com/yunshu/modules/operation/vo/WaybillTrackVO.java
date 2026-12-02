package com.yunshu.modules.operation.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** 运单跟踪 Tab：一次返回母单/子单分组、汇总指标与分票时间轴 */
@Data
public class WaybillTrackVO {

    private Long parentId;

    private String parentNo;

    /** 当前打开的运单（母单或子单） */
    private Long currentWaybillId;

    /** 默认选中：母单页取第一个有轨迹的子单，子单页取自身 */
    private Long defaultWaybillId;

    private WaybillTrackMetricsVO metrics;

    private List<WaybillTrackWaybillVO> waybills = new ArrayList<>();

    private LocalDateTime lastUpdateTime;
}
