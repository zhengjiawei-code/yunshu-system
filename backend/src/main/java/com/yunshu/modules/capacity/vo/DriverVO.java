package com.yunshu.modules.capacity.vo;

import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** 司机列表/详情 */
@Data
public class DriverVO {

    private Long id;

    private String driverName;

    private String driverPhone;

    private Long deptId;

    private String deptName;

    private Integer usageScope;

    private String usageScopeText;

    private List<Long> scopeDeptIds;

    private String idCardNo;

    private LocalDate licenseExpiryDate;

    private String vehicleClass;

    private Long idCardFrontFileId;

    private Long idCardBackFileId;

    private Long licenseFrontFileId;

    private Long licenseBackFileId;

    private Boolean status;

    private Long createBy;

    private LocalDateTime createTime;

    private Long updateBy;

    private String updateByName;

    private LocalDateTime updateTime;

    private List<VehicleFileVO> files;
}
