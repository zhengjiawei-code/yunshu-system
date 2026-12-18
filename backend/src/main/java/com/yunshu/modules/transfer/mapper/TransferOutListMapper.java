package com.yunshu.modules.transfer.mapper;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Constants;
import com.yunshu.modules.delivery.dto.DispatchArrivalDTO;
import com.yunshu.modules.operation.entity.BizWaybill;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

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

    /**
     * 外转费用合计：运单筛选条件由 QueryWrapper 生成后放入 JOIN ON（列名带 w. 前缀）。
     * 数据权限校验只允许 WHERE/HAVING 无条件表名引用，因此 ON 中完成全部业务过滤，
     * WHERE 由数据权限拦截器追加机构范围。
     */
    @Select("""
            SELECT
              IFNULL(SUM(CASE WHEN f.fee_code = 'FEE0023' THEN f.amount ELSE 0 END), 0) AS transfer_fee,
              IFNULL(SUM(CASE WHEN f.fee_code = 'FEE0027' THEN f.amount ELSE 0 END), 0) AS transfer_delivery_fee
            FROM biz_waybill_fee f
            INNER JOIN biz_waybill w ON w.id = f.waybill_id AND (${onExtra})
            """)
    Map<String, Object> selectTransferFeeSummary(@Param("onExtra") String onExtra,
                                                 @Param(Constants.WRAPPER) QueryWrapper<BizWaybill> ew);
}
