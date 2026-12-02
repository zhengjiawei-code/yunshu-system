package com.yunshu.modules.export.provider;

import com.yunshu.modules.operation.constant.WaybillEnums;
import com.yunshu.modules.signature.dto.SignatureListQuery;
import com.yunshu.modules.signature.service.SignatureQueryService;
import com.yunshu.modules.signature.vo.SignaturePageVO;
import com.yunshu.modules.signature.vo.SignatureWaybillVO;
import org.springframework.stereotype.Component;

import java.util.List;

/** 运单签收 - 待签收导出（taskType=signPending）。 */
@Component
public class SignPendingExportProvider extends AbstractSignatureWaybillExportProvider {

    public static final String TASK_TYPE = "signPending";

    private static final List<ExportColumn<SignatureWaybillVO>> COLUMNS = List.of(
            new ExportColumn<>("waybillNo", "运单号", SignatureWaybillVO::getWaybillNo),
            new ExportColumn<>("status", "运单状态", w -> WaybillEnums.Status.labelOf(w.getStatus())),
            new ExportColumn<>("routeEndType", "路由类型",
                    w -> WaybillEnums.RouteEndType.labelOf(w.getRouteEndType())),
            new ExportColumn<>("deliveryMethod", "送货方式",
                    w -> WaybillEnums.DeliveryMethod.labelOf(w.getDeliveryMethod())),
            new ExportColumn<>("customerName", "落货客户", SignatureWaybillVO::getCustomerName),
            new ExportColumn<>("receiverName", "收货人", SignatureWaybillVO::getReceiverName),
            new ExportColumn<>("receiverPhone", "收货电话", SignatureWaybillVO::getReceiverPhone),
            new ExportColumn<>("receiverAddress", "收货地址", SignatureWaybillVO::getReceiverAddress),
            new ExportColumn<>("goodsName", "货物名称", SignatureWaybillVO::getGoodsName),
            new ExportColumn<>("quantity", "数量", SignatureWaybillVO::getQuantity),
            new ExportColumn<>("weight", "重量(kg)", SignatureWaybillVO::getWeight),
            new ExportColumn<>("volume", "体积(m³)", SignatureWaybillVO::getVolume),
            new ExportColumn<>("collectFee", "代收运费", SignatureWaybillVO::getCollectFee),
            new ExportColumn<>("codAmount", "代收货款", SignatureWaybillVO::getCodAmount),
            new ExportColumn<>("createTime", "开单时间", w -> formatDateTime(w.getCreateTime())),
            new ExportColumn<>("updateTime", "最后修改时间", w -> formatDateTime(w.getUpdateTime()))
    );

    public SignPendingExportProvider(SignatureQueryService queryService) {
        super(queryService);
    }

    @Override
    public String taskType() {
        return TASK_TYPE;
    }

    @Override
    public String fileBaseName() {
        return "运单签收-待签收";
    }

    @Override
    protected SignaturePageVO page(SignatureListQuery query) {
        return queryService.pagePending(query);
    }

    @Override
    protected List<ExportColumn<SignatureWaybillVO>> columns() {
        return COLUMNS;
    }
}
