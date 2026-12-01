package com.yunshu.modules.transport.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yunshu.modules.transport.entity.BizWaybillFee;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface BizWaybillFeeMapper extends BaseMapper<BizWaybillFee> {

    /**
     * 唯一键冲突时复用原行并恢复为未删除，避免逻辑删除后唯一键无法重录。
     */
    @Insert("""
            INSERT INTO biz_waybill_fee
              (row_type, fee_level, waybill_id, waybill_no, trip_id, trip_dest_id, trip_waybill_id,
               parent_fee_id, fee_code, fee_name, fee_category, amount, fee_status, invalid_reason,
               profit_enabled, profit_direction, alloc_method, basis_value, basis_total, alloc_ratio,
               sort_order, source, remark, dept_id, create_by, update_by, deleted)
            VALUES
              (#{rowType}, #{feeLevel}, #{waybillId}, #{waybillNo}, #{tripId}, #{tripDestId}, #{tripWaybillId},
               #{parentFeeId}, #{feeCode}, #{feeName}, #{feeCategory}, #{amount}, #{feeStatus}, #{invalidReason},
               #{profitEnabled}, #{profitDirection}, #{allocMethod}, #{basisValue}, #{basisTotal}, #{allocRatio},
               #{sortOrder}, #{source}, #{remark}, #{deptId}, #{createBy}, #{updateBy}, 0)
            ON DUPLICATE KEY UPDATE
              fee_name=VALUES(fee_name), fee_category=VALUES(fee_category), amount=VALUES(amount),
              fee_status=VALUES(fee_status), invalid_reason=VALUES(invalid_reason),
              profit_enabled=VALUES(profit_enabled), profit_direction=VALUES(profit_direction),
              alloc_method=VALUES(alloc_method), basis_value=VALUES(basis_value),
              basis_total=VALUES(basis_total), alloc_ratio=VALUES(alloc_ratio),
              sort_order=VALUES(sort_order), source=VALUES(source), remark=VALUES(remark),
              dept_id=VALUES(dept_id), update_by=VALUES(update_by), deleted=0,
              update_time=CURRENT_TIMESTAMP
            """)
    int upsert(BizWaybillFee fee);
}
