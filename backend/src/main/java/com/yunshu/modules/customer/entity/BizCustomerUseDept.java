package com.yunshu.modules.customer.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 客户使用范围=指定机构时的机构清单，对应 biz_customer_use_dept */
@Data
@TableName("biz_customer_use_dept")
public class BizCustomerUseDept {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long customerId;

    private Long deptId;

    private Long createBy;

    private LocalDateTime createTime;
}
