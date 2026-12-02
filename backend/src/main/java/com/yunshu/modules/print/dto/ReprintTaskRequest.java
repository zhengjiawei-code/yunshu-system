package com.yunshu.modules.print.dto;

import lombok.Data;

import java.util.List;

/** 批量补打任务请求。labelCopies 为手动输入的每票份数，不与件数联动。 */
@Data
public class ReprintTaskRequest {

    private List<Long> waybillIds;

    private List<String> types;

    private Integer labelCopies;

    private Integer receiptCopies;

    private Long templateId;

    /** 前端 localStorage 中稳定的本机标识，与打印机设置页共用 */
    private String machineKey;

    private String fingerprint;

    private String lodopVersion;
}
