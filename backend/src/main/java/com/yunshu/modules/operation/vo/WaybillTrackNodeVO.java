package com.yunshu.modules.operation.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** 轨迹节点：同名多段节点只返回一条，segments 内按段展开 */
@Data
public class WaybillTrackNodeVO {

    /** FILE/LOAD/DEPART/ARRIVE/UNLOAD/DISPATCH/TRANSFER/SIGN */
    private String code;

    private String name;

    /** 最新一段的时间，用于排序与轴显示 */
    private LocalDateTime time;

    /** 最新一段的操作人 */
    private String operatorName;

    private Boolean voided = Boolean.FALSE;

    private String voidReason;

    private List<WaybillTrackSegmentVO> segments = new ArrayList<>();
}
