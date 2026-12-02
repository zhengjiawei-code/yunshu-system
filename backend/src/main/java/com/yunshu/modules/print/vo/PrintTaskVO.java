package com.yunshu.modules.print.vo;

import lombok.Data;

import java.util.List;
import java.util.Map;

@Data
public class PrintTaskVO {

    private Long waybillId;

    private String waybillNo;

    private Label label;

    private Receipt receipt;

    @Data
    public static class Label {

        private Integer copies;

        private Integer copyIndex;

        private Integer copyTotal;

        private String barcodeValue;

        private Paper paper;

        private Map<String, Object> fields;
    }

    @Data
    public static class Receipt {

        private Integer copies;

        private Integer paperWidthMm;

        private String title;

        private Boolean footerShow;

        private String footerText;

        private Map<String, Boolean> show;

        private Map<String, Object> fields;

        /** 费用行按前端顺序渲染 */
        private List<FeeRow> feeRows;
    }

    @Data
    public static class Paper {

        private Integer widthMm;

        private Integer heightMm;

        private String orientation;
    }

    @Data
    public static class FeeRow {

        private String label;

        private String value;
    }
}
