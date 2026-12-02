package com.yunshu.modules.print.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 补打留痕：一票一类型一行。 */
@Data
@TableName("sys_print_reprint_log")
public class SysPrintReprintLog {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String batchNo;

    private Long waybillId;

    private String waybillNo;

    private String type;

    private Long templateId;

    private String templateName;

    private String printer;

    private Integer copies;

    private String status;

    private String failReason;

    private Long operatorId;

    private String operatorName;

    private String machineKey;

    private String retryFromBatch;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
