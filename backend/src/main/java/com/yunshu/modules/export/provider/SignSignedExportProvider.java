package com.yunshu.modules.export.provider;

import com.yunshu.modules.operation.constant.WaybillEnums;
import com.yunshu.modules.signature.dto.SignatureListQuery;
import com.yunshu.modules.signature.service.SignatureQueryService;
import com.yunshu.modules.signature.vo.SignaturePageVO;
import com.yunshu.modules.signature.vo.SignatureWaybillVO;
import org.springframework.stereotype.Component;

import java.util.List;

/** 运单签收 - 已签收导出（taskType=signSigned）。 */
@Component
public class SignSignedExportProvider extends AbstractSignatureWaybillExportProvider {

    public static final String TASK_TYPE = "signSigned";

    private static final List<ExportColumn<SignatureWaybillVO>> COLUMNS = List.of(
            new ExportColumn<>("customerName", "落货客户", SignatureWaybillVO::getCustomerName),
            new ExportColumn<>("waybillNo", "运单号", SignatureWaybillVO::getWaybillNo),
            new ExportColumn<>("status", "运单状态", w -> WaybillEnums.Status.labelOf(w.getStatus())),
            new ExportColumn<>("arriveTime", "到货时间", w -> formatDateTime(w.getArriveTime())),
            new ExportColumn<>("signTime", "签收时间", w -> formatDateTime(w.getSignTime())),
            new ExportColumn<>("signName", "签收人", SignatureWaybillVO::getSignName),
            new ExportColumn<>("approveStatus", "审批状态", SignatureWaybillVO::getApproveText),
            new ExportColumn<>("routeEndType", "路由类型",
                    w -> WaybillEnums.RouteEndType.labelOf(w.getRouteEndType())),
            new ExportColumn<>("deliveryMethod", "送货方式",
                    w -> WaybillEnums.DeliveryMethod.labelOf(w.getDeliveryMethod())),
            new ExportColumn<>("receiverName", "收货人", SignatureWaybillVO::getReceiverName),
            new ExportColumn<>("receiverPhone", "收货电话", SignatureWaybillVO::getReceiverPhone),
            new ExportColumn<>("receiverAddress", "收货地址", SignatureWaybillVO::getReceiverAddress),
            new ExportColumn<>("goodsName", "货物名称", SignatureWaybillVO::getGoodsName),
            new ExportColumn<>("quantity", "数量", SignatureWaybillVO::getQuantity),
            new ExportColumn<>("weight", "重量(kg)", SignatureWaybillVO::getWeight),
            new ExportColumn<>("volume", "体积(m³)", SignatureWaybillVO::getVolume),
            new ExportColumn<>("dispatchFee", "派送费", SignatureWaybillVO::getDispatchFee),
            new ExportColumn<>("transferFee", "外转费", SignatureWaybillVO::getTransferFee),
            new ExportColumn<>("transferDeliveryFee", "外转送货费", SignatureWaybillVO::getTransferDeliveryFee),
            new ExportColumn<>("collectFee", "代收运费", SignatureWaybillVO::getCollectFee),
            new ExportColumn<>("codAmount", "代收货款", SignatureWaybillVO::getCodAmount),
            new ExportColumn<>("updateTime", "最后修改时间", w -> formatDateTime(w.getUpdateTime()))
    );

    public SignSignedExportProvider(SignatureQueryService queryService) {
        super(queryService);
    }

    @Override
    public String taskType() {
        return TASK_TYPE;
    }

    @Override
    public String fileBaseName() {
        return "运单签收-已签收";
    }

    @Override
    protected SignaturePageVO page(SignatureListQuery query) {
        return queryService.pageSigned(query);
    }

    @Override
    protected List<ExportColumn<SignatureWaybillVO>> columns() {
        return COLUMNS;
    }
}
