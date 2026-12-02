package com.yunshu.modules.operation.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** 轨迹分段：同一节点在多段运输中的一段；开单揽收等单段节点 leg 为空 */
@Data
public class WaybillTrackSegmentVO {

    /** 运输段序号，从 1 开始；非运输节点为空 */
    private Integer leg;

    private LocalDateTime time;

    private String operatorName;

    private List<WaybillTrackFieldVO> fields = new ArrayList<>();

    private String remark;
}
