package com.yunshu.modules.customer.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 客户-业务员-线路绑定，对应 biz_customer_salesperson。
 * route_scope/route_id 同时为空表示不限线路；同一客户同一线路只允许一个启用业务员。
 */
@Data
@TableName("biz_customer_salesperson")
public class BizCustomerSalesperson {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long customerId;

    private Long salespersonId;

    /** 1=短驳/干线(sys_route) 2=外转/直达(sys_route_transfer)；NULL=不限线路 */
    private Integer routeScope;

    private Long routeId;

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
