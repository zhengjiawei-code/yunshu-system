package com.yunshu.modules.print.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yunshu.common.datascope.DataScopeContext;
import com.yunshu.common.exception.BizException;
import com.yunshu.modules.operation.entity.BizWaybill;
import com.yunshu.modules.operation.mapper.BizWaybillMapper;
import com.yunshu.modules.print.dto.ReprintResultRequest;
import com.yunshu.modules.print.dto.ReprintTaskRequest;
import com.yunshu.modules.print.entity.SysPrintMachineConfig;
import com.yunshu.modules.print.entity.SysPrintReprintLog;
import com.yunshu.modules.print.mapper.SysPrintReprintLogMapper;
import com.yunshu.modules.print.vo.PrintConfigVO;
import com.yunshu.modules.print.vo.PrintTaskVO;
import com.yunshu.modules.print.vo.ReprintLogPageVO;
import com.yunshu.modules.print.vo.ReprintTaskVO;
import com.yunshu.modules.system.user.entity.SysUser;
import com.yunshu.modules.system.user.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/** 批量补打：手动份数、逐票留痕、部分失败重试。 */
@Service
@RequiredArgsConstructor
public class PrintReprintService {

    private static final DateTimeFormatter BATCH_FORMAT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final int MAX_BATCH_SIZE = 100;

    private final BizWaybillMapper waybillMapper;
    private final SysPrintReprintLogMapper logMapper;
    private final SysUserMapper userMapper;
    private final PrintConfigService configService;
    private final PrintTaskService taskService;
    private final PrintMachineConfigService machineService;

    @Transactional(rollbackFor = Exception.class)
    public ReprintTaskVO create(ReprintTaskRequest request, String cookieKey) {
        List<Long> ids = request.getWaybillIds() == null ? List.of() : request.getWaybillIds().stream()
                .filter(java.util.Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            throw new BizException("请先勾选运单");
        }
        if (ids.size() > MAX_BATCH_SIZE) {
            throw new BizException("单次最多补打 " + MAX_BATCH_SIZE + " 票");
        }
        Set<String> types = new LinkedHashSet<>();
        if (request.getTypes() != null) {
            request.getTypes().stream().filter(t -> "LABEL".equals(t) || "RECEIPT".equals(t)).forEach(types::add);
        }
        if (types.isEmpty()) {
            throw new BizException("请选择补打类型");
        }
        PrintConfigVO config = configService.get();
        int labelCopies = 0;
        if (types.contains("LABEL")) {
            labelCopies = request.getLabelCopies() == null ? 1 : request.getLabelCopies();
            if (labelCopies < 1 || labelCopies > config.getLabelMaxCopies()) {
                throw new BizException("标签份数需在 1–" + config.getLabelMaxCopies() + " 之间");
            }
        }
        int receiptCopies = 0;
        if (types.contains("RECEIPT")) {
            receiptCopies = request.getReceiptCopies() == null ? 1 : request.getReceiptCopies();
            if (receiptCopies < 1 || receiptCopies > 20) {
                throw new BizException("小票份数需在 1–20 之间");
            }
        }
        SysPrintMachineConfig machine = machineService.resolve(cookieKey, request.getMachineKey(),
                request.getFingerprint(), request.getLodopVersion());
        String labelPrinter = machine.getLabelPrinter();
        String receiptPrinter = machine.getReceiptPrinter();
        if (types.contains("LABEL") && labelPrinter == null) {
            throw new BizException("本机未配置标签打印机，请到「打印机设置」选择标签打印机后重试");
        }
        if (types.contains("RECEIPT") && receiptPrinter == null) {
            throw new BizException("本机未配置小票打印机，请到「打印机设置」选择小票打印机后重试");
        }

        DataScopeContext context = DataScopeContext.current();
        if (context == null || context.getUserId() == null) {
            throw new BizException(401, "登录已失效，请重新登录");
        }
        SysUser operator = userMapper.selectById(context.getUserId());
        String operatorName = operator == null ? "系统" : operator.getRealName();
        String batchNo = "B" + LocalDateTime.now().format(BATCH_FORMAT) + String.format("%02d", ThreadLocalRandom.current().nextInt(100));

        List<ReprintTaskVO.Item> items = new ArrayList<>();
        for (Long waybillId : ids) {
            BizWaybill waybill = waybillMapper.selectById(waybillId);
            if (waybill == null) {
                throw new BizException(403, "存在无权访问的运单，整批已拒绝");
            }
            PrintTaskVO task = taskService.build(waybillId, request.getTemplateId(),
                    types.contains("LABEL") ? labelCopies : null,
                    types.contains("RECEIPT") ? receiptCopies : null);
            for (String type : types) {
                boolean isLabel = "LABEL".equals(type);
                SysPrintReprintLog log = new SysPrintReprintLog();
                log.setBatchNo(batchNo);
                log.setWaybillId(waybill.getId());
                log.setWaybillNo(waybill.getWaybillNo());
                log.setType(type);
                log.setTemplateId(request.getTemplateId());
                log.setTemplateName(isLabel ? null : task.getReceipt().getTitle());
                log.setPrinter(isLabel ? labelPrinter : receiptPrinter);
                log.setCopies(isLabel ? labelCopies : receiptCopies);
                log.setStatus("PENDING");
                log.setOperatorId(context.getUserId());
                log.setOperatorName(operatorName);
                log.setMachineKey(machine.getMachineKey());
                log.setCreateTime(LocalDateTime.now());
                logMapper.insert(log);

                ReprintTaskVO.Item item = new ReprintTaskVO.Item();
                item.setLogId(log.getId());
                item.setWaybillId(waybill.getId());
                item.setWaybillNo(waybill.getWaybillNo());
                item.setType(type);
                item.setCopies(log.getCopies());
                item.setPrinter(log.getPrinter());
                item.setTask(task);
                items.add(item);
            }
        }
        ReprintTaskVO vo = new ReprintTaskVO();
        vo.setBatchNo(batchNo);
        vo.setItems(items);
        return vo;
    }

