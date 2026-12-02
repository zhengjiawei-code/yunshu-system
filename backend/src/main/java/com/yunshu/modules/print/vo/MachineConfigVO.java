package com.yunshu.modules.print.vo;

import lombok.Data;

import java.util.List;

/** 页面只拿打印机名和检测状态，不返回 machine_key / 指纹 / 本机编号。 */
@Data
public class MachineConfigVO {

    private String labelPrinter;

    private String receiptPrinter;

    private String manifestPrinter;

    private Boolean detected;

    private List<String> missingPrinters;
}
