# 核销管理 / 账单中心 / 收支方式管理 · 设计方案 v1.0

> **本文档已被 `verification-design-v1.1.md` 取代，仅保留用于对比历史版本。v1.1 按家伟 2026-12-02 拍板更新。**
>
> 日期：2026-12-02　作者：小助理　状态：**设计稿，待家伟拍板**
> 边界：本轮只出设计，**不写业务代码、不执行任何 DDL/DML、不改现有表**。
> 输入：`/Users/apple/Desktop/核销管理&账单中心&收支方式需求.docx`（已逐段解析）。
> 核对方式：luohuo 侧逐文件查设计文档、表结构、CRUD/API、前端页面；yunshu 侧逐文件查迁移 DDL、实体、服务、菜单权限、前端范式。文末附查证清单，所有“参考/沿用”均有出处。

---

## §0 结论速览

| 项 | 结论 |
|---|---|
| 模块落点 | 核销管理=`/finance/verification`、账单中心=`/finance/bill-center`、收支方式=`/finance/pay-method`；三个菜单 **yunshu 已存在**（V2 种子 2301/2305/2306），当前无页面实现，只需补组件与按钮权限 |
| 新增表 | 6 张：`sys_pay_channel`、`biz_verification_bill`、`biz_verification_item`、`biz_verification_settle`、`biz_verification_oplog`、`biz_verification_no_seq` |
| 改存量表 | **0 张**；运单/车次只加“派生展示列”，不落核销状态列 |
| 核销对象 | 运单级：收入支付方式拆分 + 返款/外转/派送/代收款；车次级：运输费；子车次级：到站付运输费、落货费 |
| 状态口径 | 费用级核销状态 5 态、账单审核 3 态、账单结算 2 态、费用结算状态 **4 态（新增“部分结算”）** |
| 沿用 luohuo | 5 表模型、账单生命周期、占用/部分核销公式、冲销按实核金额回退、收支方式字段与快照、SOA/RAB 单号、审核人≠发起人等 |
| 必须改 | 费用载体由 `biz_fee_record+科目表` 改为 `biz_waybill_fee+运单支付方式字段`；7 Tab→11 Tab；org_id→dept_id；物理删除需重议；结算状态加“部分结算”；“全部”Tab 净额带来方向混挂问题 |
| 最大回归面 | 5 类费用写入入口的“占用即冻结”校验：开单/改单、车次费用、到站卸车费、派送、外转 |
| 阻塞项 | 见 §14 的 Q1–Q12，其中 **Q1（“全部”Tab 净额口径）、Q2（运输费/落货费粒度）、Q5（撤销删除方式）** 必须先拍板 |

---

## §1 需求口径还原（不增不减）

### §1.1 三个模块

1. **核销管理**：按费用明细分 Tab，批量选择运单/车次费用发起核销，支持改核销金额（部分核销）。
2. **账单中心**：完全参考 luohuo 账单中心；唯一差异是业务类型枚举（按 Tab 固定映射）。
3. **收支方式管理**：完全参考 luohuo 收支方式。

核销流程：`发起核销 → 录入收支方式/修改核销金额 → 审核 → 结算`。

### §1.2 11 个 Tab（需求原文）

| 分组 | Tab | 需求口径 |
|---|---|---|
| 收入 | 全部 | 批量核销运单的现付、到付、回付、月结、现返、欠返；核销金额=现付+到付+月结+回付−现返−欠返 |
| 收入 | 现付 | 核销运单现付运费；核销金额=现付运费 |
| 收入 | 到付 | 核销运单到付运费；核销金额=到付运费 |
| 收入 | 回付 | 核销运单回付运费；核销金额=回付运费 |
| 收入 | 月结 | 核销运单月结运费；核销金额=月结运费 |
| 支出 | 返款 | 核销运单现返、欠返；核销金额=现返+欠返 |
| 支出 | 运输费 | 核销现付运输费、回付运输费、到站付运输费、现付油卡费；核销金额=四项之和 |
| 支出 | 落货费 | 核销车次到站卸车费、到站其他费；核销金额=两项之和 |
| 支出 | 外转费 | 核销运单外转费、外转送货费；核销金额=两项之和 |
| 支出 | 派送费 | 核销运单派送费、派送其他费；核销金额=两项之和 |
| 代收代付 | 代收款 | 核销运单代收款；核销金额=代收款 |

### §1.3 核心字段与三态金额

需求要求：核销金额、未核金额、核销中金额、已核金额、核销状态、核销/审核/结算时间与操作员；且“每个费用字段都要有三个状态金额字段”（如未核现付/核销中现付/已核现付）。

**设计结论：三态金额是派生值，不新增物理列。** 原因与 luohuo C01–C03 定稿一致：同一费用可多次核销、可冲销，静态列只能保留最后一次，无法追溯；yunshu 已有 `biz_waybill_fee` 台账，按账单明细实时汇总即可。接口按“费用字段 × 三态”返回，前端只渲染，不落库。

### §1.4 状态枚举（需求原文）

- 费用级核销状态：`无需核销 / 未核销 / 核销中 / 部分核销 / 已核销`
- 费用结算状态：`无需结算（运费为0）/ 未结算 / 部分结算 / 已结算`
- 运单“运费结算状态”与现付、到付、回付、月结四个子状态联动。

---

## §2 模块边界与数据流

### §2.1 边界

| 模块 | 职责 | 不做什么 |
|---|---|---|
| 收支方式管理 | 维护收款/付款账户（微信/支付宝/银行卡/其他/现金），按机构启用/停用 | 不直接挂运单；不参与费用计算；历史账单只读快照 |
| 核销管理 | 读源费用、算可核余额、发起核销、部分核销、按科目拆明细 | 不改运单/车次费用金额；不改源单据状态；不做审核结算 |
| 账单中心 | 核销账单的查询、审核/驳回/取消审核、结算/取消结算、撤销、操作日志 | 不是承运商对账/网点对账；不做银行流水匹配（P2） |

### §2.2 数据流

```
biz_waybill（现付/到付/回付/月结、现返/欠返、代收货款）
biz_waybill_fee（row_type=1 来源事实：INC05-11、FEE0022/23/24/25/26/27/29、FEE0010-13、FEE0019/20）
        │ 只读（有效行：fee_status=1 AND deleted=0）
        ▼
核销首页（按 Tab 派生费用/已核/在途/未核/状态）
        │ 发起核销（锁源费用行→锁内复算→按科目拆行）
        ▼
biz_verification_bill + biz_verification_item（SOA 账单）
        │ 审核 → 结算（RAB）
        ▼
账单中心（列表/详情/审核/结算/撤销/oplog）
        │ 派生回读
        ▼
运单列表/详情“核销信息”Tab、车次列表“费用结算状态”
```

**关键原则：核销只改变“核销/结算进度”，绝不改费用金额。** 想改费用必须先撤销/驳回（已结算先取消结算+取消审核），释放占用后再改。

---

## §3 核销对象与费用口径（逐 Tab 落到 yunshu 真实字段）

### §3.1 依据

yunshu 的统一费用台账是 `biz_waybill_fee`：一行=`row_type + fee_level + fee_code + 来源ID`，有 `amount / fee_status / deleted / dept_id`（V42 建表，`BizWaybillFee.java`）。成本类费用的事实行由 `FeeLedgerService` 写入：
- 运单级：`replaceWaybillFacts`（INC05–INC11、FEE0024/25、FEE0029）；`replaceDispatchFacts`（FEE0022/26）；`replaceTransferFacts`（FEE0023/27）。
- 车次级：`replaceTripFacts`（FEE0010/11/13 等，`fee_level=2`）。
- 子车次级：`replaceAllDestFacts / replaceDestFacts`（FEE0012、FEE0019/20，`fee_level=3`）。

