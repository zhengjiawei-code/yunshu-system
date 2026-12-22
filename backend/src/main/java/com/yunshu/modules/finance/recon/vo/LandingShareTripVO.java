package com.yunshu.modules.finance.recon.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 车次落货分成结果（发车/重算/补算共用出参）。
 * 逐配载单元一行，amount 为该票在该车次的分成；total 为本次车次合计。
 */
@Data
public class LandingShareTripVO {

    private Long tripId;

    private String tripNo;

    private Integer tripStatus;

    /** 配载单元数 */
    private Integer unitCount;

    /** 已计算（status=1）的配载单元数 */
    private Integer calculatedCount;

    /** 计算失败（status=2）的配载单元数，>0 时需看 items 的 message */
    private Integer failedCount;

    /** 本次车次落货分成合计（=Σ已计算行的 amount） */
    private BigDecimal totalShare;

    /** 是否已有网点对账账单（有则不允许重算/取消发车） */
    private Boolean reconBilled;

    private List<Item> items = new ArrayList<>();

    @Data
    public static class Item {

        private Long unitId;

        private Long waybillId;

        private String waybillNo;

        /** 到货网点（分成归属机构） */
        private Long destDeptId;

        private String destDeptName;

        /** 结算方式：0未配置 1一票一议 2按比例 */
        private Integer settleMode;

        private BigDecimal landingShare;

        private Long formulaId;

        private Integer formulaVer;

        private BigDecimal ratio;

        /** 0未算 1已算 2计算失败 3已失效 */
        private Integer status;

        private LocalDateTime calcAt;

        /** 1发车 2按新配置重算 3补偿任务 4对账前补算 */
        private Integer calcSource;

        /** 失败原因（仅 status=2 时有值） */
        private String message;
    }
}
