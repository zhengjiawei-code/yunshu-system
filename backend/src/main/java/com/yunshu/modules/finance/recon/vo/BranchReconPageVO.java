package com.yunshu.modules.finance.recon.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 网点对账首页分页结果 */
@Data
public class BranchReconPageVO {

    private List<BranchReconTripRowVO> records;

    private long total;

    private int page;

    private int pageSize;

    private Map<String, BigDecimal> summary = new LinkedHashMap<>();
}
