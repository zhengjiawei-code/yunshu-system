package com.yunshu.modules.finance.mapper;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;
import java.util.Map;

/**
 * 核销发起：锁源单据行 + 锁内复算占用。
 * 锁顺序按来源单据 id 升序，由服务层控制，避免并发死锁。
 */
@Mapper
public interface VerificationSourceMapper {

    @Select("SELECT id, waybill_no, customer_id, customer_name, status, dept_id, "
            + "prepaid_fee, collect_fee, return_fee, monthly_fee, cash_back, owe_back, cod_amount "
            + "FROM biz_waybill WHERE id = #{id} AND deleted = 0 FOR UPDATE")
    Map<String, Object> lockWaybill(@Param("id") Long id);

    @Select("SELECT id, trip_no, trip_name, trip_status, dept_id, "
            + "prepaid_transport_fee, return_transport_fee, prepaid_oil_card_fee "
            + "FROM biz_trip WHERE id = #{id} AND deleted = 0 FOR UPDATE")
    Map<String, Object> lockTrip(@Param("id") Long id);

    @Select("SELECT d.id, d.sub_trip_no, d.dest_dept_id, d.dest_dept_name, d.sub_status, d.dept_id, "
            + "d.arrival_unload_fee, d.arrival_other_fee, d.trip_id, t.trip_no "
            + "FROM biz_trip_dest d JOIN biz_trip t ON t.id = d.trip_id AND t.deleted = 0 "
            + "WHERE d.id = #{id} AND d.deleted = 0 FOR UPDATE")
    Map<String, Object> lockTripDest(@Param("id") Long id);

    /** 车次级费用（FEE0010/11/13）来源事实行；无该行返回 null */
    @Select("SELECT id, amount, dept_id FROM biz_waybill_fee "
            + "WHERE row_type = 1 AND fee_status = 1 AND deleted = 0 "
            + "AND fee_level = 2 AND trip_id = #{tripId} AND trip_dest_id = 0 "
            + "AND fee_code = #{code} FOR UPDATE")
    Map<String, Object> lockTripFee(@Param("tripId") Long tripId, @Param("code") String code);

    /** 子车次到站运输费（FEE0012）来源事实行；无该行返回 null */
    @Select("SELECT id, amount, dept_id FROM biz_waybill_fee "
            + "WHERE row_type = 1 AND fee_status = 1 AND deleted = 0 "
            + "AND fee_level = 3 AND trip_dest_id = #{destId} AND fee_code = #{code} FOR UPDATE")
    Map<String, Object> lockDestFee(@Param("destId") Long destId, @Param("code") String code);

    /** 运单级成本费用（FEE0022/23/26/27）来源事实行；无该行返回 null */
    @Select("SELECT id, amount, dept_id FROM biz_waybill_fee "
            + "WHERE row_type = 1 AND fee_status = 1 AND deleted = 0 "
            + "AND fee_level = 1 AND waybill_id = #{waybillId} AND trip_id = 0 AND trip_dest_id = 0 "
            + "AND fee_code = #{code} FOR UPDATE")
    Map<String, Object> lockWaybillFee(@Param("waybillId") Long waybillId, @Param("code") String code);

    /** 锁内复算：某来源单据某费用项的已核 / 在途占用（必须全量，不受行级数据权限影响，避免漏算导致超核） */
    @InterceptorIgnore(dataPermission = "true")
    @Select("SELECT IFNULL(SUM(CASE WHEN b.audit_status = 1 AND b.settle_status = 1 "
            + "THEN i.actual_amount ELSE 0 END), 0) AS verified, "
            + "IFNULL(SUM(CASE WHEN b.audit_status IN (0,1) AND b.settle_status = 0 "
            + "THEN i.actual_amount ELSE 0 END), 0) AS pending "
            + "FROM biz_verification_item i JOIN biz_verification_bill b ON b.id = i.bill_id AND b.deleted = 0 "
            + "WHERE i.deleted = 0 AND i.source_type = #{sourceType} "
            + "AND i.source_id = #{sourceId} AND i.fee_code = #{feeCode}")
    Map<String, Object> sumOccupied(@Param("sourceType") Integer sourceType,
                                    @Param("sourceId") Long sourceId,
                                    @Param("feeCode") String feeCode);

    /** 账单涉及的全部来源单据（撤销时账单明细已逻辑删除，需先从内存列表取来源） */
    @Select("SELECT DISTINCT source_type, source_id FROM biz_verification_item "
            + "WHERE bill_id = #{billId} AND deleted = 0 ORDER BY source_type, source_id")
    List<Map<String, Object>> selectBillSources(@Param("billId") Long billId);

    /**
     * 按费用编码汇总来源单据的已核 / 核销中金额。
     * 使用锁定读，确保并发账单状态变更后读到最新已提交明细，避免冗余列被旧快照覆盖。
     */
    @InterceptorIgnore(dataPermission = "true")
    @Select("SELECT i.fee_code, "
            + "IFNULL(SUM(CASE WHEN b.audit_status = 1 AND b.settle_status = 1 "
            + "THEN i.actual_amount ELSE 0 END), 0) AS verified, "
            + "IFNULL(SUM(CASE WHEN b.audit_status IN (0,1) AND b.settle_status = 0 "
            + "THEN i.actual_amount ELSE 0 END), 0) AS pending "
            + "FROM biz_verification_item i JOIN biz_verification_bill b ON b.id = i.bill_id AND b.deleted = 0 "
            + "WHERE i.deleted = 0 AND i.source_type = #{sourceType} AND i.source_id = #{sourceId} "
            + "GROUP BY i.fee_code FOR UPDATE")
    List<Map<String, Object>> sumSourceTotals(@Param("sourceType") Integer sourceType,
                                              @Param("sourceId") Long sourceId);

