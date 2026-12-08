package com.yunshu.modules.finance.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 收支方式（V49，按机构维护） */
@Data
@TableName("sys_pay_channel")
public class SysPayChannel {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 1微信 2支付宝 3银行卡 4其他 5现金 */
    private Integer channelType;

    private String channelName;

    /** 1仅收款 2仅付款 3收付款 */
    private Integer usageType;

    private String accountName;

    private String bankName;

    private String accountNo;

    @TableField(fill = FieldFill.INSERT)
    private Long deptId;

    /** 使用范围：1全部机构 2本机构 3本机构及下级 4指定机构 */
    private Integer scopeType;

    /** 指定机构明细，仅 scopeType=4 时返回/保存 */
    @TableField(exist = false)
    private java.util.List<Long> scopeDeptIds;

    /** 指定机构名称，仅 scopeType=4 时返回 */
    @TableField(exist = false)
    private java.util.List<String> scopeDeptNames;

    /** 1启用 0停用 */
    private Integer status;

    private String remark;

    @TableField(fill = FieldFill.INSERT)
    private Long createBy;

    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Long updateBy;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}
