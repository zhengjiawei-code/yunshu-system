package com.yunshu.modules.finance.recon.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yunshu.modules.finance.recon.entity.SysReconFormulaHistory;

/** 对账公式变更历史：新增/编辑/设默认/启停/回滚/删除均留痕，保留最近 20 版 */
public interface SysReconFormulaHistoryMapper extends BaseMapper<SysReconFormulaHistory> {
}
