package com.yunshu.modules.system.route.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class RouteVO {

    private Long id;

    private String routeCode;

    private Integer routeCategory;

    private Long originDeptId;

    private String originDeptName;

    private Long destDeptId;

    private String destDeptName;

    private String routeName;

    private String warehouseArea;

    private BigDecimal mileage;

    private BigDecimal transitHours;

    /** 线路重泡比(kg/m³)：空/0 表示继承公司值 */
    private BigDecimal volumeWeightRatio;

    /** 生效重泡比：线路值>0 用线路，否则取当前账号所属公司值 */
    private BigDecimal effectiveRatio;

    private String contactName;

    private String contactPhone;

    private String serviceName;

    private String servicePhone;

    private Long ownerCompanyId;

    private String ownerCompanyName;

    private Boolean status;

    private Integer sortOrder;

    private String remark;

    private String createByName;

    private LocalDateTime createTime;

    private String updateByName;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime updateTime;

    /** ALL=全部（0 号行）；COUNT=按公司授权；分公司视角为空 */
    private String grantScope;

    private Integer grantCount;

    /** 当前账号是否可编辑（总部或创建公司） */
    private Boolean editable;

    /** 当前账号是否可取消路由（已按授权关系计算） */
    private Boolean deletable;
}
