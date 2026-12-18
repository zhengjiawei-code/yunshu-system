package com.yunshu.modules.capacity.vo;

import lombok.Data;

import java.util.List;

/** 司机表单下拉集合 */
@Data
public class DriverFormOptionsVO {

    private List<DictOptionVO> usageScopes;

    private List<String> vehicleClasses;

    private List<DeptOptionVO> depts;
}
