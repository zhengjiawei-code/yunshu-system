package com.yunshu.modules.delivery.mapper;

import com.yunshu.modules.delivery.dto.DispatchArrivalDTO;
import com.yunshu.modules.delivery.dto.DispatchInfoDTO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 派送列表辅助查询。
 * 1. 任务头/明细快照：运单 → 未取消任务中的有效明细；
 * 2. 到站时间：取运单最近一段有效配载对应车次目的网点的实际到站时间。
 * <p>
 * 数据权限守卫不允许 WHERE 子查询，因此所有子表条件都下沉到 INNER JOIN 的 ON。
 * 到站时间归属车次（始发网点），调用方需在 DataScopeContext.runAsSystem 中执行。
 */
@Mapper
public interface DispatchListMapper {

    @Select("""
            <script>
            SELECT i.waybill_id AS waybill_id,
                   i.dispatch_id AS dispatch_id,
                   d.task_status AS task_status,
                   d.vehicle_no AS vehicle_no,
                   d.driver_name AS driver_name,
                   d.driver_phone AS driver_phone,
                   i.item_status AS item_status,
                   i.dispatch_fee AS dispatch_fee,
                   i.dispatch_other_fee AS dispatch_other_fee,
                   i.sign_name AS sign_name,
                   i.sign_time AS sign_time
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
    List<DispatchInfoDTO> selectDispatchInfo(@Param("waybillIds") List<Long> waybillIds);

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

    /**
     * 按到站时间区间取运单 ID，供列表把「车次到站时间」当表头筛选（先查 ID 再 IN 落主查询）。
     * 区间条件全部下沉到 JOIN ON，避免数据权限守卫误判 WHERE 子查询。
     */
    @Select("""
            <script>
            SELECT tw.waybill_id AS waybill_id
            FROM biz_trip_waybill tw
            INNER JOIN biz_trip_dest d ON d.id = tw.trip_dest_id
                                       AND tw.deleted = 0
                                       AND d.deleted = 0
              <if test="start != null">AND d.arrive_time &gt;= #{start}</if>
              <if test="end != null">AND d.arrive_time &lt;= #{end}</if>
            GROUP BY tw.waybill_id
            </script>
            """)
    List<Long> selectWaybillIdsByArriveRange(@Param("start") LocalDateTime start,
                                             @Param("end") LocalDateTime end);
}
