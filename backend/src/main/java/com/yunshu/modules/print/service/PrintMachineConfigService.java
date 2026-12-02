package com.yunshu.modules.print.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.yunshu.common.datascope.DataScopeContext;
import com.yunshu.common.exception.BizException;
import com.yunshu.modules.print.dto.MachineConfigSaveRequest;
import com.yunshu.modules.print.entity.SysPrintMachineConfig;
import com.yunshu.modules.print.mapper.SysPrintMachineConfigMapper;
import com.yunshu.modules.print.vo.MachineConfigVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 机器识别全部后端自动：cookie 快路径 → 指纹 → 新建。
 * 页面不返回 machine_key / 指纹 / 编号，只返回打印机名与检测状态。
 */
@Service
@RequiredArgsConstructor
public class PrintMachineConfigService {

    private final SysPrintMachineConfigMapper mapper;

    public SysPrintMachineConfig resolve(String cookieKey, String fingerprint, String lodopVersion) {
        if (cookieKey != null && !cookieKey.isBlank()) {
            SysPrintMachineConfig byKey = mapper.selectOne(Wrappers.<SysPrintMachineConfig>lambdaQuery()
                    .eq(SysPrintMachineConfig::getMachineKey, cookieKey)
                    .last("LIMIT 1"));
            if (byKey != null) {
                return touch(byKey, fingerprint, lodopVersion);
            }
        }
        if (fingerprint != null && !fingerprint.isBlank()) {
            List<SysPrintMachineConfig> matches = mapper.selectList(Wrappers.<SysPrintMachineConfig>lambdaQuery()
                    .eq(SysPrintMachineConfig::getMachineFingerprint, fingerprint)
                    .orderByDesc(SysPrintMachineConfig::getLastSeenTime)
                    .last("LIMIT 5"));
            if (!matches.isEmpty()) {
                return touch(matches.get(0), fingerprint, lodopVersion);
            }
        }
        return create(fingerprint, lodopVersion);
    }

    public MachineConfigVO toVO(SysPrintMachineConfig config, List<String> printers) {
        MachineConfigVO vo = new MachineConfigVO();
        vo.setLabelPrinter(config.getLabelPrinter());
        vo.setReceiptPrinter(config.getReceiptPrinter());
        vo.setManifestPrinter(config.getManifestPrinter());
        List<String> list = printers == null ? List.of() : printers;
        vo.setDetected(!list.isEmpty());
        List<String> missing = new ArrayList<>();
        if (!list.isEmpty()) {
            if (config.getLabelPrinter() != null && !list.contains(config.getLabelPrinter())) {
                missing.add(config.getLabelPrinter());
            }
            if (config.getReceiptPrinter() != null && !list.contains(config.getReceiptPrinter())) {
                missing.add(config.getReceiptPrinter());
            }
            if (config.getManifestPrinter() != null && !list.contains(config.getManifestPrinter())) {
                missing.add(config.getManifestPrinter());
            }
        }
        vo.setMissingPrinters(missing);
        return vo;
    }

    @Transactional(rollbackFor = Exception.class)
    public SysPrintMachineConfig save(String cookieKey, MachineConfigSaveRequest request) {
        String labelPrinter = PrintConfigService.trim(request.getLabelPrinter(), 128);
        String receiptPrinter = PrintConfigService.trim(request.getReceiptPrinter(), 128);
        String manifestPrinter = PrintConfigService.trim(request.getManifestPrinter(), 128);
        if (labelPrinter == null && receiptPrinter == null && manifestPrinter == null) {
            throw new BizException("请至少选择一种打印机（标签/小票/清单）");
        }
        List<String> printers = request.getPrinters();
        requireOnMachine(printers, labelPrinter, "标签打印机");
        requireOnMachine(printers, receiptPrinter, "小票打印机");
        requireOnMachine(printers, manifestPrinter, "清单打印机");

        SysPrintMachineConfig config = resolve(cookieKey, request.getFingerprint(), request.getLodopVersion());
        config.setLabelPrinter(labelPrinter);
        config.setReceiptPrinter(receiptPrinter);
        config.setManifestPrinter(manifestPrinter);
        config.setUpdateBy(currentUserId());
        config.setUpdateTime(LocalDateTime.now());
        mapper.updateById(config);
        return config;
    }

    /** 只校验已选择的类型：未选择的允许为空，实际用到时由开单/补打入口提示去配置。 */
    private void requireOnMachine(List<String> printers, String printer, String label) {
        if (printer != null && printers != null && !printers.contains(printer)) {
            throw new BizException(label + "不在本机，请重新选择");
        }
    }

    private SysPrintMachineConfig touch(SysPrintMachineConfig config, String fingerprint, String lodopVersion) {
        SysPrintMachineConfig update = new SysPrintMachineConfig();
        update.setId(config.getId());
        update.setLastSeenTime(LocalDateTime.now());
        if (fingerprint != null && !fingerprint.isBlank()) {
            update.setMachineFingerprint(fingerprint);
            config.setMachineFingerprint(fingerprint);
        }
        if (lodopVersion != null && !lodopVersion.isBlank()) {
            update.setLodopVersion(lodopVersion);
            config.setLodopVersion(lodopVersion);
        }
        mapper.updateById(update);
        return config;
    }

    private SysPrintMachineConfig create(String fingerprint, String lodopVersion) {
        SysPrintMachineConfig config = new SysPrintMachineConfig();
        config.setMachineKey(UUID.randomUUID().toString());
        config.setMachineFingerprint(PrintConfigService.trim(fingerprint, 64));
        config.setMachineName("本机-" + config.getMachineKey().substring(0, 8));
        config.setLodopVersion(PrintConfigService.trim(lodopVersion, 32));
        config.setFirstSeenTime(LocalDateTime.now());
        config.setLastSeenTime(LocalDateTime.now());
        config.setCreateTime(LocalDateTime.now());
        config.setUpdateBy(currentUserId());
        config.setUpdateTime(LocalDateTime.now());
        mapper.insert(config);
        return config;
    }

    private Long currentUserId() {
        DataScopeContext context = DataScopeContext.current();
        return context == null ? null : context.getUserId();
    }
}
