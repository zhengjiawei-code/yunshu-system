package com.yunshu.modules.capacity.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 使用范围=自定义机构时的可用机构清单，对应 sys_vehicle_scope_dept。
 */
@Data
@TableName("sys_vehicle_scope_dept")
public class SysVehicleScopeDept {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** VEHICLE / MODEL */
    private String bizType;

    private Long bizId;

    private Long deptId;

    private LocalDateTime createTime;
}
