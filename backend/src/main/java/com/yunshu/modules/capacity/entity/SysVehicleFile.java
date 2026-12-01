package com.yunshu.modules.capacity.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 车辆证件文件，对应 sys_vehicle_file；本期只存储与鉴权查看，OCR 字段预留。
 */
@Data
@TableName("sys_vehicle_file")
public class SysVehicleFile {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** DRIVER_LICENSE / VEHICLE_LICENSE / TRANSPORT_PERMIT */
    private String docType;

    /** FRONT / BACK；营运许可证为空 */
    private String side;

    private String originalName;

    private String relativePath;

    private String contentType;

    private Long fileSize;

    /** 本期固定 3=未配置 */
    private Integer ocrStatus;

    private String ocrNumber;

    private String ocrRaw;

    private LocalDateTime ocrTime;

    private Long deptId;

    private Long createBy;

    private LocalDateTime createTime;

    @TableLogic
    private Integer deleted;
}
