package com.yunshu.modules.print.vo;

import com.yunshu.modules.print.entity.SysPrintReprintLog;
import lombok.Data;

import java.util.List;

@Data
public class ReprintLogPageVO {

    private List<SysPrintReprintLog> data;

    private Long total;

    private Long page;

    private Long pageSize;
}
