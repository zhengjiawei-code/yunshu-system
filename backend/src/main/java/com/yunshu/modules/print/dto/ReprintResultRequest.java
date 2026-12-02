package com.yunshu.modules.print.dto;

import lombok.Data;

import java.util.List;

/** 前端打印完成后回传逐票结果。 */
@Data
public class ReprintResultRequest {

    private String batchNo;

    private List<Item> items;

    @Data
    public static class Item {

        private Long logId;

        private String status;

        private String failReason;
    }
}