收入四项（现付/到付/回付/月结）**不在** `biz_waybill_fee`，而是运单表字段 `prepaid_fee / collect_fee / return_fee / monthly_fee`（V13 L78–81），由支付方式 `pay_method` 派生。其历史编码在 `GrossFormulaService` 中为 `INC01 现付运费 / INC02 到付运费 / INC03 回付运费 / INC04 月结运费`（L62–69）。本方案沿用这 4 个虚拟编码，仅作核销明细快照，不新增 `sys_fee_type` 行、不写台账。

### §3.2 Tab → 数据源 → 账单业务类型

| Tab | 核销对象粒度 | 取数（yunshu） | 金额公式 | 账单业务类型 | 收付方向 |
|---|---|---|---|---|---|
| 全部 | 运单 | `biz_waybill.prepaid_fee/collect_fee/return_fee/monthly_fee/cash_back/owe_back` | 四项收入 − 现返 − 欠返 | 1 运费收付 | 收款 |
| 现付 | 运单 | `biz_waybill.prepaid_fee` | 现付运费 | 1 运费收付 | 收款 |
| 到付 | 运单 | `biz_waybill.collect_fee` | 到付运费 | 1 运费收付 | 收款 |
| 回付 | 运单 | `biz_waybill.return_fee` | 回付运费 | 1 运费收付 | 收款 |
| 月结 | 运单 | `biz_waybill.monthly_fee` | 月结运费 | 1 运费收付 | 收款 |
| 返款 | 运单 | `biz_waybill_fee` FEE0024 现返 + FEE0025 欠返 | 两项之和 | 2 返款支付 | 付款 |
| 运输费 | 车次（到站付按子车次下钻） | FEE0010 现付运输费 + FEE0011 回付运输费 + FEE0012 到站付运输费 + FEE0013 现付油卡费 | 四项之和 | 3 运输费支付 | 付款 |
| 落货费 | 子车次（目的网点） | FEE0019 到站卸车费 + FEE0020 到站其他费 | 两项之和 | 4 落货费支付 | 付款 |
| 外转费 | 运单 | FEE0023 外转费 + FEE0027 外转送货费 | 两项之和 | 5 外转费支付 | 付款 |
| 派送费 | 运单 | FEE0022 派送费 + FEE0026 派送其他费 | 两项之和 | 6 派送费支付 | 付款 |
| 代收款 | 运单 | FEE0029 代收货款（=`cod_amount`） | 代收款 | 7 代收款代收 | 收款 |

> 证据：FEE 编码见 `V31__fee_type_config.sql` L34–49、`V39__fee_type_sort_and_reserved_items.sql` L41–43、`V44__enable_direct_cost_fee_types.sql`；到站付运输费按子车次见 `V36__arrival_transport_fee_per_dest.sql` L5–9；代收货款编码见 `FeeLedgerService.java` L52、L111。

**多费用项的选择规则（需求 §2 原文）**：运输费、落货费、外转费、派送费、返款等一个单据有多个费用项时，发起核销明细必须允许“勾选具体费用项”，默认全选；每个费用项可独立修改实际核销金额（非全额）。落库时一项一行，不合并。
- 运输费 Tab 行粒度=车次；FEE0012 到站付运输费的明细仍引用子车次级 `biz_waybill_fee.id`，并落 `source_dest_name` 快照，支持按目的网点查看/核销。
- 落货费 Tab 行粒度=子车次（目的网点），FEE0019/20 各一行。

### §3.3 三个必须写死的口径

1. **收入 Tab 是“支付方式拆分”，不是费用科目拆分。** 运单 `pay_method=5 多笔付` 时四项可同时非 0（V13 L78–81），四个 Tab 各自独立按字段核销；不用 INC05“运费”汇总行反推。
2. **成本 Tab 只认有效来源事实行**：`biz_waybill_fee.row_type=1 AND fee_status=1 AND deleted=0`；分摊行（row_type=2）与快照行（row_type=3）不参与核销，避免与来源事实重复。
3. **“全部”Tab 是净额口径**：`Σ收入 − Σ返款`。它与现付/到付/回付/月结/返款各 Tab 共享同一批费用行，占用必须按“费用行”统一计算，不能另开一套余额。

---

## §4 核销占用、状态与冲销规则

### §4.1 三态金额（派生公式，沿用 luohuo §2.3）

对任一费用行 `k`（运单支付方式字段、`biz_waybill_fee` 行、或虚拟 INC01–04）：

```
已核金额 k   = Σ item.actual_amount（账单 audit_status=1 且 settle_status=1）
核销中金额 k = Σ item.actual_amount（账单 audit_status∈{0,1} 且 settle_status=0）
未核金额 k   = fee_amount k − 已核 k − 核销中 k     （下限 0）
```

- 账单一旦提交，无论待审核还是已审核未结算，均占用额度；驳回/撤销立即释放。
- 结算只把金额从“核销中”转到“已核”，未核金额不变；取消结算反向转回。
- 已核/在途互斥（按 `settle_status=1` vs `=0`），同一明细只落一处，禁止重复扣减。

**需求“每个费用字段三态金额”的落地方式**：接口按费用字段成对返回派生值，例如现付返回 `prepaid_fee / prepaid_verified / prepaid_pending / prepaid_remaining`，前端列头显示为“现付 / 已核现付 / 核销中现付 / 未核现付”；现返、欠返、外转费、外转送货费、派送费、派送其他费、到站卸车费、到站其他费等同理。**不落物理列**，避免多次核销/冲销后状态失真（同 luohuo C01–C03 定稿理由）。

### §4.2 费用级核销状态 5 态（优先级写死，沿用 luohuo `_calc_verify_status`）

| 码 | 名称 | 判定 |
|---|---|---|
| 1 | 无需核销 | 费用金额合计 = 0 |
| 2 | 未核销 | 有费用，已核=0 且 在途=0 |
| 3 | 核销中 | 在途 > 0（含“在途占满”的情况） |
| 4 | 部分核销 | 无在途，已核 > 0，且 未核 > 0 |
| 5 | 已核销 | 无在途，未核 = 0，且 已核 > 0 |

> 参考：`luohuo/backend/app/crud/verification.py:484-500`；需求 §3 的状态说明。

### §4.3 费用结算状态 4 态（**对 luohuo 的修订**）

需求明确要求 `无需结算 / 未结算 / 部分结算 / 已结算`；luohuo 只有 3 态（`SETTLE_STATUS_TEXT`：2 无需结算 / 1 已结算 / 0 未结算，见 `crud/verification.py:513-569`），**无“部分结算”**。本方案必须改成：

| 码 | 名称 | 判定（按费用组） |
|---|---|---|
| 1 | 无需结算 | 该费用组应结金额 = 0 |
| 2 | 未结算 | 已结算 = 0 且 应结 > 0（含未发起、在途未结算） |
| 3 | 部分结算 | 0 < 已结算 < 应结 |
| 4 | 已结算 | 已结算 ≥ 应结 且 应结 > 0 |

**运费结算状态联动**（需求 §3）：以“现付/到付/回付/月结”四个子状态聚合，忽略金额为 0 的子项：
- 四项费用合计 0 → 无需结算；
- 有费用且四项均已结算 → 已结算；
- 有费用且存在已结算金额 > 0 → 部分结算；
- 其余 → 未结算。

### §4.4 账单状态占用矩阵（沿用 luohuo §2.3）

| audit_status | settle_status | 计入已核 | 计入在途 | 扣减未核 | 可否再核 |
|---|---|---|---|---|---|
| 0 待审核 | 0 未结算 | 否 | 是 | 是 | 仅剩余可核 |
| 1 已审核 | 0 未结算 | 否 | 是 | 是 | 仅剩余可核 |
| 1 已审核 | 1 已结算 | 是 | 否 | 是 | 仅剩余可核 |
| 2 已驳回 | 0 未结算 | 否 | 否（立即释放） | 否 | 全额恢复 |
| 0 待审核 | 1 已结算 | 非法组合，禁止产生 | — | — | — |

