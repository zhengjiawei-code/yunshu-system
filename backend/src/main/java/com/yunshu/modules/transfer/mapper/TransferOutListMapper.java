package com.yunshu.modules.transfer.mapper;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Constants;
import com.yunshu.modules.delivery.dto.DispatchArrivalDTO;
import com.yunshu.modules.operation.entity.BizWaybill;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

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
     * 外转费用合计：与列表相同的运单筛选条件通过 QueryWrapper 传入（列名带 w. 前缀），
     * 费用行与运单 JOIN 后在数据库完成聚合，避免先取全部运单 ID 再内存求和。
     */
    @Select("""
            SELECT
              IFNULL(SUM(CASE WHEN f.fee_code = 'FEE0023' THEN f.amount ELSE 0 END), 0) AS transfer_fee,
              IFNULL(SUM(CASE WHEN f.fee_code = 'FEE0027' THEN f.amount ELSE 0 END), 0) AS transfer_delivery_fee
            FROM biz_waybill_fee f
            INNER JOIN biz_waybill w ON w.id = f.waybill_id
            ${ew.customSqlSegment}
            """)
    Map<String, Object> selectTransferFeeSummary(@Param(Constants.WRAPPER) QueryWrapper<BizWaybill> ew);
}
