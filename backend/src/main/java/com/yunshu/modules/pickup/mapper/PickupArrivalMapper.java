package com.yunshu.modules.pickup.mapper;

import com.yunshu.modules.pickup.dto.PickupArrivalDTO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 客户提货「到站时间」辅助查询。
 * 到站时间归属车次目的网点（biz_trip_dest.arrive_time），不在运单表；
 * 按运单取最近一段有效配载（biz_trip_waybill.deleted=0）对应网点的实际到站时间。
 * 调用方需在 DataScopeContext.runAsSystem 中执行：运单已按数据权限筛过，
 * 车次归属机构通常与末端网点不同，不能再用车次表的数据权限二次过滤。
 * 注意：deleted 条件下沉到 ON，WHERE 只留未限定的 waybill_id——
 * 数据权限守卫会把 WHERE 里带表别名的列误判为子查询而拒绝执行。
 */
@Mapper
public interface PickupArrivalMapper {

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
    List<PickupArrivalDTO> selectLatestArrival(@Param("waybillIds") List<Long> waybillIds);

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
