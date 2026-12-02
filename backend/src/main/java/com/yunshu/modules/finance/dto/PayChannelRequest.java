package com.yunshu.modules.finance.dto;

import lombok.Data;

/** 收支方式新增/编辑 */
@Data
public class PayChannelRequest {

    /** 1微信 2支付宝 3银行卡 4其他 5现金 */
    private Integer channelType;

    private String channelName;

    /** 1仅收款 2仅付款 3收付款 */
    private Integer usageType;

    private String accountName;

    private String bankName;

    private String accountNo;

    private String remark;
}
