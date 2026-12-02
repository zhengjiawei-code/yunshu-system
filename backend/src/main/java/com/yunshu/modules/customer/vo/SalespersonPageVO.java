package com.yunshu.modules.customer.vo;

import lombok.Data;

import java.util.List;

@Data
public class SalespersonPageVO {

    private List<SalespersonVO> records;

    private Long total;
}
