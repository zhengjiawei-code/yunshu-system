package com.yunshu.modules.signature.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 取消签收申请，对应 biz_sign_cancel_apply。 */
@Data
@TableName("biz_sign_cancel_apply")
public class BizSignCancelApply {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String applyNo;

    private Long waybillId;

    private String waybillNo;

    /** 签收前状态：100/110/120；历史异常数据可为空 */
    private Integer beforeStatus;

    private String applyReason;

    private Long applyUserId;

    private String applyUserName;

    private LocalDateTime applyTime;

    /** 0=取消审批中 1=已通过 2=已驳回 3=已撤销 */
    private Integer approveStatus;

    private Long approveUserId;

    private String approveUserName;

    private LocalDateTime approveTime;

    private String approveRemark;

    private String approveTip;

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

    /** 列表派生：运单实时状态，非库表列 */
    @TableField(exist = false)
    private Integer status;

    @TableField(exist = false)
    private String statusText;

    @TableField(exist = false)
    private String beforeStatusText;

    @TableField(exist = false)
    private String approveStatusText;
}
