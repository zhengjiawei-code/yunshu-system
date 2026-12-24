package com.yunshu.modules.finance.recon.mapper;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.yunshu.modules.finance.recon.dto.BranchReconQuery;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

/**
 * 网点对账取数（README §3.1 / §3.2 / §6.1）。
 * <p>
 * 口径要点：
 * <ol>
 *   <li>可对账门槛 {@code biz_trip_dest.sub_status = 40 完成卸车}；</li>
 *   <li>对手方只限末端网点（{@code dept_type=5}），SQL 内连接过滤，分拨中心不查出；结算方式未配置按一票一议处理；</li>
 *   <li>金额一律读事实：运单字段 / 运单费用行 / 子车次费用行；占用读已有账单明细；</li>
 *   <li>行级数据范围由服务层显式拼条件（总部全量、分公司管理范围、网点只看本网点），
 *       故本 Mapper 统一 {@code @InterceptorIgnore}，避免与拦截器重复过滤。</li>
 * </ol>
 */
@Mapper
public interface BranchReconMapper {

    /** 可对账子车次行（分页前全量，由服务层计算状态后再分页） */
    @InterceptorIgnore(dataPermission = "true")
    @Select("<script>"
            + "SELECT d.id AS tripDestId, d.trip_id AS tripId, t.trip_no AS tripNo, t.trip_name AS tripName, d.sub_trip_no AS subTripNo, "
            + "d.dest_dept_id AS destDeptId, d.dest_dept_name AS destDeptName, d.arrive_time AS arriveTime, "
            + "d.unload_time AS unloadTime, d.sub_status AS subStatus, t.alloc_method AS allocMethod, "
            + "t.dept_id AS tripDeptId, dept.settle_mode AS settleMode, dept.settle_ratio AS settleRatio, "
            + "dept.landing_share_formula_id AS landingShareFormulaId "
            + "FROM biz_trip_dest d "
            + "JOIN biz_trip t ON t.id = d.trip_id AND t.deleted = 0 "
            + "JOIN sys_dept dept ON dept.id = d.dest_dept_id AND dept.deleted = 0 "
            + " AND dept.dept_type = 5 AND dept.status = 1 "
            + "WHERE d.deleted = 0 AND d.sub_status = 40 "
            + "<if test='q.destDeptIds != null and q.destDeptIds.size() > 0'>"
            + " AND d.dest_dept_id IN <foreach collection='q.destDeptIds' item='id' open='(' separator=',' close=')'>#{id}</foreach>"
            + "</if>"
            + "<if test='q.onlyDestDeptId != null'> AND d.dest_dept_id = #{q.onlyDestDeptId}</if>"
            + "<if test='q.scopeDeptIds != null'>"
            + " AND t.dept_id IN <foreach collection='q.scopeDeptIds' item='id' open='(' separator=',' close=')'>#{id}</foreach>"
            + "</if>"
            + "<if test='q.tripNo != null and q.tripNo != \"\"'> AND (t.trip_no LIKE CONCAT('%', #{q.tripNo}, '%') OR d.sub_trip_no LIKE CONCAT('%', #{q.tripNo}, '%'))</if>"
            + "<if test='q.arriveFrom != null'> AND d.arrive_time &gt;= #{q.arriveFrom}</if>"
            + "<if test='q.arriveTo != null'> AND d.arrive_time &lt;= #{q.arriveTo}</if>"
            + "<if test='q.waybillNo != null and q.waybillNo != \"\"'>"
            + " AND EXISTS (SELECT 1 FROM biz_trip_waybill tw WHERE tw.trip_dest_id = d.id AND tw.deleted = 0"
            + " AND tw.waybill_no LIKE CONCAT('%', #{q.waybillNo}, '%'))"
            + "</if>"
            + " ORDER BY d.arrive_time DESC, d.id DESC"
            + "</script>")
    List<Map<String, Object>> selectDestRows(@Param("q") BranchReconQuery q);

    /** 指定子车次（试算 / 发起 / 下列表） */
    @InterceptorIgnore(dataPermission = "true")
    @Select("<script>"
            + "SELECT d.id AS tripDestId, d.trip_id AS tripId, t.trip_no AS tripNo, t.trip_name AS tripName, d.sub_trip_no AS subTripNo, "
            + "d.dest_dept_id AS destDeptId, d.dest_dept_name AS destDeptName, d.arrive_time AS arriveTime, "
            + "d.unload_time AS unloadTime, d.sub_status AS subStatus, t.alloc_method AS allocMethod, "
            + "t.dept_id AS tripDeptId, dept.settle_mode AS settleMode, dept.settle_ratio AS settleRatio, "
            + "dept.landing_share_formula_id AS landingShareFormulaId "
            + "FROM biz_trip_dest d "
            + "JOIN biz_trip t ON t.id = d.trip_id AND t.deleted = 0 "
            + "JOIN sys_dept dept ON dept.id = d.dest_dept_id AND dept.deleted = 0 "
            + "WHERE d.deleted = 0 AND d.id IN "
            + "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>"
            + " ORDER BY d.id"
            + "</script>")
    List<Map<String, Object>> selectDestRowsByIds(@Param("ids") List<Long> ids);

