package com.yunshu.modules.pickup.vo;

import lombok.Data;

import java.util.List;

/** 自提改送货批量结果：逐票返回成功/失败，单票失败不影响其他票 */
@Data
public class PickupToDispatchVO {

    private int successCount;

    private int failCount;

    private List<Item> items;

    @Data
    public static class Item {

        private Long waybillId;

        private String waybillNo;

        private boolean success;

        private String message;
    }
}
