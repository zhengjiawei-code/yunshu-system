package com.yunshu.modules.capacity.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 车型主数据，对应 sys_vehicle_model；豁免数据权限，服务层显式写归属与审计字段。
 */
@Data
@TableName("sys_vehicle_model")
public class SysVehicleModel {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 车型名称，如 9.6 米厢车 */
    private String modelName;

    /** 车长（米） */
    private BigDecimal lengthM;

    /** 归属部门；NULL=全局车型 */
    private Long deptId;

    /** 使用范围：1 全部 / 2 本机构 / 3 本机构及下级 / 4 自定义 */
    private Integer usageScope;

    private Integer sortOrder;

    private Boolean status;

    private String remark;

    private Long createBy;

    private LocalDateTime createTime;

    private Long updateBy;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}