`audit_status`：0 待审核 / 1 已审核 / 2 已驳回（不设“已撤销”）；`settle_status`：0 未结算 / 1 已结算。

### §4.5 冲销规则（按实核金额回退，沿用 luohuo §2.5）

| 动作 | 账单 | 明细 | 费用行占用 | 源单据金额 |
|---|---|---|---|---|
| 撤销 | 删除账单（先写 oplog） | 随账单删除 | 减 `Σ actual_amount`；在途/已核分别回退 | 不动 |
| 驳回 | 保留，audit_status=2 | 明细失效 | 减 `Σ actual_amount` | 不动 |
| 取消审核 | 回到待审核 | 仍有效，转回在途 | 不变 | 不动 |
| 取消结算 | 回到已审核未结算 | 仍有效，已核转在途 | 不变 | 不动 |
| 结算 | 已结算 | 有效，在途转已核 | 不变 | 不动 |

**绝对禁止：撤销时把费用行“整笔清零”。** 只减本账单实际核销金额，剩余占用重算（luohuo 数例见 `design/verification-design.md` §2.5）。

### §4.6 防并发与幂等

- 发起核销：对本次涉及的源单据（运单/车次）按 ID 升序 `SELECT ... FOR UPDATE`；锁内重算剩余额度、按科目顺序拆分；不足则整体回滚并返回 409 + 占用账单号（沿用 `crud/verification.py:968-1042` 的思路）。
- 幂等：请求头 `Idempotency-Key` + `biz_verification_oplog.idem_key` 唯一查重；重复提交返回同一账单。
- 审核/结算：用条件更新（`WHERE id=? AND audit_status=0` / `AND settle_status=0`）防止并发重复操作，不引入 luohuo 的 `version` 列（yunshu 现有表无乐观锁规范）。

### §4.7 占用即冻结（yunshu 必须新增的跨模块约束）

任何费用行“已核 + 在途 > 0”即冻结，禁止修改该费用金额或取消产生该费用的业务。需接入的 yunshu 入口：

| # | 入口 | 方法/位置 | 冻结范围 |
|---|---|---|---|
| 1 | 开单/改单 | `WaybillService` 创建与 `amend`（`operation/service/WaybillService.java:225、379、451`） | 运单收入四项、现返/欠返、代收款 |
| 2 | 车次费用保存 | `TripFeeService.save`（`transport/service/TripFeeService.java:122`） | FEE0010/11/12/13 |
| 3 | 到站卸车费 | `TripUnloadService.saveArrivalFees`（`transport/service/TripUnloadService.java:835`） | FEE0019/20 |
| 4 | 派送费 | `DispatchService`（`delivery/service/DispatchService.java:213、313、402`） | FEE0022/26 |
| 5 | 外转费 | `TransferOutService`（`transfer/service/TransferOutService.java:182、249`） | FEE0023/27 |

统一实现一个校验服务（如 `VerificationFreezeService.assertNotOccupied(sourceType, sourceId, feeCodes)`），各入口保存前调用；返回 409 并提示占用账单号。**这是本模块最大的回归面。**

---

## §5 账单中心：生成口径、状态流转与对账

### §5.1 账单生成口径

- **一次提交生成 1 张 SOA 账单**（可含多张运单/车次、多条明细），业务类型由 Tab 固定映射（§3.2）。
- 账单号：`SOA + yyyyMMdd + 4 位日流水`（如 `SOA202612020001`）；结算单号：`RAB + yyyyMMdd + 4 位日流水`；全公司统一序列，不分机构号段（沿用 luohuo C10）。
- 账单金额：`total_amount = Σ( sign × item.actual_amount )`。普通 Tab `sign=1`；仅“全部”Tab 的返款明细 `sign=-1`（Q1 拍板后启用）。
- 明细行：一行 = 一张源单据的一个费用项；`actual_amount > 0`，部分核销时 `0 < actual_amount ≤ 未核金额`；源单据快照落账单明细。
- 账单归属机构：`dept_id` = 发起人当前机构；明细 `dept_id` = 源费用归属机构快照。
- 账单类型 `bill_type`：1 运单收付款 / 2 车次收付款 / 3 手工单据（本期不产生）。

### §5.2 状态流转

```
[待审核 0 / 未结算 0]
   ├─ 审核通过 ─────────────► [已审核 1 / 未结算 0]（在途）
   │        │                          ├─ 结算 ─────► [已审核 1 / 已结算 1]
   │        │                          │                └─ 取消结算 ─► [已审核 1 / 未结算 0]
   │        └─ 取消审核（原因必填）◄────┘
   ├─ 驳回（意见必填）────────► [已驳回 2 / 未结算 0]（释放占用）
   └─ 撤销（物理/逻辑删除，写 oplog）
```

| 动作 | 允许状态 | 结果 | 权限点 |
|---|---|---|---|
| 审核通过 | 待审核 | 已审核 | finance:bill:audit |
| 驳回 | 待审核，意见必填 | 已驳回 | finance:bill:audit |
| 取消审核 | 已审核且未结算，原因必填 | 待审核 | finance:bill:unaudit |
| 结算 | 已审核且未结算，生成 RAB | 已结算 | finance:bill:settle |
| 取消结算 | 已结算，原因必填，旧 RAB 作废 | 已审核未结算 | finance:bill:unsettle |
| 撤销 | 待审核/已驳回 | 删除 + oplog | finance:bill:revoke |

- **审核人 ≠ 发起人**（超管除外，沿用 luohuo C18）；审核、结算权限分离。
- 已审核不允许撤销；已结算不允许撤销/取消审核，必须先取消结算。

### §5.3 对账口径（账单 ↔ 费用台账）

对账不新增报表也能自洽，先定义 4 条必须成立的不变量，供接口/验收校验：

1. 单账单：`total_amount = Σ(sign × actual_amount)`，且 `item_count = 明细行数`。
2. 单费用行：`fee_amount − 已核 − 在途 = 未核 ≥ 0`；任何时刻不得为负。
3. 单账单：`audit_status=1` 才允许 `settle_status=1`；不存在 `audit_status=0 且 settle_status=1`。
4. 账单列表合计 = 当前筛选条件下全部账单 `total_amount` 之和（不分页），与明细求和一致。

账单中心本期按账单维度对账；按收支方式/业务类型/机构/期间的汇总报表放 P1。

### §5.4 撤销的删除方式（**与 luohuo 的差异点**）

luohuo 定稿为“物理 DELETE + 写 oplog”（`design/verification-design.md` C06；`crud/verification.py:1768-1830`）。yunshu 全库规范是逻辑删除 `deleted=0/1`，且数据权限拦截器依赖 `deleted` 过滤。建议：

- **改为逻辑删除**：账单/明细/结算记录置 `deleted=1`，写 `biz_verification_oplog`；所有余额查询显式带 `deleted=0`（MyBatis-Plus `@TableLogic` 自动）。
- 好处：与 yunshu 规范一致、可追溯、不破坏外键式排查；账单号仍不复用（序列不回退）。
- 风险：所有占用/余额 SQL 必须确认 `@TableLogic` 生效，避免把已撤销账单计入占用。
- 若家伟坚持物理删除，则沿用 luohuo，但需接受与 yunshu 规范不一致（Q5）。

---

## §6 收支方式管理：数据模型与引用方式

### §6.1 数据模型（沿用 luohuo §4.1，补 yunshu 规范字段）

