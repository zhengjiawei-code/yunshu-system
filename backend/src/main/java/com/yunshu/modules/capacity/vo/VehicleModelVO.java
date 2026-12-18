package com.yunshu.modules.capacity.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** 车型列表/详情 */
@Data
public class VehicleModelVO {

    private Long id;

    private String modelName;

    private BigDecimal lengthM;

    private Long deptId;

    private String deptName;

    private Integer usageScope;

    private String usageScopeText;

    private Integer sortOrder;

    private Boolean status;

    private String remark;

    private Long createBy;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;

    private Long updateBy;

    private String updateByName;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime updateTime;

    private List<Long> scopeDeptIds;
}
