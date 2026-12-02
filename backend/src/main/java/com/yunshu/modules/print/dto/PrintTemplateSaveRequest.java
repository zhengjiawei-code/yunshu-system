package com.yunshu.modules.print.dto;

import lombok.Data;

import java.util.Map;

/** 小票模版保存请求。scope=GLOBAL 仅管理员可用；PERSONAL 作用于当前用户。 */
@Data
public class PrintTemplateSaveRequest {

    private String scope;

    private String name;

    private Integer paperWidthMm;

    private String title;

    private Map<String, Boolean> show;

    private Boolean footerShow;

    private String footerText;

    private Boolean isDefault;

    private Integer status;
}