| 字段 | 类型 | 说明 |
|---|---|---|
| channel_type | TINYINT | 1 微信 / 2 支付宝 / 3 银行卡 / 4 其他 / 5 现金 |
| channel_name | VARCHAR(64) | 收支名称；同机构内不可重名（应用层校验） |
| usage_type | TINYINT | 1 仅收款 / 2 仅付款 / 3 收付款 |
| account_name | VARCHAR(128) | 账户名称/户名 |
| bank_name | VARCHAR(64) | 开户银行；`channel_type=3` 必填 |
| account_no | VARCHAR(64) | 银行账号或收款码；`channel_type=3` 必填 |
| dept_id | BIGINT | 所属机构（数据权限锚点） |
| status | TINYINT | 1 启用 / 0 停用；停用后新账单不可选 |
| remark | VARCHAR(500) | 配置备注，不进账单摘要、不落快照 |
| create_by/create_time/update_by/update_time/deleted | — | yunshu 审计/逻辑删除规范 |

> 来源：`luohuo/backend/app/models/verification.py:36-71`；`design/verification-design.md` §4.1、§2.8；前端字段 `frontend/src/views/system/payChannel/index.vue:123-130、179-181`。

### §6.2 在业务单据上的引用方式

- **只有核销账单引用收支方式**：`pay_channel_id` + 5 项快照 `pay_channel_type / pay_channel_name / account_name / bank_name / account_no`。
- 运单、车次、派送、外转等业务表**不新增收支方式字段**（收支方式是“资金收付方式”，不是业务费用属性）。
- 发起核销下拉只显示：`status=1` + `usage_type` 与方向匹配（收款→1/3，付款→2/3）+ 当前机构可见。
- 选择后只带出账户名称/开户银行/账号；**不覆盖**对手方、电话、经办人、摘要。
- 历史账单只读快照，不 JOIN 主表；收支方式改名/停用/改账号不影响历史账单。

### §6.3 账单上的对手方与摘要（沿用 luohuo §2.8/§2.9）

- 对手方单字段 `counterparty_name`，手工录入、非必填；标签随方向：收款→“付款人”，付款→“收款人”；另存 `counterparty_role`（1 付款人 / 2 收款人）防历史翻转。
- 摘要 `summary` 必填、≤200 字，前后端双校验；不从收支方式备注带出。
- 联系电话 `counterparty_phone`、经办人 `agent_name` 非必填。

---

## §7 表结构设计（DDL 草案，**未执行**）

> 约定：沿用 yunshu 命名——`dept_id`、`deleted`、`create_by/create_time/update_by/update_time`；金额 `DECIMAL(14,2)`（与 `biz_waybill_fee.amount` 对齐）；字符集 `utf8mb4_0900_ai_ci`。
> 建议迁移文件：`V49__verification_bill_tables.sql`、`V50__verification_menu_perms.sql`（本次不创建）。

### §7.1 `sys_pay_channel` 收支方式

