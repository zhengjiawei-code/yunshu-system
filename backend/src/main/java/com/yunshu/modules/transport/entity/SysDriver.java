package com.yunshu.modules.transport.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 司机档案，对应 sys_driver（V32 最小主数据 + V63 司机管理扩字段）；
 * 车次选择、快速新增与运力管理-司机管理共用。
 */
@Data
@TableName("sys_driver")
public class SysDriver {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String driverName;

    private String driverPhone;

    /** 驾驶证号（V32 快速新增遗留，司机管理页面不再维护） */
    private String licenseNo;

    /** 使用范围：1 全部机构 / 2 本机构 / 3 本机构及下级 / 4 指定机构 */
    private Integer usageScope;

    private String idCardNo;

    /** 驾驶证有效期至 */
    private LocalDate licenseExpiryDate;

    /** 准驾车型：A1/A2/B1/B2/C1 */
    private String vehicleClass;

    private Long idCardFrontFileId;

    private Long idCardBackFileId;

    private Long licenseFrontFileId;

    private Long licenseBackFileId;

    /** true=启用 false=停用 */
    private Boolean status;

    @TableField(fill = FieldFill.INSERT)
    private Long deptId;

    @TableField(fill = FieldFill.INSERT)
    private Long createBy;

    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Long updateBy;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}
