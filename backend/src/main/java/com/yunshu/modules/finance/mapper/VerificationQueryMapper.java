package com.yunshu.modules.finance.mapper;

import com.yunshu.modules.finance.dto.VerificationSqlQuery;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

/**
 * 核销取数：筛选、排序、分页与三态金额聚合全部下推到 SQL。
 * 列表采用两段式：先按条件取当页来源单据 ID，再按 ID 聚合费用/明细，避免整表聚合后回传。
 */
@Mapper
public interface VerificationQueryMapper {

    List<Map<String, Object>> selectWaybillPageIds(@Param("q") VerificationSqlQuery q);

    List<Map<String, Object>> selectWaybillRows(@Param("q") VerificationSqlQuery q);

    long countWaybills(@Param("q") VerificationSqlQuery q);

    Map<String, Object> summaryWaybillAmount(@Param("q") VerificationSqlQuery q);

    /** 运单费用事实类 Tab：一次扫描同时得到条数与金额，避免两次百万行 JOIN */
    Map<String, Object> summaryWaybillFacts(@Param("q") VerificationSqlQuery q);

    Map<String, Object> summaryWaybillItems(@Param("q") VerificationSqlQuery q);

    List<Map<String, Object>> selectTripPageIds(@Param("q") VerificationSqlQuery q);

    List<Map<String, Object>> selectTripRows(@Param("q") VerificationSqlQuery q);

    long countTrips(@Param("q") VerificationSqlQuery q);

    Map<String, Object> summaryTripAmount(@Param("q") VerificationSqlQuery q);

    Map<String, Object> summaryTripItems(@Param("q") VerificationSqlQuery q);

    List<Map<String, Object>> selectDestPageIds(@Param("q") VerificationSqlQuery q);

    List<Map<String, Object>> selectDestRows(@Param("q") VerificationSqlQuery q);

    long countDests(@Param("q") VerificationSqlQuery q);

    Map<String, Object> summaryDestAmount(@Param("q") VerificationSqlQuery q);

    Map<String, Object> summaryDestItems(@Param("q") VerificationSqlQuery q);

    /** 运单费用基数（INC01-04 取运单字段） */
    Map<String, Object> selectWaybillFeeBase(@Param("waybillId") Long waybillId);

    /** 运单级费用事实行（FEE00xx 取 biz_waybill_fee，按 fee_code 聚合） */
    List<Map<String, Object>> selectWaybillFeeFacts(@Param("waybillId") Long waybillId,
                                                    @Param("codes") List<String> codes);

    /** 运单已发起核销明细（item JOIN 账单，只取运单收付款账单） */
    List<Map<String, Object>> selectWaybillVerifyBills(@Param("waybillId") Long waybillId);
}
