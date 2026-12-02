package com.yunshu.modules.customer.entity;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 客户编码日流水，对应 biz_customer_no_seq */
@Data
@TableName("biz_customer_no_seq")
public class BizCustomerNoSeq {

    @TableId
    private LocalDate seqDate;

    private Integer currentVal;

    private LocalDateTime updateTime;
}
