package com.yunshu.modules.customer.vo;

import lombok.Data;

@Data
public class CustomerSenderVO {

    private Long id;

    private String senderName;

    private String senderPhone;

    private Integer isDefault;

    private Integer sortOrder;
}
