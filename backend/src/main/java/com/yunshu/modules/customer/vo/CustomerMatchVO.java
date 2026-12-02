package com.yunshu.modules.customer.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/** 开单页客户匹配：候选只含启用且当前机构可用客户；matched=false 时允许保存后自动建档 */
@Data
public class CustomerMatchVO {

    private Boolean matched;

    private List<Item> candidates;

    @Data
    public static class Item {

        private Long id;

        private String customerCode;

        private String customerName;

        private String contactPhone;

        private String address;

        private Integer customerNature;

        private Integer monthlyAllowed;

        private Integer signed;

        private BigDecimal creditLimit;

        private BigDecimal creditUsed;

        private Boolean creditUnlimited;

        private String primarySenderName;

        private String primarySenderPhone;
    }
}
