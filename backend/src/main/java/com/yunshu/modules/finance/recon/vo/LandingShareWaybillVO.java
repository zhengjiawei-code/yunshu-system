package com.yunshu.modules.finance.recon.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 运单维度落货分成（一票多车时列出各车次明细）：供运单列表 hover 与详情分区使用。
 */
@Data
public class LandingShareWaybillVO {

    private Long waybillId;

    private String waybillNo;

    /** Σ已计算车次的落货分成（= biz_waybill.landing_share_total） */
    private BigDecimal total;

    /** 已计算的车次数（0=未计算/未发车） */
    private Integer calcCnt;

    private List<Detail> details = new ArrayList<>();

    @Data
    public static class Detail {

        private Long tripId;

        private String tripNo;

        /** 已发车/装车配载等车次状态 */
        private Integer tripStatus;

        private BigDecimal amount;

        private BigDecimal ratio;

        /** 0未算 1已算 2计算失败 3已失效 */
        private Integer status;

        private LocalDateTime calcAt;

        /** 1发车 2按新配置重算 3补偿任务 4对账前补算 */
        private Integer calcSource;
    }
}
