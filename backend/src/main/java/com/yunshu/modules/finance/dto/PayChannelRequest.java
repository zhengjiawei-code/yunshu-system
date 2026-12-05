package com.yunshu.modules.finance.dto;

import lombok.Data;

import java.util.List;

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

    /** 使用范围：1全部机构 2本机构 3本机构及下级 4指定机构；范围表上线后接入持久化 */
    private Integer scopeType;

    /** 指定机构明细，仅 scopeType=4 时有效 */
    private List<Long> scopeDeptIds;
}
