package com.yunshu.modules.finance.service;

import com.yunshu.modules.finance.constant.FinanceEnums;
import com.yunshu.modules.finance.constant.FinanceEnums.VerifyTab;
import com.yunshu.modules.finance.dto.BillListQuery;
import com.yunshu.modules.finance.dto.FinanceTradeQuery;
import com.yunshu.modules.finance.dto.PayChannelListQuery;
import com.yunshu.modules.finance.dto.VerificationListQuery;
import com.yunshu.modules.finance.entity.BizFinanceTrade;
import com.yunshu.modules.finance.entity.BizVerificationBill;
import com.yunshu.modules.finance.entity.SysPayChannel;
import com.yunshu.modules.finance.vo.VerificationRowVO;
import com.yunshu.modules.finance.vo.WaybillVerifyRowVO;
import com.yunshu.modules.system.dept.entity.SysDept;
import com.yunshu.modules.system.dept.mapper.SysDeptMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** CSV 导出：同步返回，UTF-8 BOM 保证 Excel 中文不乱码 */
@Service
@RequiredArgsConstructor
public class FinanceCsvService {

    private final VerificationQueryService verificationQueryService;
    private final BillService billService;
    private final PayChannelService payChannelService;
    private final FinanceTradeQueryService tradeQueryService;
    private final SysDeptMapper deptMapper;

    public byte[] exportVerification(VerificationListQuery query) {
        VerifyTab tab = VerifyTab.of(query.getTab());
        List<VerificationRowVO> rows = verificationQueryService.listAll(query);
        String entity = tab.getEntity();
        boolean destEntity = "dest".equals(entity);
        List<String> head = new ArrayList<>();
        // 单号列与列表口径保持一致：子车次来源是「车次号 + 子车次号」两级，其它来源只有一个单号
        if (destEntity) {
            head.add("车次号");
            head.add("子车次号");
        } else {
            head.add("trip".equals(entity) ? "车次号" : "运单号");
        }
        head.add(destEntity ? "目的网点" : "trip".equals(entity) ? "车次名称" : "客户");
        head.add("单据状态");
        head.add("归属机构");
        head.add("核销状态");
        head.add("核销金额");
        head.add("未核金额");
        head.add("核销中金额");
        head.add("已核金额");
        for (String code : tab.getCodes()) {
            head.add(FinanceEnums.feeName(code));
        }
        StringBuilder csv = new StringBuilder();
        appendLine(csv, head);
        for (VerificationRowVO row : rows) {
            List<String> line = new ArrayList<>();
            if (destEntity) {
                line.add(nullSafe(row.getRelatedNo()));
                line.add(nullSafe(row.getSourceNo()));
            } else {
                line.add(nullSafe(row.getSourceNo()));
            }
            line.add(row.getSourceName());
            line.add(docStatusName(tab.getEntity(), row.getStatusCode()));
            line.add(row.getDeptName());
            line.add(verifyStatusName(row.getVerifyStatus()));
            line.add(money(row.getAmount()));
            line.add(money(row.getRemaining()));
            line.add(money(row.getPending()));
            line.add(money(row.getVerified()));
            for (VerificationRowVO.FeeAmountVO fee : row.getFees()) {
                line.add(money(fee.getAmount()));
            }
            appendLine(csv, line);
        }
        return withBom(csv.toString());
    }

    /** 运单详情 · 核销信息导出：一行一个费用项 */
    public byte[] exportWaybillVerifyInfo(Long waybillId, VerificationListQuery query) {
        List<WaybillVerifyRowVO> rows = verificationQueryService.waybillRows(waybillId, query);
        StringBuilder csv = new StringBuilder();
        appendLine(csv, List.of("费用项", "账单号", "核销金额", "已核金额", "未核金额", "核销方式",
                "核销状态", "审核状态", "结算状态", "发起时间", "发起人",
                "审核时间", "核销审核人", "结算时间", "结算操作人", "摘要"));
        for (WaybillVerifyRowVO row : rows) {
            appendLine(csv, List.of(
                    nullSafe(row.getFeeName()),
                    row.getBillNos() == null || row.getBillNos().isEmpty() ? "未发起" : String.join("、", row.getBillNos()),
                    money(row.getAmount()),
                    money(row.getSettledAmount()),
                    money(row.getUnsettledAmount()),
                    FinanceEnums.verifyModeName(row.getVerifyMode()),
                    verifyStatusName(row.getVerifyStatus()),
                    row.getAuditStatus() == null ? "" : auditStatusName(row.getAuditStatus()),
                    row.getSettleStatus() == null ? "" : settleStatusName(row.getSettleStatus()),
                    time(row.getVerifyTime()),
                    nullSafe(row.getVerifyByName()),
                    time(row.getAuditTime()),
                    nullSafe(row.getAuditByName()),
                    time(row.getSettleTime()),
                    nullSafe(row.getSettleByName()),
                    nullSafe(row.getSummary())
            ));
        }
        return withBom(csv.toString());
    }

