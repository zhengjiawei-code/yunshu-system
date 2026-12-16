package com.yunshu.modules.finance.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yunshu.modules.finance.entity.BizFinanceAccount;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface BizFinanceAccountMapper extends BaseMapper<BizFinanceAccount> {

    /** 行锁：同一事务内先锁定账户，再原子累加余额，避免并发丢更新 */
    @Select("SELECT * FROM biz_finance_account WHERE id = #{id} AND deleted = 0 FOR UPDATE")
    BizFinanceAccount lockById(@Param("id") Long id);

    /** 原子累加余额（不读改写）；返回受影响行数 */
    @Update("UPDATE biz_finance_account SET current_balance = current_balance + #{delta} "
            + "WHERE id = #{id} AND deleted = 0")
    int addBalance(@Param("id") Long id, @Param("delta") java.math.BigDecimal delta);
}
