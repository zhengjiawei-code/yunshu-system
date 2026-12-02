package com.yunshu.modules.customer.vo;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class CustomerCreditVO {

    private Long customerId;

    private BigDecimal creditLimit;

    private BigDecimal used;

    private BigDecimal remaining;

    /** true=授信金额为 0 或空，不受限 */
    private Boolean unlimited;
}
