package com.yunshu.modules.finance.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 收支方式指定机构范围（scope_type=4 时生效） */
@Data
@TableName("sys_pay_channel_scope")
public class SysPayChannelScope {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long channelId;

    private Long deptId;

    private LocalDateTime createTime;
}
