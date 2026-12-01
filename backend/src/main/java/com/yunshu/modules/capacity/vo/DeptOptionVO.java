package com.yunshu.modules.capacity.vo;

import lombok.Data;

/** 机构下拉项 */
@Data
public class DeptOptionVO {

    private Long id;

    private String deptName;

    private Long parentId;
}
