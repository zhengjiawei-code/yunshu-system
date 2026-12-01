package com.yunshu.modules.transport.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 车辆最小主数据，对应 sys_vehicle（V32）；车次选择与快速新增使用。
 */
@Data
@TableName("sys_vehicle")
public class SysVehicle {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String plateNo;

    private String vehicleType;

    private BigDecimal vehicleLoad;

    private BigDecimal vehicleVolume;

    /** 车辆类型：1 提货车 / 2 干线车 / 3 送货车 */
    private Integer vehicleCategory;

    /** 车型档案ID；历史车辆可空 */
    private Long modelId;

    /** 能源类型：1 燃油 / 2 新能源；新建必填，历史可空 */
    private Integer energyType;

    /** 车队归属：1 自有车 / 2 外调车 */
    private Integer fleetOwnership;

    /** 使用范围：1 全部 / 2 本机构 / 3 本机构及下级 / 4 自定义 */
    private Integer usageScope;

    private String remark;

    private String driverName;

    private String driverPhone;

    private Long driverLicenseFrontFileId;

    private Long driverLicenseBackFileId;

    private String driverLicenseNo;

    /** 驾驶证 OCR 状态：本期固定 3=未配置 */
    private Integer driverLicenseOcrStatus;

    private Long vehicleLicenseFrontFileId;

    private Long vehicleLicenseBackFileId;

    /** VIN */
    private String vehicleLicenseNo;

    private Integer vehicleLicenseOcrStatus;

    private Long transportPermitFileId;

    private String transportPermitNo;

    private Integer transportPermitOcrStatus;

    private String ownerName;

    private String ownerPhone;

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
