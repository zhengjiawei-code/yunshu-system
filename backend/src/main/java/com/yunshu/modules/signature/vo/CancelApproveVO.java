package com.yunshu.modules.signature.vo;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/** 取消签收审批结果 */
@Data
public class CancelApproveVO {

    private int successCount;

    private List<Item> items = new ArrayList<>();

    @Data
    public static class Item {

        private String applyNo;

        private Integer approveResult;

        private String approveText;

        private String approveTip;
    }
}
