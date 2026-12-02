package com.yunshu.modules.signature.vo;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/** 取消签收申请提交结果 */
@Data
public class CancelApplyResultVO {

    private int count;

    private List<String> applyNos = new ArrayList<>();
}
