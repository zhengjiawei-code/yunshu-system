package com.yunshu.modules.finance.recon.dto;

import lombok.Data;
import lombok.EqualsAndHashCode;

/** 发起网点对账：勾选矩阵 + 表头字段（口径对齐核销发起页，README §6.2） */
@Data
@EqualsAndHashCode(callSuper = true)
public class BranchReconStartRequest extends BranchReconPreviewRequest {

    /** 摘要：必填，默认 {yyyy年M月} {运达网点}对账 */
    private String summary;

    private String agentName;

    private String counterpartyPhone;

    /** 经办人电话（落 counterparty_phone） */
    private String contactPhone;

    /** 净额≠0 必填 */
    private Long payChannelId;
}
