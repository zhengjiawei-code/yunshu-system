package com.yunshu.modules.finance.recon.dto;

import lombok.Data;

import java.util.List;

/**
 * 发起对账试算入参：子车次集合 + 勾选矩阵。
 * 勾选粒度为「运单 × 费用项」；items 为空时按全部可对账项（默认全勾）计算。
 */
@Data
public class BranchReconPreviewRequest {

    private List<Long> tripDestIds;

    private List<Cell> items;

    @Data
    public static class Cell {
        private Long tripDestId;
        private Long waybillId;
        private String feeCode;
    }
}
