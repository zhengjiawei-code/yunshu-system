package com.yunshu.modules.finance.vo;

import lombok.Data;

import java.util.List;

/** 核销 Tab 费用列定义 */
@Data
public class VerificationTabVO {

    private String key;

    private String label;

    private String group;

    private String entity;

    private Integer billType;

    private Integer businessType;

    private Integer direction;

    private List<FeeColumnVO> columns;

    @Data
    public static class FeeColumnVO {
        private String code;
        private String name;
        private Integer sign;

        public FeeColumnVO() {
        }

        public FeeColumnVO(String code, String name, Integer sign) {
            this.code = code;
            this.name = name;
            this.sign = sign;
        }
    }
}
