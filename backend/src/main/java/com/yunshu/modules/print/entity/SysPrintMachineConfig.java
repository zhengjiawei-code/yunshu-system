package com.yunshu.modules.print.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 按电脑保存的打印机绑定；machine_key 只存服务端 HttpOnly cookie，页面不展示。 */
@Data
@TableName("sys_print_machine_config")
public class SysPrintMachineConfig {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String machineKey;

    private String machineFingerprint;

    private String machineCode;

    private String machineName;

    private String labelPrinter;

    private String receiptPrinter;

    private String manifestPrinter;

    private String lodopVersion;

    private LocalDateTime firstSeenTime;

    private LocalDateTime lastSeenTime;

    private Long updateBy;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}
