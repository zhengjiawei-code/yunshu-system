package com.yunshu.modules.finance.recon.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** 上列表：一行 = 一个子车次（biz_trip_dest），对手方 = 运达网点 */
@Data
public class BranchReconTripRowVO {

    private Long tripDestId;

    private Long tripId;

    private String tripNo;

    private String tripName;

    private String subTripNo;

    private Long destDeptId;

    private String destDeptName;

    private LocalDateTime arriveTime;

    private LocalDateTime unloadTime;

    private Integer subStatus;

    /** 结算方式：1一票一议 2按比例 */
    private Integer settleMode;

    private BigDecimal settleRatio;

    /** 到站费用分摊规则：1重量 2体积 3重泡比 */
    private Integer allocMethod;

    private String allocMethodName;

    private Integer waybillCount;

    private Integer checkedWaybillCount;

    /** 金额列（可对账余额口径；到站三项为子车次原额） */
    private BigDecimal collect = BigDecimal.ZERO;

    private BigDecimal cod = BigDecimal.ZERO;

    private BigDecimal landingShare = BigDecimal.ZERO;

    private BigDecimal arriveTransport = BigDecimal.ZERO;

    private BigDecimal arriveUnload = BigDecimal.ZERO;

    private BigDecimal arriveOther = BigDecimal.ZERO;

    private BigDecimal dispatch = BigDecimal.ZERO;

    private BigDecimal transfer = BigDecimal.ZERO;

    /** 对账金额 = 按固定公式汇总本子车次全部可对账票 */
    private BigDecimal net = BigDecimal.ZERO;

    /** 落货分成未计算票数（status≠1） */
    private Integer landingShareMissing;

    /** 对账状态：1未对账 2对账中 3已对账 4部分对账 */
    private Integer reconStatus;

    private String reconStatusName;

    /** 已生成的对账账单（同网点多子车次合批时可能多张） */
    private List<Bill> bills = new ArrayList<>();

    @Data
    public static class Bill {
        private Long billId;
        private String billNo;
        private Integer auditStatus;
        private Integer settleStatus;
        private BigDecimal netAmount;
        private LocalDateTime createTime;
    }
}
