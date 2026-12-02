package com.yunshu.modules.print.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 小票模版：GLOBAL 全局只读引用，PERSONAL 按 owner_user_id 隔离。 */
@Data
@TableName("sys_print_template")
public class SysPrintTemplate {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String scope;

    private Long ownerUserId;

    private String name;

    private Integer paperWidthMm;

    private String title;

    /** 字段显隐 JSON 字符串 */
    private String showJson;

    private Integer footerShow;

    private String footerText;

    private Integer isDefault;

    private Integer status;

    private String remark;

    private Long createBy;

    private LocalDateTime createTime;

    private Long updateBy;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}
