package com.yunshu.modules.customer.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDate;

/** 客户编码日流水：insert ignore + select for update + update，保证并发不重号 */
@Mapper
public interface BizCustomerNoSeqMapper {

    @Insert("INSERT IGNORE INTO biz_customer_no_seq(seq_date, current_val) VALUES(#{date}, 0)")
    int insertIfAbsent(@Param("date") LocalDate date);

    @Select("SELECT current_val FROM biz_customer_no_seq WHERE seq_date = #{date} FOR UPDATE")
    Integer lockCurrent(@Param("date") LocalDate date);

    @Update("UPDATE biz_customer_no_seq SET current_val = current_val + 1 WHERE seq_date = #{date}")
    int increment(@Param("date") LocalDate date);
}
