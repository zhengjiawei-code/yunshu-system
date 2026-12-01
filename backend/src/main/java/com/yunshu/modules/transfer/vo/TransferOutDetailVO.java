package com.yunshu.modules.transfer.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/** 外转修改抽屉回显：批次级承运商 + 逐票明细 */
@Data
public class TransferOutDetailVO {

    private Long carrierId;

    private String carrierName;

    private String carrierContact;

    private String carrierPhone;

    private LocalDateTime transferTime;

    private List<TransferOutItemVO> items;
}
