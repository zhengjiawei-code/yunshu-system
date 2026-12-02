package com.yunshu.modules.print.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 开单打印全局配置，固定单行 id=1。 */
@Data
@TableName("sys_print_config")
public class SysPrintConfig {

    @TableId(type = IdType.INPUT)
    private Long id;

    private Integer labelWidthMm;

    private Integer labelHeightMm;

    private String labelOrientation;

    private Integer labelMaxCopies;

    private String companyName;

    private String hotline;

    private String logoUrl;

    private String manifestPaper;

    private String manifestOrientation;

    private Long updateBy;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
