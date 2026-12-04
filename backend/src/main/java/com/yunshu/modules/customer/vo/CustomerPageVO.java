package com.yunshu.modules.customer.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Data
public class CustomerPageVO {

    private List<CustomerVO> records;

    private Long total;

    /** 列表合计：当前筛选范围内的授信额度合计（creditLimit），不受分页影响 */
    private Map<String, BigDecimal> summary;
}
