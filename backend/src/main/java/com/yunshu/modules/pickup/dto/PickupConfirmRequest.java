package com.yunshu.modules.pickup.dto;

import lombok.Data;

import java.util.List;

/** 确认提货请求：一次可提交同一收货人的多票运单 */
@Data
public class PickupConfirmRequest {

    private List<Long> waybillIds;

    /** 提货人姓名（必填，≤32） */
    private String pickupName;

    /** 提货人身份证号（选填，≤32） */
    private String pickupIdCard;

    /** 提货备注（选填，≤500） */
    private String pickupRemark;
}
