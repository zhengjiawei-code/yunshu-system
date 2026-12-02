package com.yunshu.modules.print.vo;

import lombok.Data;

import java.util.Map;

@Data
public class PrintTemplateVO {

    private Long id;

    private String scope;

    private Long ownerUserId;

    private String name;

    private Integer paperWidthMm;

    private String title;

    private Map<String, Boolean> show;

    private Boolean footerShow;

    private String footerText;

    private Boolean isDefault;

    private Integer status;
}
