package com.yunshu.modules.print.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.yunshu.common.exception.BizException;
import com.yunshu.modules.operation.entity.BizWaybill;
import com.yunshu.modules.operation.entity.BizWaybillRouteNode;
import com.yunshu.modules.operation.mapper.BizWaybillMapper;
import com.yunshu.modules.operation.mapper.BizWaybillRouteNodeMapper;
import com.yunshu.modules.print.vo.PrintConfigVO;
import com.yunshu.modules.print.vo.PrintTaskVO;
import com.yunshu.modules.print.vo.PrintTemplateVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 组装标签/小票打印数据；后端只给数据，前端统一生成 C-Lodop HTML。 */
@Service
@RequiredArgsConstructor
public class PrintTaskService {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final BizWaybillMapper waybillMapper;
    private final BizWaybillRouteNodeMapper routeNodeMapper;
    private final PrintConfigService configService;
    private final PrintTemplateService templateService;

    public PrintTaskVO build(Long waybillId, Long templateId, Integer labelCopies, Integer receiptCopies) {
        BizWaybill waybill = waybillId == null ? null : waybillMapper.selectById(waybillId);
        if (waybill == null) {
            throw new BizException(403, "无权访问该运单");
        }
        PrintConfigVO config = configService.get();
        BizWaybillRouteNode firstNode = routeNodeMapper.selectOne(Wrappers.<BizWaybillRouteNode>lambdaQuery()
                .eq(BizWaybillRouteNode::getWaybillId, waybillId)
                .orderByAsc(BizWaybillRouteNode::getSeq)
                .last("LIMIT 1"));

        PrintTaskVO vo = new PrintTaskVO();
        vo.setWaybillId(waybill.getId());
        vo.setWaybillNo(waybill.getWaybillNo());
        vo.setLabel(buildLabel(waybill, firstNode, config, labelCopies));
        vo.setReceipt(buildReceipt(waybill, templateId, receiptCopies, config));
        return vo;
    }

    private PrintTaskVO.Label buildLabel(BizWaybill waybill, BizWaybillRouteNode firstNode,
                                         PrintConfigVO config, Integer labelCopies) {
        int max = config.getLabelMaxCopies() == null ? 50 : config.getLabelMaxCopies();
        int copies = labelCopies == null
                ? Math.min(Math.max(1, nz(waybill.getQuantity())), max)
                : Math.max(1, Math.min(max, labelCopies));

        PrintTaskVO.Label label = new PrintTaskVO.Label();
        label.setCopies(copies);
        label.setCopyIndex(1);
        label.setCopyTotal(copies);
        label.setBarcodeValue(waybill.getWaybillNo() + "-1");

        PrintTaskVO.Paper paper = new PrintTaskVO.Paper();
        paper.setWidthMm(config.getLabelWidthMm());
        paper.setHeightMm(config.getLabelHeightMm());
        paper.setOrientation(config.getLabelOrientation());
        label.setPaper(paper);

        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("warehouseArea", firstNode == null ? "" : nullToEmpty(firstNode.getWarehouseArea()));
        fields.put("destHubName", nullToEmpty(waybill.getDestHubName()));
        fields.put("dest", destText(waybill));
        fields.put("goodsName", nullToEmpty(waybill.getGoodsName()));
        fields.put("weight", decimal(waybill.getWeight()));
        fields.put("volume", decimal(waybill.getVolume()));
        fields.put("quantity", nz(waybill.getQuantity()));
        fields.put("senderName", nullToEmpty(waybill.getSenderName()));
        fields.put("senderPhone", maskPhone(waybill.getSenderPhone()));
        fields.put("deptName", nullToEmpty(waybill.getDeptName()));
        fields.put("receiverName", nullToEmpty(waybill.getReceiverName()));
        fields.put("receiverPhone", maskPhone(waybill.getReceiverPhone()));
        fields.put("receiverAddress", nullToEmpty(waybill.getReceiverAddress()));
        fields.put("routeType", routeType(waybill.getRouteEndType()));
        fields.put("deliveryMethod", deliveryMethod(waybill.getDeliveryMethod()));
        fields.put("relatedNo", nullToEmpty(waybill.getRelatedNo()));
        fields.put("waybillNo", nullToEmpty(waybill.getWaybillNo()));
        fields.put("companyName", config.getCompanyName() == null ? "" : config.getCompanyName());
        fields.put("logoUrl", config.getLogoUrl() == null ? "" : config.getLogoUrl());
        fields.put("createTime", waybill.getCreateTime() == null ? "" : waybill.getCreateTime().format(TIME_FORMAT));
        fields.put("remark", nullToEmpty(waybill.getRemark()));
        label.setFields(fields);
        return label;
    }

