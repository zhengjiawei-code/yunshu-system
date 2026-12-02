package com.yunshu.modules.finance.dto;

import lombok.Data;

/** 账单动作请求：审核（result=1通过 2驳回）、取消审核/结算/撤销均要求原因 */
@Data
public class BillActionRequest {

    /** 1审核通过 2驳回 */
    private Integer result;

    private String remark;

    private String reason;
}
