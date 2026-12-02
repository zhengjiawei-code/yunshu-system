package com.yunshu.modules.customer.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 客户主数据，对应 biz_customer。
 * 客户表豁免数据权限，可见性由服务层按“管理范围 + 使用范围”显式计算。
 */
@Data
@TableName("biz_customer")
public class BizCustomer {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 客户编码：KH+yyyyMMdd+4位日内流水，创建后不可改 */
    private String customerCode;

    private String customerName;

    /** 1=个人 2=企业 */
    private Integer customerNature;

    /** 1=散户 2=三方 3=厂家 4=项目客户 */
    private Integer customerType;

    /** 0=非会员 1=普通会员 2=VIP会员 3=SVIP会员 */
    private Integer memberLevel;

    /** 公司名称：客户自己的公司名；企业必填，个人为空 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String companyName;

    /** 1=全部 2=本机构 3=本机构及下级 4=指定机构 */
    private Integer useScope;

    /** 授信金额；NULL 或 0 表示不受限 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal creditLimit;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String email;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String contactName;

    private String contactPhone;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String address;

    /** 月结授权：1=允许 0=不允许 */
    private Integer monthlyAllowed;

    /** 1=一月一结 2=一月两结 3=二月一结 4=三月一结 5=四月一结 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Integer monthlyPeriod;

    /** 是否已签约：1=是 0=否 */
    private Integer signed;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private LocalDate signTime;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private LocalDate contractValidFrom;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private LocalDate contractValidTo;

    /** 1=启用 0=停用 */
    private Integer status;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String remark;

    /** 归属组织：默认当前账号主机构 */
    private Long deptId;

    private Long createBy;

    private LocalDateTime createTime;

    private Long updateBy;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}