```sql
CREATE TABLE `sys_pay_channel` (
  `id`            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `channel_type`  TINYINT UNSIGNED NOT NULL COMMENT '收支方式：1微信 2支付宝 3银行卡 4其他 5现金',
  `channel_name`  VARCHAR(64) NOT NULL COMMENT '收支名称，同机构内不可重名',
  `usage_type`    TINYINT UNSIGNED NOT NULL COMMENT '用途：1仅收款 2仅付款 3收付款',
  `account_name`  VARCHAR(128) NULL COMMENT '账户名称/户名',
  `bank_name`     VARCHAR(64) NULL COMMENT '开户银行；channel_type=3 必填',
  `account_no`    VARCHAR(64) NULL COMMENT '银行账号或收款码；channel_type=3 必填',
  `dept_id`       BIGINT UNSIGNED NOT NULL COMMENT '所属机构（数据权限）',
  `status`        TINYINT NOT NULL DEFAULT 1 COMMENT '1启用 0停用；停用不可被新账单引用',
  `remark`        VARCHAR(500) NULL COMMENT '配置备注',
  `create_by`     BIGINT UNSIGNED NULL COMMENT '创建人',
  `create_time`   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_by`     BIGINT UNSIGNED NULL COMMENT '修改人',
  `update_time`   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
  `deleted`       TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除：0正常 1删除',
  PRIMARY KEY (`id`),
  KEY `idx_pay_channel_dept` (`dept_id`,`status`),
  KEY `idx_pay_channel_name` (`dept_id`,`channel_name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='收支方式表（核销收付款账户，按机构维护）';
```

### §7.2 `biz_verification_bill` 核销账单主表

```sql
CREATE TABLE `biz_verification_bill` (
  `id`                    BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `bill_no`               VARCHAR(20) NOT NULL COMMENT '账单号 SOA+yyyyMMdd+4位日流水，物理/逻辑删除后不复用',
  `dept_id`               BIGINT UNSIGNED NOT NULL COMMENT '核销机构（发起人当前机构）',
  `bill_type`             TINYINT NOT NULL COMMENT '1运单收付款 2车次收付款 3手工单据',
  `business_type`         TINYINT NOT NULL COMMENT '1运费收付 2返款支付 3运输费支付 4落货费支付 5外转费支付 6派送费支付 7代收款代收',
  `pay_direction`         TINYINT NOT NULL COMMENT '1收款 2付款（由业务类型固定推导）',
  `total_amount`          DECIMAL(14,2) NOT NULL COMMENT '账单金额=Σ(sign×明细实际核销)',
  `audit_status`          TINYINT NOT NULL DEFAULT 0 COMMENT '0待审核 1已审核 2已驳回',
  `settle_status`         TINYINT NOT NULL DEFAULT 0 COMMENT '0未结算 1已结算',
  `pay_channel_id`        BIGINT UNSIGNED NULL COMMENT '收支方式ID',
  `pay_channel_type`      TINYINT NULL COMMENT '收支方式类型快照',
  `pay_channel_name`      VARCHAR(64) NULL COMMENT '收支名称快照',
  `account_name`          VARCHAR(128) NULL COMMENT '户名快照',
  `bank_name`             VARCHAR(64) NULL COMMENT '开户银行快照',
  `account_no`            VARCHAR(64) NULL COMMENT '账号/收款码快照',
  `counterparty_name`     VARCHAR(128) NULL COMMENT '对手方名称（手工，非必填）',
  `counterparty_phone`    VARCHAR(20) NULL COMMENT '对手方电话',
  `agent_name`            VARCHAR(64) NULL COMMENT '经办人',
  `counterparty_role`     TINYINT NULL COMMENT '1付款人 2收款人',
  `summary`               VARCHAR(200) NOT NULL COMMENT '摘要（必填，≤200字）',
  `item_count`            INT NOT NULL DEFAULT 0 COMMENT '明细行数',
  `verify_time`           DATETIME NULL COMMENT '核销时间',
  `verify_by`             BIGINT UNSIGNED NULL COMMENT '核销人ID',
  `verify_by_name`        VARCHAR(50) NULL COMMENT '核销人姓名快照',
  `audit_time`            DATETIME NULL COMMENT '审核时间',
  `audit_by`              BIGINT UNSIGNED NULL COMMENT '审核人ID',
  `audit_by_name`         VARCHAR(50) NULL COMMENT '审核人姓名快照',
  `audit_remark`          VARCHAR(500) NULL COMMENT '审核意见（驳回必填）',
  `cancel_audit_time`     DATETIME NULL COMMENT '取消审核时间',
  `cancel_audit_by`       BIGINT UNSIGNED NULL COMMENT '取消审核人ID',
  `cancel_audit_by_name`  VARCHAR(50) NULL COMMENT '取消审核人姓名快照',
  `cancel_audit_reason`   VARCHAR(500) NULL COMMENT '取消审核原因（必填）',
  `settle_no`             VARCHAR(20) NULL COMMENT '结算单号 RAB+yyyyMMdd+4位日流水',
  `settle_time`           DATETIME NULL COMMENT '结算时间',
  `settle_by`             BIGINT UNSIGNED NULL COMMENT '结算人ID',
  `settle_by_name`        VARCHAR(50) NULL COMMENT '结算人姓名快照',
  `settle_remark`         VARCHAR(500) NULL COMMENT '结算备注',
  `cancel_settle_time`    DATETIME NULL COMMENT '取消结算时间',
  `cancel_settle_by`      BIGINT UNSIGNED NULL COMMENT '取消结算人ID',
  `cancel_settle_by_name` VARCHAR(50) NULL COMMENT '取消结算人姓名快照',
  `cancel_settle_reason`  VARCHAR(500) NULL COMMENT '取消结算原因（必填）',
  `create_by`             BIGINT UNSIGNED NULL COMMENT '创建人',
  `create_time`           DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_by`             BIGINT UNSIGNED NULL COMMENT '修改人',
  `update_time`           DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
  `deleted`               TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除：0正常 1撤销/删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_bill_no` (`bill_no`),
  UNIQUE KEY `uk_settle_no` (`settle_no`),
  KEY `idx_bill_dept_time` (`dept_id`,`create_time`),
  KEY `idx_bill_status` (`audit_status`,`settle_status`),
  KEY `idx_bill_business` (`business_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='核销账单主表';
```

### §7.3 `biz_verification_item` 核销账单明细

```sql
CREATE TABLE `biz_verification_item` (
  `id`                  BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `bill_id`             BIGINT UNSIGNED NOT NULL COMMENT '账单ID',
  `fee_id`              BIGINT UNSIGNED NULL COMMENT 'biz_waybill_fee.id；收入支付方式拆分为空',
  `source_type`         TINYINT NOT NULL COMMENT '1运单 2车次 3子车次（目的网点）',
  `source_id`           BIGINT UNSIGNED NOT NULL COMMENT '来源单据ID',
  `source_no`           VARCHAR(64) NOT NULL COMMENT '来源单号快照（运单号/车次号/子车次号）',
  `dept_id`             BIGINT UNSIGNED NOT NULL COMMENT '费用归属机构快照',
  `customer_id`         BIGINT UNSIGNED NULL COMMENT '客户ID快照',
  `customer_name`       VARCHAR(128) NULL COMMENT '客户名称快照',
  `source_status`       TINYINT NULL COMMENT '源单据状态快照',
  `source_status_name`  VARCHAR(50) NULL COMMENT '源单据状态名称快照',
  `source_relate_no`    VARCHAR(64) NULL COMMENT '关联单号快照',
  `source_ship_no`      VARCHAR(64) NULL COMMENT '车次号快照',
  `source_dest_name`    VARCHAR(50) NULL COMMENT '目的网点名称快照（子车次费用）',
  `source_cargo`        VARCHAR(255) NULL COMMENT '货物名称快照',
  `fee_code`            VARCHAR(16) NOT NULL COMMENT '费用编码：INC01-04 或 FEE00xx',
  `fee_name`            VARCHAR(64) NOT NULL COMMENT '费用名称快照',
  `fee_category`        TINYINT NOT NULL COMMENT '1收入 2成本 3代收 4代付',
  `sign`                TINYINT NOT NULL DEFAULT 1 COMMENT '1加项 2减项；仅“全部”Tab 的返款明细为2',
  `fee_amount`          DECIMAL(14,2) NOT NULL COMMENT '费用金额快照',
  `verified_before`     DECIMAL(14,2) NOT NULL DEFAULT 0 COMMENT '本次前已核（已结算）快照',
  `pending_before`      DECIMAL(14,2) NOT NULL DEFAULT 0 COMMENT '本次前在途占用快照',
  `actual_amount`       DECIMAL(14,2) NOT NULL COMMENT '本次实际核销金额（>0）',
  `verify_time`         DATETIME NULL COMMENT '核销时间',
  `settle_time`         DATETIME NULL COMMENT '结算时间',
  `verify_by_name`      VARCHAR(50) NULL COMMENT '核销人姓名快照',
  `audit_by_name`       VARCHAR(50) NULL COMMENT '审核人姓名快照',
  `settle_by_name`      VARCHAR(50) NULL COMMENT '结算人姓名快照',
  `create_time`         DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time`         DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
  `deleted`             TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除：0正常 1随账单撤销',
  PRIMARY KEY (`id`),
  KEY `idx_item_bill` (`bill_id`),
  KEY `idx_item_fee` (`source_type`,`source_id`,`fee_code`),
  KEY `idx_item_fee_id` (`fee_id`),
  KEY `idx_item_dept` (`dept_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='核销账单明细（一行=一个单据的一个费用项）';
```

### §7.4 `biz_verification_settle` 结算记录

```sql
CREATE TABLE `biz_verification_settle` (
  `id`             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `bill_id`        BIGINT UNSIGNED NOT NULL COMMENT '账单ID',
  `settle_no`      VARCHAR(20) NOT NULL COMMENT '结算单号 RAB+yyyyMMdd+4位日流水',
  `bill_no`        VARCHAR(20) NOT NULL COMMENT '账单号快照',
  `settle_amount`  DECIMAL(14,2) NOT NULL COMMENT '本次结算金额',
  `status`         TINYINT NOT NULL DEFAULT 1 COMMENT '1有效 2已作废（取消结算）',
  `settle_by`      BIGINT UNSIGNED NULL COMMENT '结算人ID',
  `settle_by_name` VARCHAR(50) NULL COMMENT '结算人姓名快照',
  `settle_time`    DATETIME NOT NULL COMMENT '结算时间',
  `cancel_by`      BIGINT UNSIGNED NULL COMMENT '取消结算人ID',
  `cancel_by_name` VARCHAR(50) NULL COMMENT '取消结算人姓名快照',
  `cancel_time`    DATETIME NULL COMMENT '取消结算时间',
  `cancel_reason`  VARCHAR(500) NULL COMMENT '取消结算原因',
  `dept_id`        BIGINT UNSIGNED NOT NULL COMMENT '归属机构',
  `create_time`    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `deleted`        TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_settle_no` (`settle_no`),
  KEY `idx_settle_bill` (`bill_id`,`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='核销结算记录（旧号作废留痕，重结新号）';
```

### §7.5 `biz_verification_oplog` 操作日志

```sql
CREATE TABLE `biz_verification_oplog` (
  `id`            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `bill_no`       VARCHAR(20) NOT NULL COMMENT '账单号（删除后仍可追溯）',
  `bill_id`       BIGINT UNSIGNED NULL COMMENT '账单ID快照',
  `action`        TINYINT NOT NULL COMMENT '1发起 2审核通过 3驳回 4取消审核 5结算 6取消结算 7撤销',
  `operator_id`   BIGINT UNSIGNED NULL COMMENT '操作人ID',
  `operator_name` VARCHAR(50) NOT NULL COMMENT '操作人姓名快照',
  `op_time`       DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '操作时间',
  `amount`        DECIMAL(14,2) NOT NULL COMMENT '本次涉及金额',
  `bill_total`    DECIMAL(14,2) NULL COMMENT '动作时账单金额快照',
  `item_snapshot` JSON NULL COMMENT '明细快照 JSON；撤销必须写',
  `remark`        VARCHAR(500) NULL COMMENT '意见/原因/备注',
  `idem_key`      VARCHAR(64) NULL COMMENT '幂等键（发起时写入）',
  `dept_id`       BIGINT UNSIGNED NOT NULL COMMENT '机构ID',
  `create_by`     BIGINT UNSIGNED NULL COMMENT '写入人',
  `create_time`   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '写入时间',
  PRIMARY KEY (`id`),
  KEY `idx_oplog_bill_no` (`bill_no`),
  KEY `idx_oplog_action_time` (`action`,`op_time`),
  UNIQUE KEY `uk_oplog_idem` (`idem_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='核销操作日志（只增不删）';
```

### §7.6 `biz_verification_no_seq` 单号日流水

```sql
CREATE TABLE `biz_verification_no_seq` (
  `seq_date`    DATE NOT NULL COMMENT '流水日期',
  `prefix`      VARCHAR(8) NOT NULL COMMENT '前缀：SOA/RAB',
  `current_val` INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '当日已分配最大流水',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`seq_date`,`prefix`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='核销账单/结算单日流水（数据权限豁免）';
```

> 取号复用 yunshu 现有并发安全写法：`INSERT ... VALUES(..., LAST_INSERT_ID(1)) ON DUPLICATE KEY UPDATE current_val=LAST_INSERT_ID(current_val+1)` + `SELECT LAST_INSERT_ID()`（参照 `BizTripNoSeqMapper.java`）。

---

## §8 接口设计

统一前缀 `/api/v1/finance`，返回 `ApiResult<T>`，分页返回 `records/total/summary`。

### §8.1 核销管理

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/verification/page` | 核销首页分页。参数：`tab`（ALL/PREPAID/COLLECT/RETURN/MONTHLY/REBATE/TRANSPORT/LANDING/TRANSFER/DISPATCH/COD）、单号/客户/状态、各费用区间、`verifyStatus` 多选、日期区间、排序 |
| GET | `/verification/options/{tab}` | 该 Tab 费用列定义（编码/名称/顺序），供前端动态列 |
| POST | `/verification/start` | 发起核销；请求头 `Idempotency-Key`；返回账单详情 |
| GET | `/verification/waybill/{id}/info` | 运单详情“核销信息”Tab（只读） |
| GET | `/verification/trip/{id}/info` | 车次详情“核销信息”（只读） |

### §8.2 账单中心

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/bills/page` | 账单分页；`tab=audit/settle`、业务类型、审核/结算状态、收支方式、对手方、核销人、日期区间、金额区间、排序 |
| GET | `/bills/{id}` | 账单详情（含明细） |
| POST | `/bills/{id}/audit` | `{result:1通过/2驳回, remark}` |
| POST | `/bills/{id}/cancel-audit` | `{reason}` |
| POST | `/bills/{id}/settle` | `{remark}` |
| POST | `/bills/{id}/cancel-settle` | `{reason}` |
| POST | `/bills/{id}/revoke` | `{reason}` |
| GET | `/bills/oplogs` | 操作日志 |

### §8.3 收支方式

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/pay-channels/page` | 列表/筛选 |
| GET | `/pay-channels/options` | 发起核销下拉；参数 `payDirection` |
| POST | `/pay-channels` | 新增 |
| PUT | `/pay-channels/{id}` | 编辑 |
| PUT | `/pay-channels/{id}/status` | 启用/停用 |

---

## §9 页面设计

### §9.1 核销管理

- 顶部三组 Tab（收入 5 / 支出 5 / 代收代付 1），组间细分隔线；切换只换费用列与数据源。
- 列表列（顺序参考 luohuo `columns.js:48-94`，按 yunshu 字段调整）：
  `序号、勾选、单号、单据状态、客户、关联单号、到车时间、核销状态、核销金额、未核金额、核销中金额、已核金额、[费用列 1~4]、货物/数量/重量/体积、操作`。
  运输费/落货费为车次/子车次维度，列改为 `车次号/子车次号、车次名称、状态、归属机构、…`。
- 合计行：核销金额/未核/核销中/已核可合计；费用列合计显示 `—`（避免与抽屉金额重复，沿用 luohuo §3.2）。
- 勾选规则：仅 `未核金额 > 0` 可勾选；余额 0 时区分文案“已被在途账单占用 / 已全额核销”。
- 发起核销抽屉（复用 luohuo 页头结构）：
  - 第一行：对手方（标签随方向）、联系电话、经办人、摘要（必填≤200）。
  - 核销信息条：核销时间、收支方式（必填）、银行名称（含户名）、账号/收款码、核销金额（唯一权威，红色 700/22px 右对齐）。
  - 明细列：`勾选、实际核销（可编辑，默认未核）、[费用列]、已核金额、未核金额`；保存时按固定顺序逐费用项拆分落库。
- 按钮：发起核销（0 选中禁用）、重置、导出、列设置。

### §9.2 账单中心

- 两 Tab：账单审核 / 账单结算（结算 Tab 只含已审核，沿用 luohuo `crud/verification.py:1170-1172`）。
- 列（沿用 luohuo `bill.vue:416-449`，业务类型换 7 类）：
  `账单ID、业务类型、收付方向、账单金额、审核状态、结算状态、收支方式、付款人/收款人、核销人、核销时间、结算ID、结算时间、摘要、明细数、操作`；过程字段默认隐藏。
- 行内按钮按状态互斥：详情常驻；审核/取消审核（审核 Tab）；结算/取消结算（结算 Tab）；撤销（待审核/已驳回）。
- 审核/结算/详情用抽屉：账单信息条 + 核销页头（只读）+ 明细 + 审核意见/结算备注 + 按钮。
- 合计行：账单金额合计 = 全部筛选结果。

### §9.3 收支方式

- 列表列：收支名称、收支方式、用途、账户名称、开户银行、账号/收款码、状态、备注、操作。
- 新增/编辑弹窗：字段同 §6.1；银行卡时开户银行/账号必填；名称同机构查重。
- 启停开关；本期不提供删除入口（沿用 luohuo）。

### §9.4 存量页面嵌入

- 运单详情 `/operation/waybill/detail` 的“核销信息”Tab 当前为空态（`frontend/src/views/operation/waybill/detail.vue:72-74`），本期填充只读核销记录。
- 运单列表新增“运费结算状态”等派生列；车次列表新增“运输费/落货费结算状态”派生列。

---

## §10 权限与数据范围

### §10.1 菜单（**已存在，不新增**）

| 菜单ID | 名称 | 路由 | 组件（待实现） |
|---|---|---|---|
| 2301 | 核销管理 | `/finance/verification` | `finance/verification/index` |
| 2305 | 账单中心 | `/finance/bill-center` | `finance/billCenter/index` |
| 2306 | 收支方式 | `/finance/pay-method` | `finance/payMethod/index` |

> 证据：`V2__init_sys_menu_seed.sql:53、57、58`。当前均无 `perms`，需新增按钮权限种子 `V50`。

### §10.2 按钮权限点

| 页面 | 权限点 |
|---|---|
| 核销管理 | `finance:verification:list`（菜单）、`finance:verification:start`、`finance:verification:export` |
| 账单中心 | `finance:bill:list`、`finance:bill:audit`、`finance:bill:unaudit`、`finance:bill:settle`、`finance:bill:unsettle`、`finance:bill:revoke`、`finance:bill:export` |
| 收支方式 | `finance:pay_channel:list`、`finance:pay_channel:add`、`finance:pay_channel:edit`、`finance:pay_channel:toggle` |

前端沿用 `useUserStore().hasPerm(...)` 控制按钮（`frontend/src/stores/user.ts:51-53`）。

### §10.3 数据范围

- 新表全部带 `dept_id` 与 `create_by`；`DataScopeTables` 明确“新增业务表无需登记，必须自带 dept_id / create_by”（L8），由 MyBatis-Plus 数据权限拦截器自动过滤。
- 白名单豁免仅 `biz_verification_no_seq`（需登记）。
- 列表自动按 dept 过滤；详情/审核/结算/撤销在服务层再做一次归属校验（防 URL 直取）。
- 源费用以各自 `dept_id` 为准；账单以核销机构 `dept_id` 为准。

### §10.4 现状差异（需知悉）

yunshu 目前后端**没有接口级按钮权限校验**，按钮权限只在前端 `hasPerm` 生效；后端只有数据权限拦截器。本方案沿用现状，不另造权限框架。若要求后端也拦截，需要单独立项（Q10）。

---

## §11 与现有 yunshu 的对接点（回归面）

| # | 对接点 | 位置 | 处理方式 |
|---|---|---|---|
| 1 | 运单收入/返款/代收款字段 | `operation/entity/BizWaybill.java:153-199`；`V13__operation_waybill.sql:78-87` | 只读；不新增核销状态列 |
| 2 | 统一费用台账 | `transport/entity/BizWaybillFee.java`；`V42__unified_fee_detail.sql` | 只读 `row_type=1, fee_status=1, deleted=0` |
| 3 | 费用写入入口 | `WaybillService`、`TripFeeService.save`、`TripUnloadService.saveArrivalFees`、`DispatchService`、`TransferOutService` | 保存前调用冻结校验 |
| 4 | 运单列表/详情 | `WaybillQueryService`；`operation/waybill/detail.vue:72-74` | 加派生结算状态列；填充核销信息 Tab |
| 5 | 车次列表/详情 | `TripService`；`TripFeeService` | 加运输费/落货费结算状态派生列 |
| 6 | 单号 | `BizTripNoSeqMapper` 的 `LAST_INSERT_ID` 模式 | 新增 `biz_verification_no_seq` |
| 7 | 菜单/权限 | `sys_menu`、`PermissionService` | 复用 2301/2305/2306，补按钮种子 |
| 8 | 导出 | `modules/export` | 注册核销/账单两个导出模块（P1） |
| 9 | 列设置 | `sys_column_config`、`ColumnSettingTrigger` | 新列表接入列设置 |
| 10 | 前端范式 | `SmartTable`、`StatusTag`、`request.ts`、`menuToRoute.ts` | 直接复用，不引入新组件体系 |

---

## §12 沿用 luohuo vs 必须改

### §12.1 直接沿用（语义/字段/流程）

| 项 | luohuo 依据 |
|---|---|
| 5 表模型（bill/item/settle/oplog + pay_channel） | `models/verification.py:36-297`；`design/verification-design.md` §4 |
| 账单生命周期（待审核/已审核/已驳回 + 未结算/已结算） | `crud/verification.py:1501-1762` |
| 三态金额与占用矩阵 | `crud/verification.py:191-238、484-500`；设计 §2.3 |
| 部分核销（实际核销≤未核，按科目顺序拆分） | `crud/verification.py:978-1042`；前端 `columns.js:96-130` |
| 冲销按实核金额回退 | 设计 §2.5 |
| 收支方式字段、条件必填、快照 5 项 | `models/verification.py:36-71`；`schemas/verification.py:28-70`；设计 §2.8 |
| 对手方单字段 + 方向/角色快照 | 设计 §2.9 |
| SOA/RAB 单号（前缀+日期+4 位流水） | 设计 §4.6 |
| 摘要必填≤200、驳回必填意见、取消审核/取消结算必填原因 | `schemas/verification.py:96-136` |
| 审核人≠发起人 | 设计 C18；`crud/verification.py:1515-1525` |
| 账单中心两 Tab（审核/结算）与行内按钮互斥 | `frontend/.../bill.vue:4-43` |

### §12.2 必须改（含原因）

| # | 项 | luohuo 现状 | yunshu 改法 | 原因 |
|---|---|---|---|---|
| 1 | 费用载体 | `biz_fee_record` + `sys_fee_subject`（科目 ID/编码） | `biz_waybill_fee`（fee_id/fee_code）+ 运单支付方式字段 | yunshu 已统一费用台账（V42），收入拆项不在台账；不能另建一套费用主数据 |
| 2 | Tab 数量 | 7 Tab | 11 Tab（收入 5 + 支出 5 + 代收 1） | 需求新增“全部/现付/到付/回付/月结/运输费”，并把“代收货款”改为“代收款” |
| 3 | 业务类型 | 7 类（运费/落货费/返款/派送费/外转费/代收运费/代收货款） | 7 类（运费收付/返款支付/运输费支付/落货费支付/外转费支付/派送费支付/代收款代收） | 需求 §账单中心明确映射 |
| 4 | 机构字段 | `org_id` | `dept_id` | yunshu 数据权限锚点统一 dept_id |
| 5 | 删除字段 | `is_deleted` | `deleted` | yunshu 全库命名 |
| 6 | 撤销 | 物理 DELETE + oplog | 建议逻辑删除 `deleted=1` + oplog | yunshu 规范 + MyBatis-Plus @TableLogic + 数据权限 |
| 7 | 并发控制 | `version` 乐观锁 | 条件更新（`WHERE status=?`） | yunshu 现有表无 version 规范 |
| 8 | 结算状态 | 3 态（无部分结算） | 4 态（新增部分结算） | 需求 §3 明确要求 |
| 9 | 多目的网点 | 无 | 明细 `source_type=3`（子车次），落货费/到站付运输费按目的网点 | yunshu 车次一装多卸（`biz_trip_dest`，V28） |
| 10 | 收入拆项 | 按科目 SR01–SR04 | 按支付方式字段 INC01–INC04 | yunshu 现付/到付/回付/月结是运单支付拆分，不是科目 |
| 11 | 技术栈 | Python FastAPI + SQLAlchemy | Java 17 + Spring Boot 3.3 + MyBatis-Plus | 不能复制代码，只能复刻语义 |
| 12 | 菜单位置 | 收支方式在“系统管理” | 收支方式在“财务管理”2306 | yunshu 菜单种子已定 |
| 13 | “全部”Tab | 无 | 净额口径，明细需 `sign` 区分加/减项 | 需求新增；不处理会导致账单金额与方向矛盾（Q1） |

---

## §13 分期与验收

### §13.1 P0（本期）

1. 6 张表 + 序列 + 菜单按钮权限种子（Flyway V49/V50，待批准后执行）。
2. 收支方式 CRUD + 启停。
3. 核销管理：10 个分项 Tab（全部 Tab 视 Q1 结论）+ 筛选/排序/合计/勾选校验 + 发起核销抽屉（部分核销、按费用项拆行）+ 防并发。
4. 账单中心：列表 + 详情 + 审核/驳回/取消审核 + 结算/取消结算 + 撤销 + oplog。
5. 运单详情“核销信息”Tab；运单/车次列表派生结算状态。
6. 冻结守卫接入 5 个费用写入入口。

### §13.2 P1

- “全部”Tab（若本期未做）、批量审核/结算、导出、按收支方式/业务类型/期间的核销汇总报表。

### §13.3 验收用例（必须覆盖）

1. 运费 1,000 分两次核销 600/400：状态依次为部分核销→已核销；已核/在途/未核三态金额逐笔正确。
2. 提交 500 待审核后，可核余额减少 500；撤销后恢复；驳回后恢复。
3. 结算后已核 +500、在途 −500；取消结算反向；未核金额不变。
4. 并发两请求同时核销同一费用行，仅一个成功，另一个 409 且带占用账单号。
5. 已审核账单不能撤销；已结算账单不能撤销/取消审核。
6. 费用被占用后，改单/车次费用/卸车费/派送/外转保存均被 409 拦截。
7. 收支方式停用后不出现在下拉；历史账单快照不变。
8. 账单金额 = Σ明细（含“全部”Tab 的 sign 口径）；列表合计 = 全筛选结果。

---

## §14 待家伟拍板的问题清单

| # | 问题 | 选项 | 小助理建议 | 影响 |
|---|---|---|---|---|
| Q1 | “全部”Tab 的净额同时含收入与返款（付款），与“业务类型=运费收付/收款”冲突，如何处理？ | A. 一次提交拆两张账单（运费收付 + 返款支付）；B. 一张账单加 `sign`，允许混向；C. 本期不做“全部” | **B**：与需求“全部→运费收付、金额=四类运费−现返−欠返”字面一致；账单标记“含返款抵扣”，净额<0 按 Q11 处理。若财务要求方向严格单一，选 A | 账单表方向、明细 sign、账单中心展示 |
| Q2 | 运输费/落货费按“车次”还是“子车次（目的网点）”核销？ | A. 运输费按车次、落货费按子车次；B. 两者都按车次；C. 两者都按子车次 | **A**：到站付运输费、落货费天然按目的网点；现付/回付/油卡按车次 | 列表粒度、明细 source_type、核销快照 |
| Q3 | 收入四 Tab 是否确认按“支付方式字段”拆，而不是按费用科目？ | 是/否 | **是**：运单 `pay_method=5` 时四项可同时有值 | 核销对象与账单明细编码 |
| Q4 | 是否限制运单/车次状态才能核销？ | A. 不限制（同 luohuo）；B. 仅已签收/已卸车 | **A**：只要未核金额>0 即可；靠冻结守卫防改单 | 核销时点、改单风险 |
| Q5 | 撤销用物理删除还是逻辑删除？ | A. 逻辑删除 `deleted=1` + oplog；B. 物理 DELETE + oplog（luohuo 原样） | **A**：符合 yunshu 规范与 @TableLogic；单号仍不复用 | 所有余额 SQL、审计、数据权限 |
| Q6 | 审核人≠发起人是否强制？ | 是/否（超管除外） | **是**（沿用 luohuo C18） | 内控与测试 |
| Q7 | 收支方式按机构维护还是总部统一？ | A. 按 `dept_id`；B. 总部统一全局 | **A**：与 luohuo 按机构一致；总部可通过机构树下发 | 表字段、下拉范围 |
| Q8 | 账单中心是否要与现有“承运商对账/网点对账”打通？ | A. 本期独立；B. 打通结算 | **A**：核销账单是收付款单据，对账是另一条业务线 | 边界与工作量 |
| Q9 | 是否允许“部分结算”（一张账单只结算部分金额）？ | A. 整单全额结算；B. 支持部分结算 | **A**：需求“部分结算”指费用行跨账单累计，不是账单分批结算 | 结算表结构、状态机 |
| Q10 | 后端是否补接口级权限校验？ | A. 沿用现状（仅前端按钮权限+数据权限）；B. 本期补 | **A**：与平台现状一致；B 需单独立项 | 安全与工作量 |
| Q11 | “全部”Tab 净额为负（返款>运费）如何处理？ | A. 禁止提交并提示先按“返款”Tab 单独核销；B. 允许负数账单 | **A**：避免出现收款方向的负数账单 | 金额校验、账单展示 |
| Q12 | 收支方式在发起核销时是否必填？ | A. 必填；B. 可空，结算时再补 | **A**：需求流程明确“录入收支方式” | 表单校验、账单快照 |

---

## 附录 A：luohuo 逐项查证清单

| 查证对象 | 文件/位置 | 关键结论 |
|---|---|---|
| 设计定稿 | `luohuo/design/verification-design.md` §2.1–§2.9、§3.2–§3.4、§4.1–§4.6、C01–C23 | 7 Tab、部分核销、占用公式、5 表、单号、收支方式快照、撤销物理删除 |
| 表结构 | `luohuo/backend/app/models/verification.py:36-297` | 5 表逐字段（pay_channel/bill/item/settle/oplog） |
| DDL 草案 | `luohuo/design/verification-ddl.sql` | 建表/索引/唯一键 |
| 请求模型 | `luohuo/backend/app/schemas/verification.py:14-136` | BUSINESS_TYPE_MAP、摘要/驳回/原因校验 |
| 核心 CRUD | `luohuo/backend/app/crud/verification.py` | `_occupancy_map:191-238`、`_calc_verify_status:484-500`、`fee_settle_map:504-569`、`start_verification:886-1150`、`audit_bill:1501-1560`、`settle_bill:1602-1701`、`cancel_settle_bill:1703-1762`、`revoke_bill:1768-1830`、`list_pay_channels:1881-2020` |
| API | `luohuo/backend/app/api/v1/biz/verification.py:57-550` | 列表/发起/账单/审核/结算/撤销/收支方式/运单核销 Tab |
| 前端核销页 | `luohuo/frontend/src/views/biz/verification/index.vue`、`columns.js:22-130` | 三组 Tab、四态金额列、抽屉列序、勾选规则 |
| 前端账单页 | `luohuo/frontend/src/views/biz/verification/bill.vue:4-43、416-449` | 审核/结算两 Tab、行内按钮、21+ 列 |
| 前端收支方式 | `luohuo/frontend/src/views/system/payChannel/index.vue:68-96、123-130、179-181` | 字段、银行卡必填、启停 |
| 前端 API | `luohuo/frontend/src/api/biz/verification.js` | 接口路径与动作 |

## 附录 B：yunshu 逐项查证清单

| 查证对象 | 文件/位置 | 关键结论 |
|---|---|---|
| 技术栈 | `backend/pom.xml:7-62` | Spring Boot 3.3.5 / Java 17 / MyBatis-Plus 3.5.7 / Flyway |
| 运单字段 | `backend/src/main/resources/db/migration/V13__operation_waybill.sql:78-87`；`operation/entity/BizWaybill.java:153-199` | 现付/到付/回付/月结、现返/欠返、代收货款、状态、pay_method |
| 车次 | `V28__trip_base_tables.sql:7-117` | 车次成本字段、子车次到站费用、状态枚举 |
| 费用配置 | `V31__fee_type_config.sql:34-49`；`V39__fee_type_sort_and_reserved_items.sql:41-43`；`V44__enable_direct_cost_fee_types.sql` | FEE0010-13/19/20/22-27 编码与启停 |
| 到站付 | `V36__arrival_transport_fee_per_dest.sql:5-42` | FEE0012 改为按子车次 |
| 统一台账 | `V42__unified_fee_detail.sql:13-52`；`transport/entity/BizWaybillFee.java` | 来源事实/分摊/快照三层，fee_status/deleted/dept_id |
| 台账写入 | `FeeLedgerService.java:92-321` | 收入、返款、代收、派送、外转、车次/子车次写入点 |
| 费用编辑 | `TripFeeService.java:122-175`；`TripUnloadService.java:835-858` | 车次费用与到站费用保存 |
| 派送/外转 | `DispatchService.java:213/313/402`；`TransferOutService.java:182/249` | FEE0022/26、FEE0023/27 写入 |
| 菜单 | `V1__init_sys_menu.sql`；`V2__init_sys_menu_seed.sql:53/57/58`；`V37__finance_config_menu.sql` | 2301/2305/2306 已存在，财务父节点 1013 |
| 权限 | `PermissionService.java`；`frontend/src/stores/user.ts:51-53` | 菜单并集、按钮 perms 前端判定 |
| 数据权限 | `common/datascope/DataScopeTables.java:8`；`DataScopeInterceptor.java` | 新业务表必须带 dept_id/create_by |
| 前端范式 | `components/base/SmartTable.vue`；`views/finance/config/components/FeeTypePanel.vue`；`utils/request.ts`；`router/menuToRoute.ts` | 列表/筛选/列设置/抽屉/请求封装 |
| 运单详情 | `frontend/src/views/operation/waybill/detail.vue:72-74` | “核销信息”Tab 现为空态，待填充 |

---

**本文档未执行任何 SQL、未修改任何代码、未提交。等待家伟对 §14 问题拍板后进入开发。**
