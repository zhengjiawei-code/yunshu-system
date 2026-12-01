package com.yunshu.modules.capacity.vo;

import lombok.Data;

import java.time.LocalDateTime;

/** 证件文件信息 */
@Data
public class VehicleFileVO {

    private Long id;

    private String docType;

    private String side;

    private String originalName;

    private String contentType;

    private Long fileSize;

    private Integer ocrStatus;

    private LocalDateTime createTime;
}
