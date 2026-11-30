package com.yunshu.modules.transport.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 到货卸车列表（P3）：一行 = 一个子车次，数量口径排除大车直送。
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
        private LocalDateTime arriveTime;
        private LocalDateTime unloadTime;
        private Integer unitCount;
        private Integer quantity;
        private BigDecimal weight;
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
    }
}