    private PrintTaskVO.Receipt buildReceipt(BizWaybill waybill, Long templateId, Integer receiptCopies,
                                             PrintConfigVO config) {
        PrintTemplateVO template = templateId == null
                ? templateService.effective().getTemplate()
                : templateService.toVO(templateService.requireVisible(templateId));

        PrintTaskVO.Receipt receipt = new PrintTaskVO.Receipt();
        receipt.setCopies(Math.max(1, Math.min(20, receiptCopies == null ? 1 : receiptCopies)));
        receipt.setPaperWidthMm(template.getPaperWidthMm());
        receipt.setTitle(template.getTitle());
        receipt.setFooterShow(template.getFooterShow());
        receipt.setFooterText(template.getFooterText());
        receipt.setShow(template.getShow());

        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("waybillNo", nullToEmpty(waybill.getWaybillNo()));
        fields.put("relatedNo", nullToEmpty(waybill.getRelatedNo()));
        fields.put("dest", destText(waybill));
        fields.put("destHubName", nullToEmpty(waybill.getDestHubName()));
        fields.put("senderName", nullToEmpty(waybill.getSenderName()));
        fields.put("senderPhone", maskPhone(waybill.getSenderPhone()));
        fields.put("receiverName", nullToEmpty(waybill.getReceiverName()));
        fields.put("receiverPhone", maskPhone(waybill.getReceiverPhone()));
        fields.put("receiverAddress", nullToEmpty(waybill.getReceiverAddress()));
        fields.put("goodsName", nullToEmpty(waybill.getGoodsName()));
        fields.put("quantity", nz(waybill.getQuantity()));
        fields.put("weight", decimal(waybill.getWeight()));
        fields.put("volume", decimal(waybill.getVolume()));
        fields.put("payMethod", payMethod(waybill.getPayMethod()));
        fields.put("freightFee", money(waybill.getFreightFee()));
        fields.put("deliveryFee", money(waybill.getDeliveryFee()));
        fields.put("totalFee", money(waybill.getTotalFee()));
        fields.put("codAmount", money(waybill.getCodAmount()));
        fields.put("collectTotal", money(sum(waybill.getCollectFee(), waybill.getCodAmount())));
        fields.put("waitNotice", Integer.valueOf(1).equals(waybill.getWaitNotice()) ? "是" : "否");
        fields.put("receiptCount", nz(waybill.getReceiptCount()));
        fields.put("remark", nullToEmpty(waybill.getRemark()));
        fields.put("hotline", config.getHotline() == null ? "" : config.getHotline());
        fields.put("companyName", config.getCompanyName() == null ? "" : config.getCompanyName());
        fields.put("logoUrl", config.getLogoUrl() == null ? "" : config.getLogoUrl());
        fields.put("createTime", waybill.getCreateTime() == null ? "" : waybill.getCreateTime().format(TIME_FORMAT));
        receipt.setFields(fields);

        List<PrintTaskVO.FeeRow> feeRows = new ArrayList<>();
        addFee(feeRows, "运费", waybill.getFreightFee());
        addFee(feeRows, "送货费", waybill.getDeliveryFee());
        addFee(feeRows, "代收货款", waybill.getCodAmount());
        addFee(feeRows, "到付合计", sum(waybill.getCollectFee(), waybill.getCodAmount()));
        receipt.setFeeRows(feeRows);
        return receipt;
    }

    private void addFee(List<PrintTaskVO.FeeRow> rows, String label, BigDecimal value) {
        if (value == null || value.compareTo(BigDecimal.ZERO) == 0) {
            return;
        }
        PrintTaskVO.FeeRow row = new PrintTaskVO.FeeRow();
        row.setLabel(label);
        row.setValue(money(value));
        rows.add(row);
    }

    private String destText(BizWaybill waybill) {
        StringBuilder sb = new StringBuilder();
        append(sb, waybill.getDestProvinceName());
        append(sb, waybill.getDestCityName());
        append(sb, waybill.getDestDistrictName());
        return sb.length() == 0 ? nullToEmpty(waybill.getDestName()) : sb.toString();
    }

    private void append(StringBuilder sb, String text) {
        if (text == null || text.isBlank()) {
            return;
        }
        if (sb.length() > 0 && sb.charAt(sb.length() - 1) != '/') {
            sb.append('/');
        }
        sb.append(text);
    }

    private String routeType(Integer routeEndType) {
        return Integer.valueOf(2).equals(routeEndType) ? "外转" : "直达";
    }

    private String deliveryMethod(Integer method) {
        if (Integer.valueOf(1).equals(method)) {
            return "送货";
        }
        if (Integer.valueOf(3).equals(method)) {
            return "大车直送";
        }
        return "自提";
    }

    private String payMethod(Integer method) {
        if (method == null) {
            return "";
        }
        return switch (method) {
            case 1 -> "现付";
            case 2 -> "到付";
            case 3 -> "月结";
            case 4 -> "回付";
            default -> "多笔付";
        };
    }

    static String maskPhone(String phone) {
        if (phone == null || phone.length() < 7) {
            return nullToEmpty(phone);
        }
        return phone.substring(0, 3) + "****" + phone.substring(phone.length() - 4);
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private static int nz(Integer value) {
        return value == null ? 0 : value;
    }

    private static String decimal(BigDecimal value) {
        return value == null ? "0" : value.stripTrailingZeros().toPlainString();
    }

    private static String money(BigDecimal value) {
        return value == null ? "0.00" : value.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString();
    }

    private static BigDecimal sum(BigDecimal a, BigDecimal b) {
        return (a == null ? BigDecimal.ZERO : a).add(b == null ? BigDecimal.ZERO : b);
    }
}
