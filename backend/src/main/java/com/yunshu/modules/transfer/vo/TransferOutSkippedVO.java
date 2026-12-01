package com.yunshu.modules.transfer.vo;

import lombok.Data;

/** 批量转出跳过的运单（已有有效外转记录，不覆盖） */
@Data
public class TransferOutSkippedVO {

    private Long waybillId;

    private String waybillNo;

    private String reason;
}
