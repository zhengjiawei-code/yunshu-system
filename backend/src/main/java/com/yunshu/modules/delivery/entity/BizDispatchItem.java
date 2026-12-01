package com.yunshu.modules.delivery.entity;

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
 * 派送任务明细，对应 biz_dispatch_item。
 * 保存运单快照、派送费、送货备注与签收信息，取消后保留历史。
 */
@Data
@TableName("biz_dispatch_item")
public class BizDispatchItem {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long dispatchId;

    private Long waybillId;

    private String waybillNo;

    private BigDecimal dispatchFee;

    /** 派送其他费：与 biz_waybill_fee(FEE0026) 同额 */
    private BigDecimal dispatchOtherFee;

    private String deliveryRemark;

    private String receiverName;

    private String receiverPhone;

    private String receiverAddress;

    private Integer quantity;

    private BigDecimal weight;

    private BigDecimal volume;

    /** 明细状态：0=派送中 1=已签收 9=已取消 */
    private Integer itemStatus;

    private LocalDateTime signTime;

    private String signName;

    private String signIdCard;

    private String signRemark;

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
