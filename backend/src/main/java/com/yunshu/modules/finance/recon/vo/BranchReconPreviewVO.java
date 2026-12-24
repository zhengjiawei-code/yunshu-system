package com.yunshu.modules.finance.recon.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 发起对账试算结果：与正式发起共用同一段计算代码（README §3.8）。
 * 入参是「子车次 + 勾选集合」，出参是逐票逐项金额 + 车次汇总 + 账单合计。
 */
@Data
public class BranchReconPreviewVO {

    private Long destDeptId;

    private String destDeptName;

    /** 结算方式：1一票一议 2按比例 */
    private Integer settleMode;

    private BigDecimal settleRatio;

    private Long settleFormulaId;

    private String settleFormulaName;

    private Integer settleFormulaVer;

    private String settleExpression;

    private Long landingShareFormulaId;

    private String landingShareFormulaName;

    private Integer landingShareFormulaVer;

    private String landingShareExpression;

    /** 对账区间（到车时间 min~max） */
    private LocalDate periodStart;

    private LocalDate periodEnd;

    /** 分摊规则快照 */
    private Integer allocRule;

    private String allocRuleName;

    private List<BranchReconTripRowVO> trips = new ArrayList<>();

    private List<BranchReconWaybillRowVO> waybills = new ArrayList<>();

    /** 汇总：应收 / 落货分成 / 到站分摊 / 派送+外转 / 应付 / 净额 */
    private Map<String, BigDecimal> totals = new LinkedHashMap<>();

    private Integer checkedWaybillCount;

    private Integer checkedItemCount;

    /** 1收款（网点应交公司） 2付款（公司应付网点） 3免收付 */
    private Integer payDirection;

    /** 默认摘要：{yyyy年M月} {运达网点}对账 */
    private String defaultSummary;

    private List<String> warnings = new ArrayList<>();

    /** 被排除的明细（取消勾选），落账单 excluded_summary */
    private List<Excluded> excluded = new ArrayList<>();

    @Data
    public static class Excluded {
        private String waybillNo;
        private String feeCode;
        private String feeName;
        private BigDecimal amount;
    }
}
