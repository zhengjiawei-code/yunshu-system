package com.yunshu.modules.signature.mapper;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Constants;
import com.yunshu.modules.operation.entity.BizWaybill;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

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
}
