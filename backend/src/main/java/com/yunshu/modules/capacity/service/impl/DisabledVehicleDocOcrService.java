package com.yunshu.modules.capacity.service.impl;

import com.yunshu.modules.capacity.service.VehicleDocOcrService;
import com.yunshu.modules.capacity.vo.VehicleOcrResultVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * OCR 禁用实现：不引入第三方依赖、不启外部服务，返回统一“未配置”。
 */
@Slf4j
@Service
public class DisabledVehicleDocOcrService implements VehicleDocOcrService {

    @Value("${yunshu.ocr.enabled:false}")
    private boolean enabled;

    @Override
    public VehicleOcrResultVO recognize(Long fileId) {
        if (enabled) {
            log.warn("yunshu.ocr.enabled=true 但当前未接入 OCR 服务，fileId={}", fileId);
        }
        VehicleOcrResultVO vo = new VehicleOcrResultVO();
        vo.setFileId(fileId);
        vo.setStatus(3);
        vo.setMessage(enabled ? "OCR 服务未接入，暂不可用" : "OCR 未配置");
        return vo;
    }
}
