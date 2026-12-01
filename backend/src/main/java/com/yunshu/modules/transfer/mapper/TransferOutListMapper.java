package com.yunshu.modules.transfer.mapper;

import com.yunshu.modules.delivery.dto.DispatchArrivalDTO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 货物转出列表辅助查询：到站时间取运单最近一段有效配载对应车次目的网点的实际到站时间。
 * 数据权限守卫不允许 WHERE 子查询，子表条件全部下沉到 INNER JOIN 的 ON。
 * 到站时间归属车次（始发网点），调用方需在 DataScopeContext.runAsSystem 中执行。
 */
@Mapper
public interface TransferOutListMapper {

    @Select("""
            <script>
            SELECT tw.waybill_id AS waybill_id, MAX(d.arrive_time) AS arrive_time
            FROM biz_trip_waybill tw
            INNER JOIN biz_trip_dest d ON d.id = tw.trip_dest_id
                                       AND tw.deleted = 0
                                       AND d.deleted = 0
            WHERE waybill_id IN
              <foreach collection="waybillIds" item="id" open="(" separator="," close=")">
                #{id}
              </foreach>
            GROUP BY waybill_id
            </script>
            """)
    List<DispatchArrivalDTO> selectLatestArrival(@Param("waybillIds") List<Long> waybillIds);
}
