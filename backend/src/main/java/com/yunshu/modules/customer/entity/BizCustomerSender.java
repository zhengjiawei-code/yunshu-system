package com.yunshu.modules.customer.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 客户发货人，对应 biz_customer_sender；一个客户多行，发货人+电话允许重复 */
@Data
@TableName("biz_customer_sender")
public class BizCustomerSender {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long customerId;

    private String senderName;

    private String senderPhone;

    private Integer isDefault;

    private Integer sortOrder;

    private Integer status;

    private Long deptId;

    private Long createBy;

    private LocalDateTime createTime;

    private Long updateBy;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}
