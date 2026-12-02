package com.yunshu.modules.signature.vo;

import com.yunshu.modules.signature.entity.BizSignCancelApply;
import lombok.Data;

import java.util.List;

/** 取消签收申请列表 */
@Data
public class CancelApplyPageVO {

    private List<BizSignCancelApply> data;

    private long total;

    private long page;

    private long pageSize;
}
