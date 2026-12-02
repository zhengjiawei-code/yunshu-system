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

    private String fingerprint;

    private String lodopVersion;
}
