package com.yunshu.modules.customer.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 业务员主数据，对应 biz_salesperson */
@Data
@TableName("biz_salesperson")
public class BizSalesperson {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String salespersonName;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String phone;

    private Long deptId;

    private Integer status;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String remark;

    private Long createBy;

    private LocalDateTime createTime;

    private Long updateBy;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}
