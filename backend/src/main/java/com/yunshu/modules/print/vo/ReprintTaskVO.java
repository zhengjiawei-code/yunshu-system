package com.yunshu.modules.print.vo;

import lombok.Data;

import java.util.List;

@Data
public class ReprintTaskVO {

    private String batchNo;

    private List<Item> items;

    @Data
    public static class Item {

        private Long logId;

        private Long waybillId;

        private String waybillNo;

        private String type;

        private Integer copies;

        private String printer;

        private PrintTaskVO task;
    }
}
