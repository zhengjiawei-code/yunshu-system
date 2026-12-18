package com.yunshu.modules.system.route.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class RouteTransferVO {

    private Long id;

    private String routeCode;

    private String routeName;

    private Integer transferType;

    /** 是否提供自提 */
    private Boolean pickupEnabled;

    /** 是否提供送货 */
    private Boolean deliveryEnabled;

    private Long applyDeptId;

    private String applyDeptName;

    private String regionCode;

    private Integer regionLevel;

    private String regionFullName;

    /** 别名：开单目的地展示用，默认等于目的地全称 */
    private String alias;

    /** 外转时效（小时），NULL=未配置 */
    private BigDecimal transitHours;

    /** 外转里程（公里），NULL=未配置 */
    private BigDecimal mileage;

    /** 目的地四级区划名称，按 regionCode 前缀实时取自区划表，不落快照 */
    private String destProvinceName;

    private String destCityName;

    private String destDistrictName;

    private String destTownName;

    /** 目的地最末级区划名称（列表显示与筛选口径），园区划层级取对应名称 */
    private String destLeafName;

    private Long carrierId;

    private String carrierName;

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

    private String grantScope;

    private Integer grantCount;

    private Boolean editable;

    private Boolean deletable;
}
