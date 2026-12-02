package com.yunshu.modules.customer.dto;

import lombok.Data;

import java.util.List;

@Data
public class SalespersonQuery {

    private String keyword;

    private Integer status;

    private List<Long> deptId;

    private Integer pageNum;

    private Integer pageSize;
}
