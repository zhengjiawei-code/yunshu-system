package com.yunshu.modules.finance.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** 核销列表分页结果 */
@Data
public class VerificationPageVO {

    private List<VerificationRowVO> records;

    private long total;

    private long page;

    private long pageSize;

    /** 合计：amount / verified / pending / remaining */
    private Map<String, BigDecimal> summary;
}
