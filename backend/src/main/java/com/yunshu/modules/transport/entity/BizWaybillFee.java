package com.yunshu.modules.transport.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 统一费用明细表（V42）：一行 = 来源事实 / 分摊结果 / 配载快照。
 * row_type：1=来源事实，2=分摊结果，3=配载快照。
 */
@Data
@TableName("biz_waybill_fee")
public class BizWaybillFee {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 1=来源事实 2=分摊结果 3=配载快照 */
    private Integer rowType;

    /** 1=运单级 2=车次级 3=子车次级 */
    private Integer feeLevel;

    private Long waybillId;

    private String waybillNo;

    private Long tripId;

    private Long tripDestId;

    private Long tripWaybillId;

    private Long parentFeeId;

    private String feeCode;

    private String feeName;

    /** 1=收入 2=成本 3=代收 4=代付 */
    private Integer feeCategory;

    private BigDecimal amount;

    /** 1=有效 2=已失效 */
    private Integer feeStatus;

    private String invalidReason;

    private Boolean profitEnabled;

    private Integer profitDirection;

    private Integer allocMethod;

    private BigDecimal basisValue;

    private BigDecimal basisTotal;

    private BigDecimal allocRatio;

    private Integer sortOrder;

    /** 1=开单/改单 2=装车配载 3=到站卸车 4=派送(挂起) 5=分摊 6=快照 */
    private Integer source;

    private String remark;

    @TableField(fill = FieldFill.INSERT)
    private Long deptId;

    @TableField(fill = FieldFill.INSERT)
    private Long createBy;

    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Long updateBy;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}
