package com.yunshu.modules.customer.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class SalespersonVO {

    private Long id;

    private String salespersonName;

    private String phone;

    private Long deptId;

    private String deptName;

    private Integer status;

    private String remark;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
