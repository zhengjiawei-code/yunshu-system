package com.yunshu.modules.transport.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 公司级默认重泡比，对应 sys_company_volume_ratio（V43）；平台配置，数据权限豁免。
 * 线路未配置时按运单所属分公司取值；缺行回落 sys_config.fee.volume_weight_ratio。
 */
@Data
@TableName("sys_company_volume_ratio")
public class SysCompanyVolumeRatio {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 公司机构ID：sys_dept.dept_type=2 分公司；总部(dept_type=1)也可配置 */
    private Long companyDeptId;

    /** 公司名称快照 */
    private String companyName;

    /** 公司默认重泡比(kg/m³)：>0 */
    private BigDecimal volumeWeightRatio;

    private String remark;

    private Long createBy;

    private LocalDateTime createTime;

    private Long updateBy;

    private LocalDateTime updateTime;

    private Integer deleted;
}