    public byte[] exportBills(BillListQuery query) {
        List<BizVerificationBill> bills = billService.listAll(query);
        StringBuilder csv = new StringBuilder();
        appendLine(csv, List.of("账单号", "摘要", "账单类型", "业务类型", "收付方向", "核销方式", "账单金额",
                "审核状态", "结算状态", "收支方式", "对手方", "发起人", "发起时间", "结算单号", "结算时间"));
        for (BizVerificationBill bill : bills) {
            appendLine(csv, List.of(
                    nullSafe(bill.getBillNo()),
                    nullSafe(bill.getSummary()),
                    billTypeName(bill.getBillType()),
                    businessTypeName(bill.getBusinessType()),
                    directionName(bill.getPayDirection()),
                    FinanceEnums.verifyModeName(bill.getVerifyMode()),
                    money(bill.getTotalAmount()),
                    auditStatusName(bill.getAuditStatus()),
                    settleStatusName(bill.getSettleStatus()),
                    nullSafe(bill.getPayChannelName()),
                    nullSafe(bill.getCounterpartyName()),
                    nullSafe(bill.getVerifyByName()),
                    bill.getVerifyTime() == null ? "" : bill.getVerifyTime().toString().replace('T', ' '),
                    nullSafe(bill.getSettleNo()),
                    bill.getSettleTime() == null ? "" : bill.getSettleTime().toString().replace('T', ' ')
            ));
        }
        return withBom(csv.toString());
    }

    /** 收支交易明细导出：固定全量列，金额带符号、UTF-8 BOM */
    public byte[] exportTrades(FinanceTradeQuery query) {
        List<BizFinanceTrade> trades = tradeQueryService.listAll(query);
        StringBuilder csv = new StringBuilder();
        appendLine(csv, List.of("交易流水号", "交易时间", "收支类型", "交易模式", "交易金额", "费用名称",
                "交易单号", "结算编号", "交易类型", "交易渠道", "收支方式", "往来单位", "交易状态",
                "业务类型", "归属机构", "记账日期", "交易后余额", "三方交易编号", "摘要"));
        for (BizFinanceTrade trade : trades) {
            appendLine(csv, List.of(
                    nullSafe(trade.getTradeNo()),
                    time(trade.getTradeTime()),
                    tradeTypeName(trade.getTradeType()),
                    tradeModeName(trade.getTradeMode()),
                    money(trade.getAmount()),
                    nullSafe(trade.getFeeName()),
                    nullSafe(trade.getSourceNo()),
                    nullSafe(trade.getSettleNo()),
                    billTypeName(trade.getBillType()),
                    channelSceneName(trade.getChannelScene()),
                    nullSafe(trade.getPayChannelName()),
                    nullSafe(trade.getCounterpartyName()),
                    tradeStatusName(trade.getTradeStatus()),
                    businessTypeName(trade.getBusinessType()),
                    nullSafe(trade.getBizDeptName()),
                    trade.getAccountingDate() == null ? "" : trade.getAccountingDate().toString(),
                    money(trade.getBalanceAfter()),
                    nullSafe(trade.getThirdTradeNo()),
                    nullSafe(trade.getRemark())
            ));
        }
        return withBom(csv.toString());
    }

    public byte[] exportPayChannels(PayChannelListQuery query) {
        List<SysPayChannel> list = payChannelService.listAll(query);
        List<Long> deptIds = list.stream().map(SysPayChannel::getDeptId).filter(java.util.Objects::nonNull).distinct().toList();
        Map<Long, String> deptNames = deptIds.isEmpty() ? Map.of()
                : deptMapper.selectBatchIds(deptIds).stream()
                .collect(Collectors.toMap(SysDept::getId, SysDept::getDeptName, (a, b) -> a));
        Function<SysPayChannel, String> deptName = channel -> deptNames.getOrDefault(channel.getDeptId(), "");

        StringBuilder csv = new StringBuilder();
        appendLine(csv, List.of("收支名称", "收支方式", "用途", "账户名称", "开户银行", "账号/收款码", "归属机构", "状态", "备注"));
        for (SysPayChannel channel : list) {
            appendLine(csv, List.of(
                    nullSafe(channel.getChannelName()),
                    payChannelTypeName(channel.getChannelType()),
                    payUsageName(channel.getUsageType()),
                    nullSafe(channel.getAccountName()),
                    nullSafe(channel.getBankName()),
                    nullSafe(channel.getAccountNo()),
                    nullSafe(deptName.apply(channel)),
                    channel.getStatus() != null && channel.getStatus() == 1 ? "启用" : "停用",
                    nullSafe(channel.getRemark())
            ));
        }
        return withBom(csv.toString());
    }

