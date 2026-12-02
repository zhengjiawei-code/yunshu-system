package com.yunshu.modules.print.dto;

import lombok.Data;

import java.util.List;

/** 保存本机打印机；机器标识由后端识别，前端不传。 */
@Data
public class MachineConfigSaveRequest {

    private String labelPrinter;

    private String receiptPrinter;

    private String manifestPrinter;

    private String fingerprint;

    private String lodopVersion;

    private List<String> printers;
}
