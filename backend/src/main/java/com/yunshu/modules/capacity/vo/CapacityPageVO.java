package com.yunshu.modules.capacity.vo;

import lombok.Data;

import java.util.List;

/** 通用分页结果 */
@Data
public class CapacityPageVO<T> {

    private List<T> records;

    private long total;

    private int page;

    private int pageSize;
}
