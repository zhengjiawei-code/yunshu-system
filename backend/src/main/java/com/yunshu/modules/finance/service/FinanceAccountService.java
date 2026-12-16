package com.yunshu.modules.finance.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.yunshu.common.exception.BizException;
import com.yunshu.modules.finance.entity.BizFinanceAccount;
import com.yunshu.modules.finance.mapper.BizFinanceAccountMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;

/**
 * 资金账户：首期只启用 1 条公司归集户（account_type=1）。
 * 余额维护必须在结算事务内：先锁账户行，再原子累加一次，最后回查余额。
 */
@Service
@RequiredArgsConstructor
public class FinanceAccountService {

    /** 公司归集户 */
    private static final int TYPE_COMPANY = 1;

    private final BizFinanceAccountMapper accountMapper;

    /** 取启用中的公司归集户；未配置或多条都按配置错误处理 */
    public BizFinanceAccount defaultAccount() {
        List<BizFinanceAccount> list = accountMapper.selectList(new QueryWrapper<BizFinanceAccount>()
                .eq("account_type", TYPE_COMPANY)
                .eq("status", 1)
                .orderByAsc("id"));
        if (list.isEmpty()) {
            throw new BizException(500, "未配置启用的公司归集账户，无法生成资金流水");
        }
        if (list.size() > 1) {
            throw new BizException(500, "启用中的公司归集账户多于 1 条，请先停用多余账户");
        }
        return list.get(0);
    }

    public BigDecimal currentBalance() {
        List<BizFinanceAccount> list = accountMapper.selectList(new QueryWrapper<BizFinanceAccount>()
                .eq("account_type", TYPE_COMPANY)
                .orderByAsc("id"));
        if (list.isEmpty()) {
            return BigDecimal.ZERO;
        }
        return list.get(0).getCurrentBalance() == null ? BigDecimal.ZERO : list.get(0).getCurrentBalance();
    }

    /**
     * 锁定账户并累加余额，返回累加后的账户快照（currentBalance 为记账后余额）。
     * 调用方必须在同一事务内，且整批流水只调用一次。
     */
    public BizFinanceAccount lockAndApply(Long accountId, BigDecimal delta) {
        BizFinanceAccount account = accountMapper.lockById(accountId);
        if (account == null) {
            throw new BizException(409, "归集账户不存在或已删除，无法记账");
        }
        if (delta != null && delta.signum() != 0) {
            int updated = accountMapper.addBalance(accountId, delta);
            if (updated == 0) {
                throw new BizException(409, "归集账户余额更新失败");
            }
        }
        BizFinanceAccount latest = accountMapper.selectById(accountId);
        if (latest == null) {
            throw new BizException(409, "归集账户不存在或已删除，无法记账");
        }
        return latest;
    }
}
