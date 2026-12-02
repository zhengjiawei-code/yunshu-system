package com.yunshu.modules.finance.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** 运单详情 · 核销信息 */
@Data
public class WaybillVerifyInfoVO {

    private Long waybillId;

    private String waybillNo;

    private String customerName;

    private Integer status;

    /** 当前筛选/排序后的费用行 */
    private List<WaybillVerifyRowVO> records;

    /** 当前筛选后的费用行数 */
    private Integer total;

    /** 全部费用行数（不受筛选影响，用于顶部提示） */
    private Integer allTotal;

    /** 已驳回费用行数（不受筛选影响） */
    private Integer rejectedCount;

    /** 未发起费用行数（不受筛选影响） */
    private Integer unstartedCount;

    /** 当前筛选后的合计：amount / settledAmount / unsettledAmount */
    private Map<String, BigDecimal> summary;
}
