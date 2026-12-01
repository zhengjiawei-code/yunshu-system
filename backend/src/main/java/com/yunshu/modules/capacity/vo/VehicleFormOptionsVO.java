package com.yunshu.modules.capacity.vo;

import lombok.Data;

import java.util.List;

/** 车辆表单下拉集合 */
@Data
public class VehicleFormOptionsVO {

    private List<DictOptionVO> categories;

    private List<DictOptionVO> energyTypes;

    private List<DictOptionVO> fleetOwnerships;

    private List<DictOptionVO> usageScopes;

    private List<VehicleModelOptionVO> models;

    private List<DeptOptionVO> depts;
}