    /** 子车次下的配载单元 + 运单事实（到付 / 客户 / 状态） */
    @InterceptorIgnore(dataPermission = "true")
    @Select("<script>"
            + "SELECT tw.id AS unitId, tw.trip_dest_id AS tripDestId, tw.trip_id AS tripId, tw.waybill_id AS waybillId, "
            + "tw.waybill_no AS waybillNo, tw.customer_name AS customerName, tw.weight AS weight, tw.volume AS volume, "
            + "tw.landing_share AS landingShare, tw.landing_share_ratio AS landingShareRatio, "
            + "tw.landing_share_formula_id AS landingShareFormulaId, "
            + "tw.landing_share_formula_ver AS landingShareFormulaVer, "
            + "tw.landing_share_status AS landingShareStatus, "
            + "w.id AS wId, w.status AS waybillStatus, w.collect_fee AS collectFee, w.customer_id AS customerId, "
            + "w.sign_time AS signTime "
            + "FROM biz_trip_waybill tw "
            + "LEFT JOIN biz_waybill w ON w.id = tw.waybill_id AND w.deleted = 0 "
            + "WHERE tw.deleted = 0 AND tw.trip_dest_id IN "
            + "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>"
            + " ORDER BY tw.trip_dest_id, tw.waybill_no, tw.id"
            + "</script>")
    List<Map<String, Object>> selectUnitRows(@Param("ids") List<Long> tripDestIds);

    /** 运单级费用事实（FEE0029/22/26/23/27）：按运单 + 费用项聚合 */
    @InterceptorIgnore(dataPermission = "true")
    @Select("<script>"
            + "SELECT waybill_id AS waybillId, fee_code AS feeCode, IFNULL(SUM(amount),0) AS amount "
            + "FROM biz_waybill_fee WHERE deleted = 0 AND row_type = 1 AND fee_status = 1 AND fee_level = 1 "
            + "AND trip_id = 0 AND trip_dest_id = 0 AND waybill_id IN "
            + "<foreach collection='waybillIds' item='id' open='(' separator=',' close=')'>#{id}</foreach>"
            + " AND fee_code IN <foreach collection='codes' item='c' open='(' separator=',' close=')'>#{c}</foreach>"
            + " GROUP BY waybill_id, fee_code"
            + "</script>")
    List<Map<String, Object>> selectWaybillFeeFacts(@Param("waybillIds") List<Long> waybillIds,
                                                   @Param("codes") List<String> codes);

    /** 子车次费用原额（FEE0012/19/20，读有效费用行，不读汇总缓存列） */
    @InterceptorIgnore(dataPermission = "true")
    @Select("<script>"
            + "SELECT trip_dest_id AS tripDestId, fee_code AS feeCode, IFNULL(SUM(amount),0) AS amount "
            + "FROM biz_waybill_fee WHERE deleted = 0 AND row_type = 1 AND fee_status = 1 AND fee_level = 3 "
            + "AND trip_dest_id IN "
            + "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>"
            + " AND fee_code IN <foreach collection='codes' item='c' open='(' separator=',' close=')'>#{c}</foreach>"
            + " GROUP BY trip_dest_id, fee_code"
            + "</script>")
    List<Map<String, Object>> selectDestFeeAmounts(@Param("ids") List<Long> tripDestIds,
                                                   @Param("codes") List<String> codes);

    /**
     * 运单级费用占用（核销中 / 已核销 / 已对账）：按运单 + 费用项聚合。
     * 核销与对账明细都写 source_type=1，故这里统一统计，天然互斥。
     */
    @InterceptorIgnore(dataPermission = "true")
    @Select("<script>"
            + "SELECT i.source_id AS waybillId, i.fee_code AS feeCode, IFNULL(SUM(i.actual_amount),0) AS amount "
            + "FROM biz_verification_item i JOIN biz_verification_bill b ON b.id = i.bill_id AND b.deleted = 0 "
            + "WHERE i.deleted = 0 AND i.source_type = 1 AND b.audit_status IN (0,1) "
            + "AND i.source_id IN <foreach collection='waybillIds' item='id' open='(' separator=',' close=')'>#{id}</foreach>"
            + " AND i.fee_code IN <foreach collection='codes' item='c' open='(' separator=',' close=')'>#{c}</foreach>"
            + " GROUP BY i.source_id, i.fee_code"
            + "</script>")
    List<Map<String, Object>> selectWaybillOccupied(@Param("waybillIds") List<Long> waybillIds,
                                                   @Param("codes") List<String> codes);

