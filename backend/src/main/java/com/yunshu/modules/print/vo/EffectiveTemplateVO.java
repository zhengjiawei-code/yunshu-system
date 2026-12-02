package com.yunshu.modules.print.vo;

import lombok.Data;

@Data
public class EffectiveTemplateVO {

    private PrintTemplateVO template;

    /** PERSONAL / GLOBAL / BUILTIN */
    private String source;
}
