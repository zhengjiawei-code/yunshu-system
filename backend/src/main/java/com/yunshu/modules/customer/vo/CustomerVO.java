package com.yunshu.modules.customer.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Data
public class CustomerVO {

    private Long id;

    private String customerCode;

    private String customerName;

    private Integer customerNature;

    private Integer customerType;

    private Integer memberLevel;

    private String companyName;

    private Long deptId;

    private String deptName;

    private Integer useScope;

    private BigDecimal creditLimit;

    private BigDecimal creditUsed;

    private BigDecimal creditRemaining;

    private String email;

    private String contactName;

    private String contactPhone;

    private String address;

    private Integer monthlyAllowed;

    private Integer monthlyPeriod;

    private Integer signed;

    private LocalDate signTime;

    private LocalDate contractValidFrom;

    private LocalDate contractValidTo;

    private Integer status;

    private String remark;

    private String primarySenderName;

    private String primarySenderPhone;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    private List<Long> useDeptIds;

    private List<CustomerSenderVO> senders;

    private List<CustomerSalespersonVO> salespersons;

    private List<CustomerContractVO> contracts;
}
