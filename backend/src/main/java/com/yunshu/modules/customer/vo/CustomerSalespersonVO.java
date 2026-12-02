package com.yunshu.modules.customer.vo;

import lombok.Data;

@Data
public class CustomerSalespersonVO {

    private Long id;

    private Long salespersonId;

    private String salespersonName;

    private String phone;

    private Integer routeScope;

    private Long routeId;

    private String routeName;

    private Integer sortOrder;

    private Integer status;
}
