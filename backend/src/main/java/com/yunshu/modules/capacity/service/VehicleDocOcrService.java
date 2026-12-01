package com.yunshu.modules.capacity.service;

import com.yunshu.modules.capacity.vo.VehicleOcrResultVO;

/**
 * 证件识别接口位：本期不接 OCR，默认实现固定返回 3=未配置。
 */
public interface VehicleDocOcrService {

    VehicleOcrResultVO recognize(Long fileId);
}
