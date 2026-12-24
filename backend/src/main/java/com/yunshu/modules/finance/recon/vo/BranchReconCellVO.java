package com.yunshu.modules.finance.recon.vo;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 费用明细单元格：一个「运单 × 费用项」。
 * 金额只读；amount = 可对账额（原额 − 已占用），分摊项另带分摊基数快照。
 */
@Data
public class BranchReconCellVO {

    private String feeCode;

    private String feeName;

    /** 1加（应收） 2减（应付） */
    private Integer sign;

    /** 原额：到站三项=子车次原额按规则分摊到本票；RCP01=发车快照；其它=运单事实 */
    private BigDecimal original;

    /** 已被占用（核销中/已核销/已对账） */
    private BigDecimal occupied;

    /** 可对账额 = 原额 − 已占用（下限 0） */
    private BigDecimal amount;

    /** 计算项比例快照（仅 RCP01） */
    private BigDecimal calcRatio;

    /** 分摊规则（仅到站三项） */
    private Integer allocRule;

    private Long allocSourceId;

    private BigDecimal allocSourceTotal;

    private BigDecimal allocBase;

    private BigDecimal allocBaseTotal;

    private BigDecimal allocRatio;

    /** 落货分成状态：1已算 0未算 2失败 3失效；仅 RCP01 有值 */
    private Integer landingShareStatus;
}
