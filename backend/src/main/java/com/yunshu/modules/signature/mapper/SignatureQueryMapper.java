package com.yunshu.modules.signature.mapper;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Constants;
import com.yunshu.modules.operation.entity.BizWaybill;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 签收列表辅助查询。
 * 数据权限守卫不允许 WHERE 子查询，运单筛选条件全部放进 INNER JOIN 的 ON。
 */
@Mapper
public interface SignatureQueryMapper {

    /**
     * 已签收三项费用合计：派送费 FEE0022 / 外转费 FEE0023 / 外转送货费 FEE0027。
     * 与 FeeLedgerService#waybillDirectCosts 同口径：row_type=1、fee_level=1、fee_status=1。
     */
    @Select("""
            SELECT
              IFNULL(SUM(CASE WHEN f.fee_code = 'FEE0022' THEN f.amount ELSE 0 END), 0) AS dispatch_fee,
              IFNULL(SUM(CASE WHEN f.fee_code = 'FEE0023' THEN f.amount ELSE 0 END), 0) AS transfer_fee,
              IFNULL(SUM(CASE WHEN f.fee_code = 'FEE0027' THEN f.amount ELSE 0 END), 0) AS transfer_delivery_fee
            FROM biz_waybill_fee f
            INNER JOIN biz_waybill w ON w.id = f.waybill_id AND (${onExtra})
            """)
    Map<String, Object> selectSignFeeSummary(@Param("onExtra") String onExtra,
                                             @Param(Constants.WRAPPER) QueryWrapper<BizWaybill> ew);

    /**
     * 按到货时间区间取运单 ID，供列表把「车次目的网点到货时间」当表头筛选（先查 ID 再 IN 落主查询）。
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
