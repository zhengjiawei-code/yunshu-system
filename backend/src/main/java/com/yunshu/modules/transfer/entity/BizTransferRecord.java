package com.yunshu.modules.transfer.entity;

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
 * 外转逐票记录，对应 biz_transfer_record。
 * 一票一条：waybill_id 唯一；取消后重转覆盖同一行（record_status 9→0）。
 * 不存金额，外转费/外转送货费只落 biz_waybill_fee（FEE0023/FEE0027）。
 */
@Data
@TableName("biz_transfer_record")
public class BizTransferRecord {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long waybillId;

    private String waybillNo;

    private Long carrierId;

    private String carrierName;

    private String carrierContact;

    private String carrierPhone;

    private String transferNo;

    private String transferRemark;

    private LocalDateTime transferTime;

    /** 0=已转出 1=已签收 9=已取消 */
    private Integer recordStatus;

    private String receiverName;

    private String receiverPhone;

    private String receiverAddress;

    private String goodsName;

    private Integer quantity;

    private BigDecimal weight;

    private BigDecimal volume;

    private String signName;

    private String signIdCard;

    private String signRemark;

    private LocalDateTime signTime;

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
