package com.yunshu.modules.print.dto;

import lombok.Data;

/** 全局打印配置保存请求。 */
@Data
public class PrintConfigSaveRequest {

    private Integer labelWidthMm;

    private Integer labelHeightMm;

    private String labelOrientation;

    private Integer labelMaxCopies;

    private String companyName;

    private String hotline;

    private String logoUrl;

    private String manifestPaper;

    private String manifestOrientation;
}
