package com.yunshu.modules.signature.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** 运单签收列表：数据 + 总数 + 当前筛选条件下全部数据的合计 */
@Data
public class SignaturePageVO {

    private List<SignatureWaybillVO> data;

    private long total;

    private long page;

    private long pageSize;

    private Map<String, BigDecimal> summary;
}