    private void appendLine(StringBuilder csv, List<String> values) {
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                csv.append(',');
            }
            csv.append(escape(values.get(i)));
        }
        csv.append("\r\n");
    }

    private String escape(String value) {
        String text = value == null ? "" : value;
        if (text.contains("\"") || text.contains(",") || text.contains("\n") || text.contains("\r")) {
            return "\"" + text.replace("\"", "\"\"") + "\"";
        }
        return text;
    }

    private byte[] withBom(String text) {
        byte[] body = text.getBytes(StandardCharsets.UTF_8);
        byte[] result = new byte[body.length + 3];
        result[0] = (byte) 0xEF;
        result[1] = (byte) 0xBB;
        result[2] = (byte) 0xBF;
        System.arraycopy(body, 0, result, 3, body.length);
        return result;
    }

    private String money(BigDecimal value) {
        return value == null ? "0.00" : value.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString();
    }

    private String nullSafe(String value) {
        return value == null ? "" : value;
    }

    private String time(LocalDateTime value) {
        return value == null ? "" : value.toString().replace('T', ' ');
    }

    private String verifyStatusName(Integer code) {
        if (code == null) return "";
        return switch (code) {
            case 1 -> "无需核销";
            case 3 -> "核销中";
            case 4 -> "部分核销";
            case 5 -> "已核销";
            default -> "未核销";
        };
    }

    private String docStatusName(String entity, Integer code) {
        if (code == null) return "";
        if ("trip".equals(entity)) {
            return switch (code) {
                case 10 -> "车次计划";
                case 20 -> "装车配载";
                case 30 -> "车辆在途";
                case 40 -> "车辆部分到站";
                case 50 -> "车辆到站";
                case 60 -> "完成卸车";
                case 90 -> "已关闭";
                default -> String.valueOf(code);
            };
        }
        if ("dest".equals(entity)) {
            return switch (code) {
                case 10 -> "待发车";
                case 20 -> "在途";
                case 30 -> "已到站";
                case 40 -> "完成卸车";
                default -> String.valueOf(code);
            };
        }
        return switch (code) {
            case 10 -> "待揽收";
            case 20 -> "已揽收";
            case 25 -> "已拆单";
            case 30 -> "已装车";
            case 40 -> "运输中";
            case 50 -> "已到达";
            case 55 -> "部分到达";
            case 60 -> "已签收";
            case 70 -> "异常";
            case 90 -> "已作废";
            default -> String.valueOf(code);
        };
    }

    private String billTypeName(Integer code) {
        if (code == null) return "";
        return switch (code) {
            case 2 -> "车次收付款";
            case 3 -> "手工单据";
            case 4 -> "承运商对账";
            case 5 -> "网点对账";
            default -> "运单收付款";
        };
    }

    private String businessTypeName(Integer code) {
        if (code == null) return "";
        return switch (code) {
            case 2 -> "返款";
            case 3 -> "运输费";
            case 4 -> "落货费";
            case 5 -> "外转费";
            case 6 -> "派送费";
            case 7 -> "代收款";
            case 8 -> "承运商往来";
            case 9 -> "网点往来";
            default -> "运费";
        };
    }

    private String directionName(Integer code) {
        if (code == null) return "";
        return switch (code) {
            case 2 -> "付款";
            case 3 -> "无需收付";
            default -> "收款";
        };
    }

    private String auditStatusName(Integer code) {
        if (code == null) return "";
        return switch (code) {
            case 1 -> "已审核";
            case 2 -> "已驳回";
            default -> "待审核";
        };
    }

    private String settleStatusName(Integer code) {
        return code != null && code == 1 ? "已结算" : "未结算";
    }

    private String payChannelTypeName(Integer code) {
        if (code == null) return "";
        return switch (code) {
            case 1 -> "微信";
            case 2 -> "支付宝";
            case 3 -> "银行卡";
            case 5 -> "现金";
            default -> "其他";
        };
    }

    private String payUsageName(Integer code) {
        if (code == null) return "";
        return switch (code) {
            case 1 -> "仅收款";
            case 2 -> "仅付款";
            default -> "收付款";
        };
    }

    private String tradeTypeName(Integer code) {
        if (code == null) return "";
        return code == 1 ? "收入" : "支出";
    }

    private String tradeModeName(Integer code) {
        return code != null && code == 2 ? "退款" : "正常";
    }

    private String tradeStatusName(Integer code) {
        if (code == null) return "";
        return switch (code) {
            case 1 -> "待确认";
            case 3 -> "已冲销";
            default -> "已确认";
        };
    }

    private String channelSceneName(Integer code) {
        if (code == null) return "";
        return switch (code) {
            case 2 -> "平台线上";
            case 3 -> "平台账户";
            default -> "平台线下";
        };
    }
}
