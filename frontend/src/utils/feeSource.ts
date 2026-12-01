/** 费用取数来源：后端返回「表.字段」，页面统一展示业务名 */
export const FEE_SOURCE_LABELS: Record<string, string> = {
  'biz_waybill.prepaid_fee': '运单.现付运费',
  'biz_waybill.collect_fee': '运单.到付运费',
  'biz_waybill.return_fee': '运单.回付运费',
  'biz_waybill.monthly_fee': '运单.月结运费',
  'biz_trip.prepaid_transport_fee': '车次.现付运输费',
  'biz_trip.return_transport_fee': '车次.回付运输费',
  'biz_trip_dest.arrival_transport_fee': '到站.到站付运输费',
  'biz_trip.prepaid_oil_card_fee': '车次.现付油卡费',
  'biz_trip.whole_weighing_fee': '车次.整车过磅费',
  'biz_trip.whole_insurance_fee': '车次.整车保险费',
  'biz_trip.bulk_load_fee': '车次.分拨装车费',
  'biz_trip.bulk_unload_fee': '车次.分拨卸车费',
  'biz_trip.bulk_other_fee': '车次.分拨其他费',
  'biz_trip_dest.arrival_unload_fee': '到站.到站卸车费',
  'biz_trip_dest.arrival_other_fee': '到站.到站其他费',
  'biz_trip.total_pickup_cost': '车次.提货成本',
  'biz_trip.total_delivery_fee': '车次.派送费',
  'biz_trip.total_delivery_other_fee': '车次.派送其他费（预留）',
  'biz_trip.total_transfer_fee': '车次.外转费',
  'biz_dispatch_item.dispatch_fee': '派送明细.派送费',
  'biz_dispatch_item.dispatch_other_fee': '派送明细.派送其他费',
  'biz_waybill_fee.FEE0023': '费用台账.外转费',
  'biz_waybill_fee.FEE0027': '费用台账.外转送货费',
  'biz_trip.total_transfer_delivery_fee': '车次.外转送货费（预留）',
  'biz_trip.total_transfer_other_fee': '车次.外转其他费（预留）'
}

export function feeSourceLabel(source?: string | null) {
  if (!source) return '—'
  return FEE_SOURCE_LABELS[source] || source
}
