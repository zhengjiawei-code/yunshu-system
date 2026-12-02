package com.yunshu.modules.customer.vo;

import lombok.Data;

import java.util.List;

@Data
public class CustomerPageVO {

    private List<CustomerVO> records;

    private Long total;
}
