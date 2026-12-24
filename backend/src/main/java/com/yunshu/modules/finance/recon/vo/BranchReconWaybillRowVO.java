package com.yunshu.modules.finance.recon.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** 下列表：一票运单在本子车次下的可对账明细 */
@Data
public class BranchReconWaybillRowVO {

    private Long waybillId;

    private String waybillNo;

    private Long tripDestId;

    private String subTripNo;

    private Long customerId;

    private String customerName;

    private Integer status;

    private String statusName;

    private Integer signStatus;

    private LocalDateTime signTime;

    /** 本票对账金额（按勾选口径；默认全勾） */
    private BigDecimal net = BigDecimal.ZERO;

    /** 应收合计（到付 + 代收款） */
    private BigDecimal receivable = BigDecimal.ZERO;

    /** 应付合计 */
    private BigDecimal payable = BigDecimal.ZERO;

    /** 对本子车次已生成的对账账单号（只读展示） */
    private String billNo;

    private Integer billAuditStatus;

    /** 已对账金额：本票在已审核对账账单中的净额合计 */
    private BigDecimal doneAmount = BigDecimal.ZERO;

    /** 对账中金额：本票在待审核对账账单中的净额合计 */
    private BigDecimal inProgressAmount = BigDecimal.ZERO;

    private List<BranchReconCellVO> cells = new ArrayList<>();
}
