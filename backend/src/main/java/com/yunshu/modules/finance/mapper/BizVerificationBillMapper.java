package com.yunshu.modules.finance.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yunshu.modules.finance.entity.BizVerificationBill;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface BizVerificationBillMapper extends BaseMapper<BizVerificationBill> {

    /**
     * 网点对账归属列是否已建（V73 未执行时不阻断取消发车/重算）。
     * 口径同 SysDeptMapper.countTable：靠 information_schema 判存在，避免直接查错误列。
     */
    @Select("SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() "
            + "AND table_name = 'biz_verification_bill' AND column_name = 'trip_dest_id'")
    long countReconTripDestColumn();

    /** 该车次下任一子车次是否已生成网点对账账单（bill_type=5）；仅在列已建时调用 */
    @Select("SELECT COUNT(*) FROM biz_verification_bill b "
            + "JOIN biz_trip_dest d ON d.id = b.trip_dest_id "
            + "WHERE b.deleted = 0 AND b.bill_type = 5 AND d.deleted = 0 AND d.trip_id = #{tripId}")
    long countReconBillByTrip(@Param("tripId") Long tripId);
}
