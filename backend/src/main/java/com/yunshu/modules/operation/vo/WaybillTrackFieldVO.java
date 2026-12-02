package com.yunshu.modules.operation.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 轨迹节点字段：label/value 顺序由服务端固定，mono 控制前端等宽字体 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class WaybillTrackFieldVO {

    private String label;

    private String value;

    private Boolean mono;
}
