package com.yunshu.modules.system.carrier.service;

import com.yunshu.modules.system.carrier.dto.CarrierQuery;
import com.yunshu.modules.system.carrier.dto.CarrierSaveRequest;
import com.yunshu.modules.system.carrier.vo.CarrierPageVO;
import com.yunshu.modules.system.carrier.vo.CarrierVO;

import java.util.List;

public interface SysCarrierService {

    CarrierPageVO page(CarrierQuery query);

    /** 导出用：按当前筛选返回管理范围内全部记录（不分页） */
    List<CarrierVO> listAll(CarrierQuery query);

    List<CarrierVO> options();

    CarrierVO detail(Long id);

    Long create(CarrierSaveRequest request);

    void update(Long id, CarrierSaveRequest request);

    void delete(Long id);
}
