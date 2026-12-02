package com.yunshu.modules.customer.mapper;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;

/**
 * 客户授信取数：只读核销结果，不写任何核销/运单数据。
 * 已结算金额只认 INC01/INC03/INC04 且审核通过、已结算的核销明细；
 * 未结算金额 = 运单三项应收 - 已结算，核销中（待审核/已审核未结算）仍算占用。
 * 必须跨机构全量统计，不能走数据权限，否则会少算欠款导致超授信开单。
 */
@Mapper
public interface CustomerCreditMapper {

    @InterceptorIgnore(dataPermission = "true")
    @Select("SELECT IFNULL(SUM(GREATEST(w.prepaid_fee - IFNULL(v.inc01, 0), 0)), 0) "
            + "     + IFNULL(SUM(GREATEST(w.return_fee - IFNULL(v.inc03, 0), 0)), 0) "
            + "     + IFNULL(SUM(GREATEST(w.monthly_fee - IFNULL(v.inc04, 0), 0)), 0) "
            + "FROM biz_waybill w "
            + "LEFT JOIN ( "
            + "  SELECT i.source_id, "
            + "         SUM(CASE WHEN i.fee_code = 'INC01' THEN i.actual_amount ELSE 0 END) AS inc01, "
            + "         SUM(CASE WHEN i.fee_code = 'INC03' THEN i.actual_amount ELSE 0 END) AS inc03, "
            + "         SUM(CASE WHEN i.fee_code = 'INC04' THEN i.actual_amount ELSE 0 END) AS inc04 "
            + "  FROM biz_verification_item i "
            + "  JOIN biz_verification_bill b ON b.id = i.bill_id AND b.deleted = 0 "
            + "  WHERE i.deleted = 0 AND i.source_type = 1 "
            + "    AND i.fee_code IN ('INC01','INC03','INC04') "
            + "    AND b.audit_status = 1 AND b.settle_status = 1 "
            + "  GROUP BY i.source_id "
            + ") v ON v.source_id = w.id "
            + "WHERE w.deleted = 0 AND w.is_child = 0 AND w.status <> 90 "
            + "  AND w.customer_id = #{customerId} "
            + "  AND (#{excludeWaybillId} IS NULL OR w.id <> #{excludeWaybillId})")
    BigDecimal sumUnsettled(@Param("customerId") Long customerId,
                            @Param("excludeWaybillId") Long excludeWaybillId);
}
