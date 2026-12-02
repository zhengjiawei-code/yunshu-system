package com.yunshu.modules.customer.dto;

import lombok.Data;

import java.util.List;

/** 客户列表查询：服务端筛选 + 分页 */
@Data
public class CustomerQuery {

    private String keyword;

    private Integer customerNature;

    private Integer customerType;

    private Integer memberLevel;

    private Integer status;

    private Integer useScope;

    private List<Long> deptId;

    private Integer pageNum;

    private Integer pageSize;
}
