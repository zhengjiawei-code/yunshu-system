package com.yunshu.modules.finance.recon.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yunshu.modules.finance.recon.entity.SysReconFormula;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 对账公式：结算公式（type=1，内置只读）+ 落货分成公式（type=2，可配置）。
 * 默认唯一性由应用层事务 + 分组锁保证，库上只有普通索引。
 */
public interface SysReconFormulaMapper extends BaseMapper<SysReconFormula> {

    /** 已逻辑删除的名称：唯一键含 name，删除后不能复用同名（否则插入直接撞库） */
    @Select("SELECT formula_name FROM sys_recon_formula WHERE formula_type = #{formulaType} AND deleted = 1")
    List<String> selectDeletedNames(@Param("formulaType") int formulaType);
}
