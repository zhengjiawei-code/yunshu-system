package com.yunshu.modules.capacity.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/** 车辆新增/编辑请求；证件/照片文件 ID 由上传接口返回后回填 */
@Data
public class VehicleSaveRequest {

    @NotBlank(message = "车牌号不能为空")
    @Size(max = 20, message = "车牌号不能超过20个字符")
    private String plateNo;

    @NotNull(message = "请选择车辆类型")
    @Min(value = 1, message = "车辆类型不合法")
    @Max(value = 3, message = "车辆类型不合法")
    private Integer vehicleCategory;

    private Long modelId;

    @Size(max = 50, message = "车型名称不能超过50个字符")
    private String vehicleType;

    @DecimalMin(value = "0", message = "额定重量不能为负数")
    private BigDecimal vehicleLoad;

    @DecimalMin(value = "0", message = "额定体积不能为负数")
    private BigDecimal vehicleVolume;

    /** 1 燃油 / 2 新能源；新建必填 */
    @Min(value = 1, message = "能源类型不合法")
    @Max(value = 2, message = "能源类型不合法")
    private Integer energyType;

    @NotNull(message = "请选择车队归属")
    @Min(value = 1, message = "车队归属不合法")
    @Max(value = 2, message = "车队归属不合法")
    private Integer fleetOwnership;

    @NotNull(message = "请选择使用范围")
    @Min(value = 1, message = "使用范围不合法")
    @Max(value = 4, message = "使用范围不合法")
    private Integer usageScope;

    /** 使用范围=4 时必填 */
    private List<Long> scopeDeptIds;

    @NotNull(message = "请选择归属部门")
    private Long deptId;

    @Size(max = 50, message = "司机姓名不能超过50个字符")
    private String driverName;

    @Size(max = 20, message = "司机电话不能超过20个字符")
    private String driverPhone;

    private Boolean status;

    @Size(max = 500, message = "备注不能超过500个字符")
    private String remark;

    /** 车头/车尾/整车照片：新增必传；存量编辑不强制补图，但补图需三张齐全 */
    private Long frontPhotoFileId;

    private Long rearPhotoFileId;

    private Long wholePhotoFileId;

    private Long vehicleLicenseFrontFileId;

    private Long vehicleLicenseBackFileId;

    /** 行驶证号/VIN：非必填 */
    @Size(max = 30, message = "VIN 不能超过30个字符")
    private String vehicleLicenseNo;

    private Long transportPermitFileId;

    @Size(max = 50, message = "营运许可证号不能超过50个字符")
    private String transportPermitNo;
}
