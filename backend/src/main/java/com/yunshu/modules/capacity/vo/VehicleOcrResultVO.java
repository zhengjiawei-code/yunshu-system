package com.yunshu.modules.capacity.vo;

import lombok.Data;

/** OCR 占位结果：本期固定未配置 */
@Data
public class VehicleOcrResultVO {

    private Long fileId;

    private Integer status;

    private String message;

    private String number;
}
