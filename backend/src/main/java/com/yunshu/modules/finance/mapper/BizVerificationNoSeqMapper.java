package com.yunshu.modules.finance.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 账单/结算单号并发分配。两句必须在同一事务同一连接内执行：
 * ON DUPLICATE KEY UPDATE 用 LAST_INSERT_ID(expr) 记录本次值，随后取回。
 * 该表为数据权限豁免表（DataScopeTables）。
 */
@Mapper
public interface BizVerificationNoSeqMapper {

    @Insert("INSERT INTO biz_verification_no_seq (seq_date, prefix, current_val) "
            + "VALUES (CURDATE(), #{prefix}, LAST_INSERT_ID(1)) "
            + "ON DUPLICATE KEY UPDATE current_val = LAST_INSERT_ID(current_val + 1)")
    int allocate(@Param("prefix") String prefix);

    @Select("SELECT LAST_INSERT_ID()")
    long lastValue();
}
