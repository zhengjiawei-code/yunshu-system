package com.yunshu.modules.capacity.vo;

import lombok.Data;

/** 通用字典项 */
@Data
public class DictOptionVO {

    private Integer value;

    private String label;

    public DictOptionVO() {
    }

    public DictOptionVO(Integer value, String label) {
        this.value = value;
        this.label = label;
    }
}