    /**
     * 到站三项占用：子车次级（核销 source_type=3）+ 对账分摊（明细 alloc_source_id）。
     * 两者都是「这笔到站费已经被别的账单拿走」，必须一起扣减。
     */
    @InterceptorIgnore(dataPermission = "true")
    @Select("<script>"
            + "SELECT x.tripDestId AS tripDestId, x.feeCode AS feeCode, IFNULL(SUM(x.amount),0) AS amount FROM ("
            + "  SELECT i.source_id AS tripDestId, i.fee_code AS feeCode, i.actual_amount AS amount "
            + "  FROM biz_verification_item i JOIN biz_verification_bill b ON b.id = i.bill_id AND b.deleted = 0 "
            + "  WHERE i.deleted = 0 AND i.source_type = 3 AND b.audit_status IN (0,1) "
            + "   AND i.source_id IN <foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>"
            + "   AND i.fee_code IN <foreach collection='codes' item='c' open='(' separator=',' close=')'>#{c}</foreach>"
            + "  UNION ALL "
            + "  SELECT i.alloc_source_id AS tripDestId, i.fee_code AS feeCode, i.actual_amount AS amount "
            + "  FROM biz_verification_item i JOIN biz_verification_bill b ON b.id = i.bill_id AND b.deleted = 0 "
            + "  WHERE i.deleted = 0 AND i.alloc_source_id IS NOT NULL AND b.audit_status IN (0,1) "
            + "   AND i.alloc_source_id IN <foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>"
            + "   AND i.fee_code IN <foreach collection='codes' item='c' open='(' separator=',' close=')'>#{c}</foreach>"
            + ") x GROUP BY x.tripDestId, x.feeCode"
            + "</script>")
    List<Map<String, Object>> selectDestOccupied(@Param("ids") List<Long> tripDestIds,
                                                 @Param("codes") List<String> codes);

    /**
     * 子车次已生成的对账账单（按明细 trip_dest_id 反查，一张账单可覆盖多个子车次）。
     * netAmount 必须按「本子车次明细」聚合，不能直接取账单 net_amount：
     * 一张账单覆盖多个子车次时，账单净额是全部子车次之和，回填到每一行会重复统计。
     */
    @InterceptorIgnore(dataPermission = "true")
    @Select("<script>"
            + "SELECT x.tripDestId AS tripDestId, b.id AS billId, b.bill_no AS billNo, "
            + "b.audit_status AS auditStatus, b.settle_status AS settleStatus, x.netAmount AS netAmount, "
            + "b.create_time AS createTime "
            + "FROM (SELECT i.trip_dest_id AS tripDestId, i.bill_id AS billId, "
            + "      IFNULL(SUM(CASE WHEN i.sign = 2 THEN -i.actual_amount ELSE i.actual_amount END), 0) AS netAmount "
            + "      FROM biz_verification_item i "
            + "      WHERE i.deleted = 0 AND i.trip_dest_id IN "
            + "      <foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>"
            + "      GROUP BY i.trip_dest_id, i.bill_id) x "
            + "JOIN biz_verification_bill b ON b.id = x.billId AND b.deleted = 0 AND b.bill_type = 5 "
            + "ORDER BY b.id DESC"
            + "</script>")
    List<Map<String, Object>> selectReconBills(@Param("ids") List<Long> tripDestIds);

    /** 逐票对账账单引用与净额（按票+账单聚合，下列表的状态/账单号/三态金额必须按票取） */
    @InterceptorIgnore(dataPermission = "true")
    @Select("<script>"
            + "SELECT i.source_id AS waybillId, b.id AS billId, b.bill_no AS billNo, b.audit_status AS auditStatus, "
            + "IFNULL(SUM(CASE WHEN i.sign = 2 THEN -i.actual_amount ELSE i.actual_amount END), 0) AS netAmount "
            + "FROM biz_verification_item i JOIN biz_verification_bill b ON b.id = i.bill_id AND b.deleted = 0 "
            + "WHERE i.deleted = 0 AND i.source_type = 1 AND b.bill_type = 5 "
            + "AND i.source_id IN "
            + "<foreach collection='waybillIds' item='id' open='(' separator=',' close=')'>#{id}</foreach>"
            + " GROUP BY i.source_id, b.id, b.bill_no, b.audit_status"
            + " ORDER BY b.id DESC"
            + "</script>")
    List<Map<String, Object>> selectWaybillBills(@Param("waybillIds") List<Long> waybillIds);

    /** 锁子车次行（发起事务内防并发；只锁 biz_trip_dest，不连带锁 sys_dept） */
    @InterceptorIgnore(dataPermission = "true")
    @Select("<script>"
            + "SELECT id AS tripDestId, sub_status AS subStatus FROM biz_trip_dest "
            + "WHERE deleted = 0 AND id IN "
            + "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>"
            + " ORDER BY id FOR UPDATE"
            + "</script>")
    List<Map<String, Object>> lockDestRows(@Param("ids") List<Long> tripDestIds);
}
