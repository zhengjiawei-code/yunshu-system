package com.yunshu.modules.signature.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/** 运单签收结果 */
@Data
public class SignatureSignVO {

    private String signName;

    private LocalDateTime signTime;

    private int waybillCount;

    private String receiverName;

    private List<String> waybillNos;
}
