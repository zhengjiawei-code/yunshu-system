package com.yunshu.modules.transport.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 到货卸车列表（P3）：一行 = 一个子车次，数量口径排除大车直送。
 *
 * <p>字段口径：车次级信息取父车次（始发网点、计划/实际发车、车牌、司机、车型等）；
 * 到车/卸车/费用取子车次（biz_trip_dest）；运单数、件数、重量、体积、运费、毛利按
 * 该子车次非大车直送配载单元汇总。</p>
 */
@Data
public class UnloadListPageVO {

    private List<Row> records;

    private long total;

    private int page;

    private int pageSize;

    private Summary summary;

    @Data
    public static class Row {
        private Long tripId;
        private String tripNo;
        private String tripName;
        private Integer tripStatus;
        private String tripStatusName;
        private Long destId;
        private String subTripNo;
        private Long destDeptId;
        private String destDeptName;
        private Integer subStatus;
        private String subStatusName;

        /** 父车次：始发网点 */
        private Long originDeptId;
        private String originDeptName;
        /** 父车次：计划发车 / 实际发车 */
        private LocalDateTime planDepartTime;
        private LocalDateTime departTime;
        /** 子车次：计划到站 */
        private LocalDateTime planArriveTime;
        /** 子车次：到车 / 卸车 */
        private LocalDateTime arriveTime;
        private LocalDateTime unloadTime;

        /** 父车次：车辆与司机 */
        private String plateNo;
        private String driverName;
        private String driverPhone;
        private String vehicleType;
        private BigDecimal vehicleLoad;
        private BigDecimal vehicleVolume;

        /** 子车次汇总（排除大车直送） */
        private Integer unitCount;
        private Integer quantity;
        private BigDecimal weight;
        private BigDecimal volume;
        private BigDecimal totalFreight;
        private BigDecimal totalValidFreight;
        private BigDecimal totalPrepaidFreight;
        private BigDecimal totalCollectFreight;
        private BigDecimal totalReturnFreight;
        private BigDecimal totalMonthlyFreight;
        private BigDecimal grossProfit;

        /** 父车次：分摊方式、到站付运输费（整车口径） */
        private Integer allocMethod;
        private BigDecimal arrivalTransportFee;
        /** 子车次：到站卸车费 / 到站其他费 */
        private BigDecimal arrivalUnloadFee;
        private Boolean arrivalUnloadFeeValid;
        private BigDecimal arrivalOtherFee;
        private Boolean arrivalOtherFeeValid;

        /** 子车次：到车人 / 卸车人 */
        private String arriveByName;
        private String unloadByName;

        /** 父车次：关闭信息与备注 */
        private String closeReason;
        private LocalDateTime closeTime;
        private String closeByName;
        private String remark;

        private LocalDateTime createTime;
        private LocalDateTime updateTime;

        private Boolean readonly;
        private Boolean canArrive;
        private Boolean canUnload;
        private Boolean canCancelArrive;
        private Integer unloadedCount;
    }

    @Data
    public static class Summary {
        private long rowCount;
        private long quantity;
        private BigDecimal weight = BigDecimal.ZERO;
        private BigDecimal volume = BigDecimal.ZERO;
        private BigDecimal totalFreight = BigDecimal.ZERO;
        private BigDecimal totalValidFreight = BigDecimal.ZERO;
        private BigDecimal grossProfit = BigDecimal.ZERO;
    }
}
