package com.yunshu.modules.signature.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/** 取消签收申请单号序列，按天递增。 */
@Mapper
public interface SignApplySeqMapper {

    @Insert("INSERT IGNORE INTO biz_sign_apply_no_seq (seq_date, current_val) VALUES (#{seqDate}, 0)")
    int ensureRow(@Param("seqDate") String seqDate);

    /** minVal 用于兜底历史数据：保证新号不小于当天已有最大号 */
    @Update("UPDATE biz_sign_apply_no_seq SET current_val = GREATEST(current_val + 1, #{minVal}) "
            + "WHERE seq_date = #{seqDate}")
    int increment(@Param("seqDate") String seqDate, @Param("minVal") int minVal);

    @Select("SELECT current_val FROM biz_sign_apply_no_seq WHERE seq_date = #{seqDate}")
    Integer current(@Param("seqDate") String seqDate);
}
