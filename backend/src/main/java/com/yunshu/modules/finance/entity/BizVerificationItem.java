package com.yunshu.modules.finance.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 账单明细（V49；一行 = 一个单据的一个费用项） */
@Data
@TableName("biz_verification_item")
public class BizVerificationItem {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long billId;

    private Long feeId;

    /** 1运单 2车次 3子车次 */
    private Integer sourceType;

    private Long sourceId;

    private String sourceNo;

    private Long tripDestId;

    private Long destDeptId;

    private String destDeptName;

    @TableField(fill = FieldFill.INSERT)
    private Long deptId;

    private Long customerId;

    private String customerName;

    private Integer sourceStatus;

    private String sourceStatusName;

    private String sourceRelateNo;

    private String sourceShipNo;

    private String sourceDestName;

    private String sourceCargo;

    private Long transferId;

    private String transferTaskNo;

    private String transferNo;

    private LocalDateTime transferTime;

    private Integer signStatus;

    private LocalDateTime signTime;

    private String feeCode;

    private String feeName;

    private Integer feeCategory;

    private Integer sign;

    private BigDecimal feeAmount;

    private BigDecimal verifiedBefore;

    private BigDecimal pendingBefore;

    private BigDecimal actualAmount;

    private LocalDateTime verifyTime;

    private LocalDateTime settleTime;

    private String verifyByName;

    private String auditByName;

    private String settleByName;

    /* ---------- 网点对账计算/分摊/勾选快照（V73，仅 bill_type=5 使用） ---------- */

    /** 计算项比例快照(%)：落货分成(RCP01)存该票适用比例，其它费用项为 NULL */
    private BigDecimal calcRatio;

    /** 分摊规则快照：1按重量 2按体积 3按重泡比计费重量；仅分摊项有值 */
    private Integer allocRule;

    /** 分摊来源：承载原费用的子车次 biz_trip_dest.id */
    private Long allocSourceId;

    /** 分摊组原额（该子车次该费用项的原额） */
    private BigDecimal allocSourceTotal;

    /** 本票分摊基数 */
    private BigDecimal allocBase;

    /** 分摊组基数合计 */
    private BigDecimal allocBaseTotal;

    /** 本票分摊占比 = alloc_base / alloc_base_total */
    private BigDecimal allocRatio;

    /** 是否参与本次对账：1参与 0未参与 */
    private Integer included;

    /** 展示用：车次号 / 子车次号（不落库，网点对账详情按 trip_dest_id 回填） */
    @TableField(exist = false)
    private String tripNo;

    @TableField(exist = false)
    private String subTripNo;

    /** 展示用：子车次到车时间（不落库，详情按 trip_dest_id 回填） */
    @TableField(exist = false)
    private LocalDateTime arriveTime;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}
