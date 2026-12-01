package com.yunshu.modules.pickup.vo;

import com.yunshu.modules.pickup.entity.BizPickupRecord;
import lombok.Data;

import java.util.List;

/** 提货记录列表（追溯） */
@Data
public class PickupRecordPageVO {

    private List<BizPickupRecord> data;

    private long total;

    private long page;

    private long pageSize;
}
