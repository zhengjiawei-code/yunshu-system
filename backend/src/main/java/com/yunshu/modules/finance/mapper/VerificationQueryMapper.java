package com.yunshu.modules.finance.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

/**
 * 核销取数：按 Tab 返回“来源单据 + 费用金额 + 三态金额”的聚合行。
 * 结构：主表 LEFT JOIN 核销明细/账单（按 source_type+source_id+fee_code），GROUP BY 单据主键。
 * 只有“全部”Tab 的返款为减项；费用表 Tab 的费用金额通过单行 fee 别名取 MAX，避免与明细行相乘放大。
 */
@Mapper
public interface VerificationQueryMapper {

    List<Map<String, Object>> selectWaybillRows(@Param("tab") String tab,
                                                @Param("codes") List<String> codes,
                                                @Param("maxRows") int maxRows);

    List<Map<String, Object>> selectTripRows(@Param("codes") List<String> codes,
                                             @Param("maxRows") int maxRows);

    List<Map<String, Object>> selectDestRows(@Param("codes") List<String> codes,
                                             @Param("maxRows") int maxRows);

    /** 运单费用基数（INC01-04 取运单字段） */
    Map<String, Object> selectWaybillFeeBase(@Param("waybillId") Long waybillId);

    /** 运单级费用事实行（FEE00xx 取 biz_waybill_fee，按 fee_code 聚合） */
    List<Map<String, Object>> selectWaybillFeeFacts(@Param("waybillId") Long waybillId,
                                                    @Param("codes") List<String> codes);

    /** 运单已发起核销明细（item JOIN 账单，只取运单收付款账单） */
    List<Map<String, Object>> selectWaybillVerifyBills(@Param("waybillId") Long waybillId);
}
