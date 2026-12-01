package com.yunshu.modules.transport.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yunshu.modules.transport.entity.SysFeeType;
import org.apache.ibatis.annotations.Select;

import java.util.List;

public interface SysFeeTypeMapper extends BaseMapper<SysFeeType> {

    /** 包含已逻辑删除的编码，避免删除后新建复用编码触发唯一键冲突 */
    @Select("SELECT fee_code FROM sys_fee_type")
    List<String> selectAllFeeCodes();
}
