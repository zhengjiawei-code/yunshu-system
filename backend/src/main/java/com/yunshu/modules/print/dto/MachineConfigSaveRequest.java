package com.yunshu.modules.print.dto;

import lombok.Data;

import java.util.List;

/** 保存本机打印机；机器标识由后端识别，前端不传。 */
@Data
public class MachineConfigSaveRequest {

    /** 前端 localStorage 中稳定的本机标识；cookie 丢失时用于找回原记录 */
    private String machineKey;

    private String labelPrinter;

    private String receiptPrinter;

    private String manifestPrinter;

    private String fingerprint;

    private String lodopVersion;

    private List<String> printers;
}
