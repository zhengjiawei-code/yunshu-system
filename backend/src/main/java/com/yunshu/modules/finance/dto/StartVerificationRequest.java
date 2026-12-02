package com.yunshu.modules.finance.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/** 发起核销请求：一张账单承载 N 张单据、M 条费用明细（单批上限 100 张单据） */
@Data
public class StartVerificationRequest {

    private String tab;

    private String summary;

    /** 净额 > 0 时必填；净额 = 0 可不填 */
    private Long payChannelId;

    private String counterpartyName;

    private String counterpartyPhone;

    /** 1付款人 2收款人 */
    private Integer counterpartyRole;

    private String agentName;

    private List<Item> items;

    @Data
    public static class Item {
        /** 1运单 2车次 3子车次 */
        private Integer sourceType;
        private Long sourceId;
        private String sourceNo;
        private Long tripDestId;
        private Long destDeptId;
        private String destDeptName;
        private Long customerId;
        private String customerName;
        private Integer sourceStatus;
        private String sourceStatusName;
        private String feeCode;
        private BigDecimal feeAmount;
        private BigDecimal actualAmount;
        /** 1加项 2减项 */
        private Integer sign;
    }
}
