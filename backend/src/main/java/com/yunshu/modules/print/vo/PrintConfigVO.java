package com.yunshu.modules.print.vo;

import lombok.Data;

@Data
public class PrintConfigVO {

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