    /* ---------- 只读：详情页取来源单据三态冗余列（列名由服务层白名单拼装，不涉及锁） ---------- */

    @InterceptorIgnore(dataPermission = "true")
    @Select("SELECT IFNULL(${verifiedCol},0) AS verified, IFNULL(${pendingCol},0) AS pending "
            + "FROM biz_waybill WHERE id = #{id} AND deleted = 0")
    Map<String, Object> waybillTripleTotals(@Param("id") Long id,
                                            @Param("verifiedCol") String verifiedCol,
                                            @Param("pendingCol") String pendingCol);

    @InterceptorIgnore(dataPermission = "true")
    @Select("SELECT IFNULL(${verifiedCol},0) AS verified, IFNULL(${pendingCol},0) AS pending "
            + "FROM biz_trip WHERE id = #{id} AND deleted = 0")
    Map<String, Object> tripTripleTotals(@Param("id") Long id,
                                         @Param("verifiedCol") String verifiedCol,
                                         @Param("pendingCol") String pendingCol);

    @InterceptorIgnore(dataPermission = "true")
    @Select("SELECT IFNULL(${verifiedCol},0) AS verified, IFNULL(${pendingCol},0) AS pending "
            + "FROM biz_trip_dest WHERE id = #{id} AND deleted = 0")
    Map<String, Object> destTripleTotals(@Param("id") Long id,
                                         @Param("verifiedCol") String verifiedCol,
                                         @Param("pendingCol") String pendingCol);

    /** 运单自带费用列（INC01–INC04 的费用金额） */
    @InterceptorIgnore(dataPermission = "true")
    @Select("SELECT IFNULL(prepaid_fee,0) AS prepaid_fee, IFNULL(collect_fee,0) AS collect_fee, "
            + "IFNULL(return_fee,0) AS return_fee, IFNULL(monthly_fee,0) AS monthly_fee "
            + "FROM biz_waybill WHERE id = #{id} AND deleted = 0")
    Map<String, Object> waybillFeeColumns(@Param("id") Long id);

    /** 运单级成本费用（FEE0022/23/24/25/26/27/29）当前费用金额 */
    @InterceptorIgnore(dataPermission = "true")
    @Select("SELECT IFNULL(SUM(amount),0) FROM biz_waybill_fee "
            + "WHERE row_type = 1 AND fee_status = 1 AND deleted = 0 "
            + "AND fee_level = 1 AND waybill_id = #{id} AND trip_id = 0 AND trip_dest_id = 0 "
            + "AND fee_code = #{code}")
    java.math.BigDecimal waybillFeeAmount(@Param("id") Long id, @Param("code") String code);

    /** 车次级费用（FEE0010/11/13）当前费用金额 */
    @InterceptorIgnore(dataPermission = "true")
    @Select("SELECT IFNULL(SUM(amount),0) FROM biz_waybill_fee "
            + "WHERE row_type = 1 AND fee_status = 1 AND deleted = 0 "
            + "AND fee_level = 2 AND trip_id = #{id} AND trip_dest_id = 0 "
            + "AND fee_code = #{code}")
    java.math.BigDecimal tripFeeAmount(@Param("id") Long id, @Param("code") String code);

    /** 子车次到站费用（FEE0012/19/20）当前费用金额 */
    @InterceptorIgnore(dataPermission = "true")
    @Select("SELECT IFNULL(SUM(amount),0) FROM biz_waybill_fee "
            + "WHERE row_type = 1 AND fee_status = 1 AND deleted = 0 "
            + "AND fee_level = 3 AND trip_dest_id = #{id} AND fee_code = #{code}")
    java.math.BigDecimal destFeeAmount(@Param("id") Long id, @Param("code") String code);

    /** 冗余列维护：列名由服务层常量白名单生成，单表更新 */
    @InterceptorIgnore(dataPermission = "true")    @Update("<script>UPDATE biz_waybill SET "
            + "<foreach collection='updates' item='u' separator=','>${u.col} = #{u.value}</foreach>"
            + ", update_time = update_time WHERE id = #{id}</script>")
    int updateWaybillTotals(@Param("id") Long id, @Param("updates") List<Map<String, Object>> updates);

    @InterceptorIgnore(dataPermission = "true")
    @Update("<script>UPDATE biz_trip SET "
            + "<foreach collection='updates' item='u' separator=','>${u.col} = #{u.value}</foreach>"
            + ", update_time = update_time WHERE id = #{id}</script>")
    int updateTripTotals(@Param("id") Long id, @Param("updates") List<Map<String, Object>> updates);

    @InterceptorIgnore(dataPermission = "true")
    @Update("<script>UPDATE biz_trip_dest SET "
            + "<foreach collection='updates' item='u' separator=','>${u.col} = #{u.value}</foreach>"
            + ", update_time = update_time WHERE id = #{id}</script>")
    int updateDestTotals(@Param("id") Long id, @Param("updates") List<Map<String, Object>> updates);
}
