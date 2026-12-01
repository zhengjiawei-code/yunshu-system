package com.yunshu.modules.pickup.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 提货操作追溯表，对应 biz_pickup_record。
 * 一次批量提货生成一条记录，waybill_ids 保存本次提货的全部运单 ID。
 * dept_id 参与数据权限过滤，create_by/update_by 由统一填充器写入。
 */
@Data
@TableName("biz_pickup_record")
public class BizPickupRecord {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 关联运单 ID 列表（逗号分隔） */
    private String waybillIds;

    /** 收货人姓名（冗余快照） */
    private String receiverName;

    /** 收货人电话（冗余快照） */
    private String receiverPhone;

    /** 提货人姓名 */
    private String pickupName;

    /** 提货人身份证号 */
    private String pickupIdCard;

    /** 提货备注 */
    private String pickupRemark;

    /** 提货时间 */
    private LocalDateTime pickupTime;

    /** 操作人 ID */
    private Long operatorId;

    /** 操作人姓名快照 */
    private String operatorName;

    /** 归属机构 */
    @TableField(fill = FieldFill.INSERT)
    private Long deptId;

    @TableField(fill = FieldFill.INSERT)
    private Long createBy;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Long updateBy;

    @TableLogic
    private Integer deleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
