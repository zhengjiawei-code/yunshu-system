package com.yunshu.modules.delivery.mapper;

import com.yunshu.modules.delivery.dto.DispatchFeeDTO;
import com.yunshu.modules.delivery.dto.DispatchFinalUnitDTO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 派送费用取数（供毛利/费用统计按运单聚合）。
 * 派送费唯一落点为 biz_dispatch_item，未取消任务中的有效明细（派送中/已签收）。
 * 调用方需在系统上下文中执行，费用为成本派生数据，不按操作人数据范围裁剪。
 */
@Mapper
public interface DispatchFeeMapper {

    @Select("""
            <script>
            SELECT i.waybill_id AS waybill_id,
                   i.dispatch_fee AS dispatch_fee,
                   i.dispatch_other_fee AS dispatch_other_fee
            FROM biz_dispatch_item i
            INNER JOIN biz_dispatch d ON d.id = i.dispatch_id
                                     AND d.deleted = 0
                                     AND d.task_status &lt;&gt; 9
            WHERE i.deleted = 0
              AND i.item_status IN (0, 1)
              AND i.waybill_id IN
              <foreach collection="waybillIds" item="id" open="(" separator="," close=")">
                #{id}
              </foreach>
            </script>
            """)
    List<DispatchFeeDTO> selectActiveFees(@Param("waybillIds") List<Long> waybillIds);

    /** 每个运单最后一段配载单元（MAX(id)），派送费只计一次；单表取数，避免数据权限拒绝 WHERE 表别名 */
    @Select("""
            <script>
            SELECT id AS unit_id, waybill_id AS waybill_id, trip_id AS trip_id
            FROM biz_trip_waybill
            WHERE deleted = 0
              AND waybill_id IN
              <foreach collection="waybillIds" item="id" open="(" separator="," close=")">
                #{id}
              </foreach>
            </script>
            """)
    List<DispatchFinalUnitDTO> selectFinalUnitRows(@Param("waybillIds") List<Long> waybillIds);
}