    @Transactional(rollbackFor = Exception.class)
    public void report(ReprintResultRequest request) {
        if (request.getBatchNo() == null || request.getItems() == null) {
            throw new BizException("补打结果参数不完整");
        }
        DataScopeContext context = DataScopeContext.current();
        for (ReprintResultRequest.Item item : request.getItems()) {
            SysPrintReprintLog log = item.getLogId() == null ? null : logMapper.selectById(item.getLogId());
            if (log == null || !request.getBatchNo().equals(log.getBatchNo())) {
                continue;
            }
            if (context != null && context.getUserId() != null && !context.getUserId().equals(log.getOperatorId())) {
                continue;
            }
            boolean success = "SUCCESS".equalsIgnoreCase(item.getStatus());
            log.setStatus(success ? "SUCCESS" : "FAIL");
            log.setFailReason(success ? null : PrintConfigService.trim(item.getFailReason(), 255));
            log.setUpdateTime(LocalDateTime.now());
            logMapper.updateById(log);
        }
    }

    public ReprintLogPageVO page(Long page, Long pageSize, String batchNo, String waybillNo, String type, String status) {
        long current = page == null || page < 1 ? 1 : page;
        long size = pageSize == null || pageSize < 1 ? 20 : Math.min(pageSize, 200);
        IPage<SysPrintReprintLog> result = logMapper.selectPage(new Page<>(current, size),
                Wrappers.<SysPrintReprintLog>lambdaQuery()
                        .like(batchNo != null && !batchNo.isBlank(), SysPrintReprintLog::getBatchNo, batchNo)
                        .like(waybillNo != null && !waybillNo.isBlank(), SysPrintReprintLog::getWaybillNo, waybillNo)
                        .eq(type != null && !type.isBlank(), SysPrintReprintLog::getType, type)
                        .eq(status != null && !status.isBlank(), SysPrintReprintLog::getStatus, status)
                        .orderByDesc(SysPrintReprintLog::getId));
        ReprintLogPageVO vo = new ReprintLogPageVO();
        vo.setData(result.getRecords());
        vo.setTotal(result.getTotal());
        vo.setPage(result.getCurrent());
        vo.setPageSize(result.getSize());
        return vo;
    }
}
