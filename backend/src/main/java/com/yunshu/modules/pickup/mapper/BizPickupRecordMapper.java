package com.yunshu.modules.pickup.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yunshu.modules.pickup.entity.BizPickupRecord;
import org.apache.ibatis.annotations.Mapper;

/** 提货操作追溯表 Mapper */
@Mapper
public interface BizPickupRecordMapper extends BaseMapper<BizPickupRecord> {
}
