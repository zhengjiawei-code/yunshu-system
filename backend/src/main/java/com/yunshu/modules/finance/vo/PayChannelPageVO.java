package com.yunshu.modules.finance.vo;

import com.yunshu.modules.finance.entity.SysPayChannel;
import lombok.Data;

import java.util.List;

/** 收支方式列表结果 */
@Data
public class PayChannelPageVO {

    private List<SysPayChannel> records;

    private long total;

    private long page;

    private long pageSize;
}
