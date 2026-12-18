package com.yunshu.modules.capacity.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;

/** 司机新增/编辑请求；证件照片文件 ID 由上传接口返回后回填 */
@Data
public class DriverSaveRequest {

    @NotBlank(message = "请输入司机姓名")
    @Size(max = 50, message = "司机姓名不能超过50个字符")
    private String driverName;

    @NotBlank(message = "请输入司机电话")
    @Size(max = 20, message = "司机电话不能超过20个字符")
    private String driverPhone;

    @NotNull(message = "请选择所属机构")
    private Long deptId;

    @NotNull(message = "请选择使用范围")
    @Min(value = 1, message = "使用范围不合法")
    @Max(value = 4, message = "使用范围不合法")
    private Integer usageScope;

    /** 使用范围=4（指定机构）时必填 */
    private List<Long> scopeDeptIds;

    @Size(max = 18, message = "身份证号不能超过18位")
    private String idCardNo;

    /** 身份证/驾驶证正反面：新增必传；存量编辑不强制补图，但补图需四张齐全 */
    private Long idCardFrontFileId;

    private Long idCardBackFileId;

    private Long licenseFrontFileId;

    private Long licenseBackFileId;

    /** 驾驶证有效期至 */
    private LocalDate licenseExpiryDate;

    /** 准驾车型：A1/A2/B1/B2/C1 */
    private String vehicleClass;

    private Boolean status;
}
