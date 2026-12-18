package com.yunshu.modules.capacity.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** 车辆列表/详情 */
@Data
public class VehicleVO {

    private Long id;

    private String plateNo;

    private Integer vehicleCategory;

    private String vehicleCategoryText;

    private Long modelId;

    private String modelName;

    private BigDecimal modelLengthM;

    /** 车型名称快照 */
    private String vehicleType;

    private BigDecimal vehicleLoad;

    private BigDecimal vehicleVolume;

    private Integer energyType;

    private String energyTypeText;

    private Integer fleetOwnership;

    private String fleetOwnershipText;

    private Integer usageScope;

    private String usageScopeText;

    private Long deptId;

    private String deptName;

    private String driverName;

    private String driverPhone;

    private Boolean status;

    private String remark;

    private String vehicleLicenseNo;

    private String transportPermitNo;

    private Long frontPhotoFileId;

    private Long rearPhotoFileId;

    private Long wholePhotoFileId;

    private Long vehicleLicenseFrontFileId;

    private Long vehicleLicenseBackFileId;

    private Long transportPermitFileId;

    private Integer vehicleLicenseOcrStatus;

    private Integer transportPermitOcrStatus;

    private Long createBy;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;

    private Long updateBy;

    private String updateByName;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime updateTime;

    private List<Long> scopeDeptIds;

    private List<VehicleFileVO> files;
}
