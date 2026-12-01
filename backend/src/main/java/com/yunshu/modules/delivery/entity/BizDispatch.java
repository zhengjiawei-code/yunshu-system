package com.yunshu.modules.delivery.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 派送任务主表，对应 biz_dispatch。
 * 不生成送货任务号；派送费只做任务/明细登记，不接费用台账。
 */
@Data
@TableName("biz_dispatch")
public class BizDispatch {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 送货类型：1=专车配送 2=拼车配送 */
    private Integer deliveryType;

    /** 送货车型 */
    private String deliveryVehicleType;

    /** 配送车辆（车牌） */
    private String vehicleNo;

    /** 车辆档案ID；手填车牌时为空。更新时允许显式置空（改为手填） */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Long vehicleId;

    /** 配送司机 */
    private String driverName;

    /** 司机电话 */
    private String driverPhone;

    /** 任务状态：2=派送中 3=派送完成 9=已取消 */
    private Integer taskStatus;

    /** 运单数（冗余） */
    private Integer waybillCount;

    /** 派送费合计（冗余，与 biz_waybill_fee 同口径） */
    private BigDecimal totalDispatchFee;

    /** 派送其他费合计（冗余，与 biz_waybill_fee 同口径） */
    private BigDecimal totalDispatchOtherFee;

    private LocalDateTime dispatchTime;

    private LocalDateTime finishTime;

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
