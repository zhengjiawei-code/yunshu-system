package com.yunshu.modules.signature.vo;

import com.yunshu.modules.operation.entity.BizWaybill;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 签收列表行：运单字段 + 最新取消申请派生字段。
 * signName/signTime 来自 biz_waybill 真实列；审批字段取最新一条未撤销申请。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class SignatureWaybillVO extends BizWaybill {

    private Integer approveStatus;

    private String approveText;

    private String approveTip;

    private Integer beforeStatus;

    private String beforeStatusText;
}
