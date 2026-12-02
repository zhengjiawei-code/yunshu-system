package com.yunshu.modules.customer.vo;

import lombok.Data;

/** 按客户 + 线路链路解析出的业务员；locked=true 表示开单页不可改 */
@Data
public class CustomerSalespersonResolveVO {

    private Long salespersonId;

    private String salespersonName;

    private String phone;

    private Boolean locked;
}
