# 核销管理 / 账单中心 / 收支方式管理 · 设计方案 v1.3

> 日期：2026-12-02　作者：小助理　状态：**设计稿 v1.3，Q1–Q15 已拍板；本版补充批量核销、弹窗明细结构、列表交互规范与列拆分**
> 边界：本轮只出设计，**不写业务代码、不执行任何 DDL/DML、不改现有表**。
> 输入：`/Users/apple/Desktop/核销管理&账单中心&收支方式需求.docx`；家伟 2026-12-02 对 v1.0 §14、v1.1 §14.2 的逐项拍板，以及 v1.3 的四条补充要求（批量核销、一行一单弹窗、三态金额命名、列表规范）。
> 核对方式：luohuo 侧逐文件查设计文档、表结构、CRUD/API、前端页面；yunshu 侧逐文件查迁移 DDL、实体、服务、菜单权限、前端范式。文末附查证清单。

## v1.3 变更记录

| 项 | v1.2 | v1.3（按补充要求） |
|---|---|---|
| 批量核销 | 未明确 | 列表页勾选多行 → 一张账单承载多张单据；同一账单一个收支方式、不可跨机构；单批上限 100 单；整单原子提交 |
| 弹窗明细 | 一行一条费用明细 | **一行一张单据**，每个费用项一个独立勾选框 + 可改金额；未勾选项保持未核；合计与净额随勾选实时变化；全不勾拦截 |
| 三态金额命名 | 文档混用“未核/在途/已核” | 统一为 **未核金额 / 核销中金额 / 已核金额**，文档、原型、后续代码文案一致；不再用“在途”作为界面列名 |
| 列表规范 | 仅全局筛选 | 三类列表统一支持**表头列筛选（文本/下拉/数值区间）、列排序、单元格复制**，见 §16.4 |
| 账单列拆分 | “账单类型 / 业务类型”合并一列 | 拆为 **账单类型** 与 **业务类型** 两列，各自独立筛选、排序、复制 |
| 业务类型名称 | 运费收付/返款支付/运输费支付/落货费支付/外转费支付/派送费支付/代收款代收 | 统一改为 **运费/返款/运输费/落货费/外转费/派送费/代收款**；仅展示名变更，枚举值不变，见 §16.6 |

## v1.2 变更记录（历史）

| 项 | v1.1 | v1.2（按拍板） |
|---|---|---|
| Q2 | 运输费与落货费均按子车次（待 Q13） | **运输费按车次（FEE0010/11/13）；落货费按子车次（FEE0012/19/20）**；到站运输费继续放在落货费 Tab |
| Q13 | 待确认运输费按子车次的分摊口径 | **关闭**：运输费不按子车次，直接取现有车次级费用，不新增分摊算法 |
| Q14 | 待确认 | **A：落货费 Tab 的业务类型仍为“4 落货费”，明细用 FEE0012 区分到站运输费** |
| Q15 | 待确认 | **A：本期不建对账空壳页面/按钮权限，只做账单中心承接能力** |

## v1.1 变更记录（历史）

| 项 | v1.0 | v1.1（按拍板） |
|---|---|---|
| Q1 全部 Tab | 建议拆单 | **B：一张账单 + 明细 `sign`，金额=四类运费−现返−欠返** |
| Q2 运输费/落货费 | 运输费按车次、落货费按子车次 | **v1.1 过渡口径：到站运输费移入落货费 Tab；运输费与落货费均按子车次（待 Q13）**；v1.2 已回退为运输费按车次 |
| Q3 收入拆分 | 待确认 | **是：按运单支付方式字段 INC01–INC04** |
| Q4 状态限制 | 建议不限制 | **A：不限制** |
| Q5 撤销 | 建议逻辑删除 | **A：逻辑删除 `deleted=1` + oplog** |
| Q6 审核人≠发起人 | 建议强制 | **否：不做运行时校验，改由按钮权限控制** |
| Q7 收支方式归属 | 建议按机构 | **A：按 `dept_id`** |
| Q8 对账打通 | 建议独立 | **B：打通，网点对账 + 承运商对账进入账单中心** |
| Q9 部分结算 | 建议整单全额 | **A：整单全额结算** |
| Q10 后端接口权限 | 建议沿用现状 | **A：沿用现状，不补后端接口级校验** |
| Q11 全部 Tab 净额为负 | 建议禁止 | **A：禁止提交** |
| Q12 收支方式必填 | 建议必填 | **必填**（零净额对账账单除外，见 §5.5） |

> **Q2 最终澄清（v1.2）**：家伟确认“不是运输费也按子车次，仅仅是到站运输费按子车次，因为到站运输费是落到子车次上的”。因此最终口径为：**运输费 Tab = 现付运输费 + 回付运输费 + 现付油卡费，按车次核销；落货费 Tab = 到站运输费 + 到站卸车费 + 到站其他费，按子车次核销**。v1.1 中“运输费也按子车次”的过渡口径及 Q13 分摊问题全部作废。

---

## §0 结论速览

| 项 | 结论 |
|---|---|
| 模块落点 | 核销管理=`/finance/verification`、账单中心=`/finance/bill-center`、收支方式=`/finance/pay-method`；三个菜单 **yunshu 已存在**（V2 种子 2301/2305/2306），当前无页面实现，只需补组件与按钮权限 |
| 对账落点 | 网点对账=`2302 /finance/branch-recon`、承运商对账=`2303 /finance/carrier-recon`；两菜单已存在，本期只做“账单中心承接能力”，对账页面由后续方案实现 |
| 新增表 | 6 张：`sys_pay_channel`、`biz_verification_bill`、`biz_verification_item`、`biz_verification_settle`、`biz_verification_oplog`、`biz_verification_no_seq` |
| 改存量表 | **0 张**；运单/车次只加“派生展示列”，不落核销状态列。对账模块以后若需回写代收付款状态，由其自身迁移负责 |
| 核销对象 | 收入：运单 4 个支付方式字段；支出：运单/车次/子车次费用；**运输费按车次，落货费（含到站运输费）按子车次** |
| 状态口径 | 费用级核销状态 5 态、账单审核 3 态、账单结算 2 态、费用结算状态 **4 态（含部分结算）** |
| 账单类型 | 1 运单收付款 / 2 车次收付款 / 3 手工 / **4 承运商对账 / 5 网点对账** |
| 业务类型 | 1 运费 / 2 返款 / 3 运输费 / 4 落货费 / 5 外转费 / 6 派送费 / 7 代收款 / **8 承运商往来 / 9 网点往来** |
| 沿用 luohuo | 5 表模型、账单生命周期、占用/部分核销公式、冲销按实核金额回退、收支方式字段与快照、SOA/RAB 单号、对账账单共用 bill/item（承运商/客户对账已有先例） |
| 必须改 | 费用载体改为 `biz_waybill_fee+运单支付方式字段`；11 Tab；`org_id→dept_id`；逻辑删除；结算状态加“部分结算”；**取消“审核人≠发起人”校验**；**承运商/网点对账共用账单中心** |
| 最大回归面 | 5 类费用写入入口的“占用即冻结”：运输费按车次冻结、落货费按子车次精确冻结 |
| 仍待定 | **无**；Q1–Q15 全部拍板关闭 |

---

## §1 需求口径还原（不增不减）

### §1.1 三个模块

1. **核销管理**：按费用明细分 Tab，批量选择运单/车次费用发起核销，支持改核销金额（部分核销）。
2. **账单中心**：完全参考 luohuo 账单中心；业务类型按 Tab 固定映射；同时承接网点对账、承运商对账结果。
3. **收支方式管理**：完全参考 luohuo 收支方式。

核销流程：`发起核销 → 录入收支方式/修改核销金额 → 审核 → 结算`。

### §1.2 11 个 Tab（按 Q2 补充口径更新）

| 分组 | Tab | 需求口径 | v1.1 粒度 |
|---|---|---|---|
| 收入 | 全部 | 批量核销运单的现付、到付、回付、月结、现返、欠返；核销金额=现付+到付+月结+回付−现返−欠返 | 运单 |
| 收入 | 现付 | 核销运单现付运费；核销金额=现付运费 | 运单 |
| 收入 | 到付 | 核销运单到付运费；核销金额=到付运费 | 运单 |
| 收入 | 回付 | 核销运单回付运费；核销金额=回付运费 | 运单 |
| 收入 | 月结 | 核销运单月结运费；核销金额=月结运费 | 运单 |
| 支出 | 返款 | 核销运单现返、欠返；核销金额=现返+欠返 | 运单 |
| 支出 | 运输费 | 核销现付运输费、回付运输费、现付油卡费；核销金额=三项之和 | **车次** |
| 支出 | 落货费 | 核销到站运输费、到站卸车费、到站其他费；核销金额=三项之和 | **子车次** |
| 支出 | 外转费 | 核销运单外转费、外转送货费；核销金额=两项之和 | 运单 |
| 支出 | 派送费 | 核销运单派送费、派送其他费；核销金额=两项之和 | 运单 |
| 代收代付 | 代收款 | 核销运单代收款；核销金额=代收款 | 运单 |

> 与 v1.0 的差异：`FEE0012 到站付运输费` 从“运输费”移到“落货费”Tab；运输费 Tab 不再包含到站付运输费。这是 Q2 补充的直接结果。

### §1.3 核心字段与三态金额

需求要求：核销金额、未核金额、核销中金额、已核金额、核销状态、核销/审核/结算时间与操作员；且“每个费用字段都要有三个状态金额字段”。

**设计结论：三态金额是派生值，不新增物理列。** 同一费用可多次核销、可冲销，静态列只能保留最后一次；yunshu 已有 `biz_waybill_fee` 台账，按账单明细实时汇总即可。接口按“费用字段 × 三态”返回，前端只渲染，不落库。

### §1.4 状态枚举

- 费用级核销状态：`无需核销 / 未核销 / 核销中 / 部分核销 / 已核销`
- 费用结算状态：`无需结算 / 未结算 / 部分结算 / 已结算`
- 运单“运费结算状态”与现付、到付、回付、月结四个子状态联动。

---

## §2 模块边界与数据流

### §2.1 边界

| 模块 | 职责 | 不做什么 |
|---|---|---|
| 收支方式管理 | 维护收款/付款账户，按机构启用/停用 | 不直接挂运单；不参与费用计算；历史账单只读快照 |
| 核销管理 | 读源费用、算可核余额、发起核销、部分核销、按科目拆明细 | 不改运单/车次费用金额；不改源单据状态；不做审核结算 |
| 账单中心 | 所有账单（核销 + 两类对账）的查询、审核/驳回/取消审核、结算/取消结算、撤销、操作日志；按 `bill_type` 分支展示 | 不定义对账取数公式；不做银行流水匹配（P2） |
| 网点对账（后续） | 按网点/客户维度取数、算净额、生成 `bill_type=5` 对账单 | 不自己做审核/结算，统一进账单中心 |
| 承运商对账（后续） | 按承运商维度取数、算净额、生成 `bill_type=4` 对账单 | 不自己做审核/结算，统一进账单中心 |

### §2.2 数据流

```
biz_waybill（现付/到付/回付/月结、现返/欠返、代收货款）
biz_waybill_fee（row_type=1 来源事实）
biz_trip_waybill / biz_trip_waybill_fee（落货费/到站运输费按子车次取数）
        │ 只读（有效行：fee_status=1 AND deleted=0）
        ▼
核销首页（按 Tab 派生费用/已核/在途/未核/状态）
        │ 发起核销（锁源费用行→锁内复算→按科目拆行）
        ▼
biz_verification_bill + biz_verification_item
        ▲
        │ 对账模块（网点对账/承运商对账，后续）
        │ 生成 bill_type=4/5、business_type=8/9、net_amount + recon 明细
        │
        ▼
账单中心（列表/详情/审核/结算/撤销/oplog，按 bill_type 分支）
        │ 派生回读
        ▼
运单列表/详情“核销信息”Tab、车次列表“费用结算状态”
```

**关键原则：核销/对账都只改变“核销/结算进度”，绝不改费用金额。** 想改费用必须先撤销/驳回（已结算先取消结算+取消审核），释放占用后再改。

---

## §3 核销对象与费用口径

### §3.1 依据

yunshu 的统一费用台账是 `biz_waybill_fee`：一行=`row_type + fee_level + fee_code + 来源ID`，有 `amount / fee_status / deleted / dept_id`（V42 建表，`BizWaybillFee.java`）。成本类费用的事实行由 `FeeLedgerService` 写入：
- 运单级：`replaceWaybillFacts`（INC05–INC11、FEE0024/25、FEE0029）；`replaceDispatchFacts`（FEE0022/26）；`replaceTransferFacts`（FEE0023/27）。
- 车次级：`replaceTripFacts`（FEE0010/11/13 等，`fee_level=2`）。
- 子车次级：`replaceAllDestFacts / replaceDestFacts`（FEE0012、FEE0019/20，`fee_level=3`）。

收入四项（现付/到付/回付/月结）**不在** `biz_waybill_fee`，而是运单表字段 `prepaid_fee / collect_fee / return_fee / monthly_fee`（V13 L78–81），由支付方式 `pay_method` 派生。其历史编码在 `GrossFormulaService` 中为 `INC01 现付运费 / INC02 到付运费 / INC03 回付运费 / INC04 月结运费`（L62–69）。本方案沿用这 4 个虚拟编码，仅作核销明细快照，不新增 `sys_fee_type` 行、不写台账。

### §3.2 Tab → 数据源 → 账单业务类型（v1.1）

| Tab | 核销对象粒度 | 取数（yunshu） | 金额公式 | 账单业务类型 | 收付方向 |
|---|---|---|---|---|---|
| 全部 | 运单 | `biz_waybill.prepaid_fee/collect_fee/return_fee/monthly_fee/cash_back/owe_back` | 四项收入 − 现返 − 欠返 | 1 运费 | 收款 |
| 现付 | 运单 | `biz_waybill.prepaid_fee` | 现付运费 | 1 运费 | 收款 |
| 到付 | 运单 | `biz_waybill.collect_fee` | 到付运费 | 1 运费 | 收款 |
| 回付 | 运单 | `biz_waybill.return_fee` | 回付运费 | 1 运费 | 收款 |
| 月结 | 运单 | `biz_waybill.monthly_fee` | 月结运费 | 1 运费 | 收款 |
| 返款 | 运单 | `biz_waybill_fee` FEE0024 现返 + FEE0025 欠返 | 两项之和 | 2 返款 | 付款 |
| 运输费 | **车次** | FEE0010 现付运输费 + FEE0011 回付运输费 + FEE0013 现付油卡费（均为车次级费用） | 三项之和 | 3 运输费 | 付款 |
| 落货费 | **子车次** | FEE0012 到站付运输费 + FEE0019 到站卸车费 + FEE0020 到站其他费 | 三项之和 | 4 落货费 | 付款 |
| 外转费 | 运单 | FEE0023 外转费 + FEE0027 外转送货费 | 两项之和 | 5 外转费 | 付款 |
| 派送费 | 运单 | FEE0022 派送费 + FEE0026 派送其他费 | 两项之和 | 6 派送费 | 付款 |
| 代收款 | 运单 | FEE0029 代收货款（=`cod_amount`） | 代收款 | 7 代收款 | 收款 |

> 证据：FEE 编码见 `V31__fee_type_config.sql` L34–49、`V39__fee_type_sort_and_reserved_items.sql` L41–43、`V44__enable_direct_cost_fee_types.sql`；到站付运输费按子车次见 `V36__arrival_transport_fee_per_dest.sql` L5–9；代收货款编码见 `FeeLedgerService.java` L52、L111。

**多费用项的选择规则（需求 §2 原文）**：运输费、落货费、外转费、派送费、返款等一个单据有多个费用项时，发起核销明细必须允许“勾选具体费用项”，默认全选；每个费用项可独立修改实际核销金额（非全额）。落库时一项一行，不合并。

**账单类型映射**：运单级 Tab（全部/现付/到付/回付/月结/返款/外转/派送/代收）→ `bill_type=1 运单收付款`；运输费（按车次）/落货费（按子车次）→ `bill_type=2 车次收付款`。

### §3.3 四个必须写死的口径

1. **收入 Tab 是“支付方式拆分”，不是费用科目拆分。** 运单 `pay_method=5 多笔付` 时四项可同时非 0（V13 L78–81），四个 Tab 各自独立按字段核销；不用 INC05“运费”汇总行反推。
2. **成本 Tab 只认有效来源事实行**：`biz_waybill_fee.row_type=1 AND fee_status=1 AND deleted=0`；分摊行（row_type=2）与快照行（row_type=3）不参与核销。运输费直接取车次级事实行，落货费直接取子车次级事实行，都不做二次分摊。
3. **“全部”Tab 是净额口径**：`Σ收入 − Σ返款`。它与现付/到付/回付/月结/返款各 Tab 共享同一批费用行，占用必须按“费用行”统一计算，不能另开一套余额。
4. **到站运输费只走落货费 Tab**：FEE0012 是子车次级费用，放在落货费 Tab 才能按子车次核销；运输费 Tab 不再重复出现该费用，也不按子车次拆分现付/回付/油卡。

### §3.4 运输费粒度：按车次（Q13 已关闭）

- FEE0010 现付运输费、FEE0011 回付运输费、FEE0013 现付油卡费在 yunshu 本身就是**车次级**费用（`biz_waybill_fee.fee_level=2`，`trip_id` 有值、`trip_dest_id=0`），直接按车次核销即可。
- **不做“按子车次分摊”，也不新增分摊算法。** v1.1 中基于 `biz_trip_waybill_fee` 汇总到子车次的取数、`(fee_id, trip_dest_id)` 占用键、以及对应的冻结守卫全部作废。
- 占用键回到 `fee_id`（车次级来源事实）；冻结守卫按整张车次判断。
- 只有 FEE0012 到站运输费是子车次级费用（`fee_level=3`，`trip_dest_id` 有值），因此放进落货费 Tab，按子车次核销。

---

## §4 核销占用、状态与冲销规则

### §4.1 三态金额（派生公式）

对任一费用行 `k`（运单支付方式字段、`biz_waybill_fee` 行，或落货费的子车次费用行）：

```
已核金额 k   = Σ item.actual_amount（账单 audit_status=1 且 settle_status=1）
核销中金额 k = Σ item.actual_amount（账单 audit_status∈{0,1} 且 settle_status=0）
未核金额 k   = fee_amount k − 已核 k − 核销中 k     （下限 0）
```

- 账单一旦提交，无论待审核还是已审核未结算，均占用额度；驳回/撤销立即释放。
- 结算只把金额从“核销中”转到“已核”，未核金额不变；取消结算反向转回。
- 已核/在途互斥，同一明细只落一处，禁止重复扣减。

**需求“每个费用字段三态金额”的落地方式**：接口按费用字段成对返回派生值，例如现付返回 `prepaid_fee / prepaid_verified / prepaid_pending / prepaid_remaining`。**三态金额的界面文案固定为「未核金额 / 核销中金额 / 已核金额」**，不按费用项拼接前缀（不写“未核现付”“已核现付”）；费用项自身的列只展示费用金额。现返、欠返、外转费、外转送货费、派送费、派送其他费、到站卸车费、到站其他费、到站运输费等同理。**不落物理列**，避免多次核销/冲销后状态失真。

### §4.2 费用级核销状态 5 态（优先级写死）

| 码 | 名称 | 判定 |
|---|---|---|
| 1 | 无需核销 | 费用金额合计 = 0 |
| 2 | 未核销 | 有费用，已核=0 且 在途=0 |
| 3 | 核销中 | 在途 > 0（含“在途占满”的情况） |
| 4 | 部分核销 | 无在途，已核 > 0，且 未核 > 0 |
| 5 | 已核销 | 无在途，未核 = 0，且 已核 > 0 |

### §4.3 费用结算状态 4 态

| 码 | 名称 | 判定（按费用组） |
|---|---|---|
| 1 | 无需结算 | 该费用组应结金额 = 0 |
| 2 | 未结算 | 已结算 = 0 且 应结 > 0（含未发起、在途未结算） |
| 3 | 部分结算 | 0 < 已结算 < 应结 |
| 4 | 已结算 | 已结算 ≥ 应结 且 应结 > 0 |

**运费结算状态联动**：以“现付/到付/回付/月结”四个子状态聚合，忽略金额为 0 的子项：
- 四项费用合计 0 → 无需结算；
- 有费用且四项均已结算 → 已结算；
- 有费用且存在已结算金额 > 0 → 部分结算；
- 其余 → 未结算。

### §4.4 账单状态占用矩阵

| audit_status | settle_status | 计入已核 | 计入在途 | 扣减未核 | 可否再核 |
|---|---|---|---|---|---|
| 0 待审核 | 0 未结算 | 否 | 是 | 是 | 仅剩余可核 |
| 1 已审核 | 0 未结算 | 否 | 是 | 是 | 仅剩余可核 |
| 1 已审核 | 1 已结算 | 是 | 否 | 是 | 仅剩余可核 |
| 2 已驳回 | 0 未结算 | 否 | 否（立即释放） | 否 | 全额恢复 |
| 0 待审核 | 1 已结算 | 非法组合，禁止产生 | — | — | — |

`audit_status`：0 待审核 / 1 已审核 / 2 已驳回；`settle_status`：0 未结算 / 1 已结算。

### §4.5 冲销规则（按实核金额回退）

| 动作 | 账单 | 明细 | 费用行占用 | 源单据金额 |
|---|---|---|---|---|
| 撤销 | `deleted=1`（Q5 A），先写 oplog | 随账单 `deleted=1` | 减 `Σ actual_amount`；在途/已核分别回退 | 不动 |
| 驳回 | 保留，audit_status=2 | 明细失效 | 减 `Σ actual_amount` | 不动 |
| 取消审核 | 回到待审核 | 仍有效，转回在途 | 不变 | 不动 |
| 取消结算 | 回到已审核未结算 | 仍有效，已核转在途 | 不变 | 不动 |
| 结算 | 已结算 | 有效，在途转已核 | 不变 | 不动 |

**绝对禁止：撤销时把费用行“整笔清零”。** 只减本账单实际核销金额，剩余占用重算。逻辑删除后，所有余额查询必须显式带 `deleted=0`。

### §4.6 防并发与幂等

- 发起核销/对账：对本次涉及的源单据按 ID 升序 `SELECT ... FOR UPDATE`；锁内重算剩余额度、按科目顺序拆分；不足则整体回滚并返回 409 + 占用账单号。
- 幂等：请求头 `Idempotency-Key` + `biz_verification_oplog.idem_key` 唯一查重；重复提交返回同一账单。
- 审核/结算：条件更新（`WHERE id=? AND audit_status=0` / `AND settle_status=0`）防止并发重复操作，不引入 `version` 列。

### §4.7 占用即冻结（v1.2 调整）

任何费用行“已核 + 在途 > 0”即冻结，禁止修改该费用金额或取消产生该费用的业务。

| # | 入口 | 方法/位置 | 冻结范围 |
|---|---|---|---|
| 1 | 开单/改单 | `WaybillService` 创建与 `amend`（`operation/service/WaybillService.java:225、379、451`） | 运单收入四项、现返/欠返、代收款 |
| 2 | 车次费用保存 | `TripFeeService.save`（`transport/service/TripFeeService.java:122`） | FEE0010/11/13（车次级）；按 `fee_id` 整张车次判断，有占用即禁止改车次费用 |
| 3 | 到站运输费/卸车费 | `TripFeeService` 到站费用保存、`TripUnloadService.saveArrivalFees`（`TripUnloadService.java:835`） | FEE0012（到站运输费）、FEE0019/20（到站卸车/其他费），按 `fee_id`（即 `trip_dest_id` 维度）精确校验 |
| 4 | 派送费 | `DispatchService`（`delivery/service/DispatchService.java:213、313、402`） | FEE0022/26 |
| 5 | 外转费 | `TransferOutService`（`transfer/service/TransferOutService.java:182、249`） | FEE0023/27 |

统一实现 `VerificationFreezeService.assertNotOccupied(...)`，各入口保存前调用；返回 409 并提示占用账单号/子车次。**运输费冻结键是车次级 `fee_id`；落货费冻结键是子车次级 `fee_id`。不再使用 `(fee_id, trip_dest_id)` 组合占用键。**

---

## §5 账单中心：生成口径、状态流转与对账

### §5.1 账单生成口径

- **一次提交生成 1 张 SOA 账单**（可含多张运单/车次/子车次、多条明细），业务类型由 Tab 固定映射（§3.2）。
- 账单号：`SOA + yyyyMMdd + 4 位日流水`；结算单号：`RAB + yyyyMMdd + 4 位日流水`；全公司统一序列。
- 账单金额：
  - 核销账单：`total_amount = Σ( sign × item.actual_amount )`；普通 Tab `sign=1`；仅“全部”Tab 的返款明细 `sign=2`（减项）。
  - 对账账单：`net_amount = 应收 − 应付`（带符号）；`total_amount = |net_amount|`；`pay_direction` 独立表达（1 应收/收款，2 应付/付款，3 无需收付）。
- “全部”Tab 净额不得为负（Q11 A）：>0 正常生成收款账单；=0 允许生成“无需收付”账单（不选收支方式）；<0 禁止提交。
- 明细行：一行 = 一张源单据的一个费用项；`actual_amount > 0`，部分核销时 `0 < actual_amount ≤ 未核金额`；源单据快照落账单明细。
- 账单归属机构：`dept_id` = 发起人当前机构；明细 `dept_id` = 源费用归属机构快照。
- `bill_type`：1 运单收付款 / 2 车次收付款 / 3 手工 / 4 承运商对账 / 5 网点对账。

### §5.2 状态流转

```
[待审核 0 / 未结算 0]
   ├─ 审核通过 ─────────────► [已审核 1 / 未结算 0]（在途）
   │        │                          ├─ 结算 ─────► [已审核 1 / 已结算 1]
   │        │                          │                └─ 取消结算 ─► [已审核 1 / 未结算 0]
   │        └─ 取消审核（原因必填）◄────┘
   ├─ 驳回（意见必填）────────► [已驳回 2 / 未结算 0]（释放占用）
   └─ 撤销（逻辑删除，写 oplog）
```

| 动作 | 允许状态 | 结果 | 权限点 | 是否校验操作人≠发起人 |
|---|---|---|---|---|
| 审核通过 | 待审核 | 已审核 | finance:bill:audit | **否（Q6）** |
| 驳回 | 待审核，意见必填 | 已驳回 | finance:bill:audit | 否 |
| 取消审核 | 已审核且未结算，原因必填 | 待审核 | finance:bill:unaudit | 否 |
| 结算 | 已审核且未结算，生成 RAB | 已结算 | finance:bill:settle | 否 |
| 取消结算 | 已结算，原因必填，旧 RAB 作废 | 已审核未结算 | finance:bill:unsettle | 否 |
| 撤销 | 待审核/已驳回 | `deleted=1` + oplog | finance:bill:revoke | 否 |

- **Q6 定案：不做“审核人≠发起人”强制校验**，职责分离完全依赖按钮权限（见 §10.2）。系统允许同一人先发起再审核/结算，只要其角色同时拥有对应按钮权限。
- 已审核不允许撤销；已结算不允许撤销/取消审核，必须先取消结算。
- 结算为**整单全额**（Q9 A）：`settle_amount = total_amount`，不支持一张账单分次结算；“部分结算”只作为费用跨账单累计的展示状态。

### §5.3 对账口径（账单 ↔ 费用台账）

对账不新增报表也能自洽，先定义 4 条必须成立的不变量，供接口/验收校验：

1. 单账单：核销账单 `total_amount = Σ(sign × actual_amount)`；对账账单 `total_amount = |net_amount| = |gross_receivable − gross_payable|`，且 `item_count = 明细行数`。
2. 单费用行：`fee_amount − 已核 − 在途 = 未核 ≥ 0`；任何时刻不得为负。
3. 单账单：`audit_status=1` 才允许 `settle_status=1`；不存在 `audit_status=0 且 settle_status=1`。
4. 账单列表合计 = 当前筛选条件下全部账单 `total_amount` 之和（不分页），与明细求和一致。

### §5.4 撤销的删除方式（Q5 A）

- 账单/明细/结算记录逻辑删除 `deleted=1`，写 `biz_verification_oplog`；单号不复用。
- 所有余额/占用查询显式带 `deleted=0`（MyBatis-Plus `@TableLogic` 自动）；撤销后费用占用立即释放。
- 已撤销账单仍可在账单中心按 `deleted=1`（已撤销）筛选查看，详情只读 + oplog。

### §5.5 对账账单接入（Q8 B：网点对账 / 承运商对账）

**原则：复用同一套 `biz_verification_bill / item`，不新建对账账单表。** luohuo 已用 `bill_type=4 承运商对账`、`business_type=8 承运商往来` 落地；客户对账方案进一步用 `bill_type=5 / business_type=9`。yunshu 对应为：

| 对账类型 | bill_type | business_type | 对手方 | 净额口径（由后续对账模块定） |
|---|---|---|---|---|
| 承运商对账 | 4 承运商对账 | 8 承运商往来 | 承运商 | 应收（代收运费/代收货款）− 应付（外转费/外转送货费） |
| 网点对账 | 5 网点对账 | 9 网点往来 | 网点/客户 | 应收（运费/送货费/提货费/其他费/落货费等）− 应付（代收/返款等） |

> 上表净额口径来自 luohuo 承运商/客户对账设计，仅用于说明账单字段如何承接；yunshu 最终取数口径由后续《网点对账》《承运商对账》方案定义，本期不锁定。

**数据流**：
```
网点对账/承运商对账模块（后续）
  → 按各自口径取数、勾选、算 gross_receivable / gross_payable / net_amount
  → 调用共享 VerificationBillService.createReconBill(cmd)
      cmd: bill_type=4/5, business_type=8/9, counterparty_type/id/name,
           period_start/end, gross_receivable, gross_payable, net_amount,
           pay_direction, items[{source_type, source_id, fee_id, fee_code, sign, actual_amount, ...}]
  → 写入 bill + item（同一事务），占用源费用
  → 账单中心：审核/驳回/取消审核/结算/取消结算/撤销（不新增 Tab）
  → 结算后：可选回写源单据付款状态（由对账模块自己定义，本期不做）
```

**约束**：
- 对账账单与核销共用同一套占用台账；对账明细引用的费用行不得同时被核销/另一张对账单占用，提交时锁内校验。
- 对账账单 `total_amount = |net_amount|`，`pay_direction` 独立：1 应收/收款、2 应付/付款、3 无需收付。
- 净额为 0 时 `pay_direction=3`，结算可不选收支方式（Q12 的例外）；净额非 0 时收支方式必填。
- 对账账单的业务类型、对手方、实际对账区间、应收/应付合计、净额、方向、明细来源均落快照；后续对账模块改口径不影响历史账单。
- 账单中心不新增“对账”Tab；仍在“账单审核 / 账单结算”两个 Tab 内，按 `bill_type` 显示来源标签和专用明细列。
- 对账发起权限归各自模块（`finance:branch_recon:*` / `finance:carrier_recon:*`）；**Q15 A：本期不种子这些按钮，也不建 2302/2303 页面**；账单中心的审核/结算/撤销复用 `finance:bill:*`。

**本期不做（Q15 A）**：对账取数公式、差异比对、对账周期规则、对账 PDF、回写源单据状态、网点对账/承运商对账页面与按钮权限、`createReconBill` 实现。本期只在账单表/明细表预留字段，并保留账单中心的 `bill_type` 展示分支设计；待后续《网点对账》《承运商对账》方案启动时再实现。

---

## §6 收支方式管理：数据模型与引用方式

### §6.1 数据模型

| 字段 | 类型 | 说明 |
|---|---|---|
| channel_type | TINYINT | 1 微信 / 2 支付宝 / 3 银行卡 / 4 其他 / 5 现金 |
| channel_name | VARCHAR(64) | 收支名称；同机构内不可重名（应用层校验） |
| usage_type | TINYINT | 1 仅收款 / 2 仅付款 / 3 收付款 |
| account_name | VARCHAR(128) | 账户名称/户名 |
| bank_name | VARCHAR(64) | 开户银行；`channel_type=3` 必填 |
| account_no | VARCHAR(64) | 银行账号或收款码；`channel_type=3` 必填 |
| dept_id | BIGINT | 所属机构（数据权限锚点，Q7 A） |
| status | TINYINT | 1 启用 / 0 停用；停用后新账单不可选 |
| remark | VARCHAR(500) | 配置备注，不进账单摘要、不落快照 |
| create_by/create_time/update_by/update_time/deleted | — | yunshu 审计/逻辑删除规范 |

### §6.2 在业务单据上的引用方式

- **只有账单引用收支方式**：`pay_channel_id` + 5 项快照 `pay_channel_type / pay_channel_name / account_name / bank_name / account_no`。
- 运单、车次、派送、外转等业务表**不新增收支方式字段**。
- 发起核销/对账下拉只显示：`status=1` + `usage_type` 与方向匹配（收款→1/3，付款→2/3）+ 当前机构可见。
- 选择后只带出账户名称/开户银行/账号；**不覆盖**对手方、电话、经办人、摘要。
- 历史账单只读快照，不 JOIN 主表；收支方式改名/停用/改账号不影响历史账单。
- **发起必填（Q12）**：核销账单与非零净额对账账单，收支方式必填；净额为 0 的对账账单 `pay_direction=3`，免选。

### §6.3 账单上的对手方与摘要

- 核销账单：对手方单字段 `counterparty_name`，手工录入、非必填；标签随方向：收款→“付款人”，付款→“收款人”；`counterparty_role`（1 付款人 / 2 收款人）。
- 对账账单：对手方由对账模块带入（`counterparty_id/type/name`），不手工改；`counterparty_role` 按方向推导。
- 摘要 `summary` 必填、≤200 字；联系电话 `counterparty_phone`、经办人 `agent_name` 非必填。

---

## §7 表结构设计（DDL 草案，**未执行**）

> 约定：沿用 yunshu 命名——`dept_id`、`deleted`、`create_by/create_time/update_by/update_time`；金额 `DECIMAL(14,2)`；字符集 `utf8mb4_0900_ai_ci`。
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
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='收支方式表（核销/对账收付款账户，按机构维护）';
```

### §7.2 `biz_verification_bill` 账单主表

```sql
CREATE TABLE `biz_verification_bill` (
  `id`                    BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `bill_no`               VARCHAR(20) NOT NULL COMMENT '账单号 SOA+yyyyMMdd+4位日流水，逻辑删除后不复用',
  `dept_id`               BIGINT UNSIGNED NOT NULL COMMENT '账单归属机构（发起人当前机构）',
  `bill_type`             TINYINT NOT NULL COMMENT '1运单收付款 2车次收付款 3手工单据 4承运商对账 5网点对账',
  `business_type`         TINYINT NOT NULL COMMENT '1运费 2返款 3运输费 4落货费 5外转费 6派送费 7代收款 8承运商往来 9网点往来',
  `pay_direction`         TINYINT NOT NULL COMMENT '1收款/应收 2付款/应付 3无需收付',
  `total_amount`          DECIMAL(14,2) NOT NULL COMMENT '账单金额：核销=Σ(sign×明细实核)；对账=|net_amount|',
  `net_amount`            DECIMAL(14,2) NOT NULL DEFAULT 0 COMMENT '净额（带符号）：对账=应收−应付；核销账单=total_amount',
  `gross_receivable`      DECIMAL(14,2) NOT NULL DEFAULT 0 COMMENT '应收合计（仅对账账单）',
  `gross_payable`         DECIMAL(14,2) NOT NULL DEFAULT 0 COMMENT '应付合计（仅对账账单）',
  `period_start`          DATE NULL COMMENT '实际对账区间开始（仅对账账单）',
  `period_end`            DATE NULL COMMENT '实际对账区间结束（仅对账账单）',
  `counterparty_id`       BIGINT UNSIGNED NULL COMMENT '对手方ID（对账=网点/承运商ID）',
  `counterparty_type`     TINYINT NULL COMMENT '对手方类型：1客户 2网点 3承运商 4其他',
  `counterparty_name`     VARCHAR(128) NULL COMMENT '对手方名称（核销手工录入；对账快照）',
  `counterparty_phone`    VARCHAR(20) NULL COMMENT '对手方电话',
  `counterparty_role`     TINYINT NULL COMMENT '1付款人 2收款人',
  `agent_name`            VARCHAR(64) NULL COMMENT '经办人',
  `audit_status`          TINYINT NOT NULL DEFAULT 0 COMMENT '0待审核 1已审核 2已驳回',
  `settle_status`         TINYINT NOT NULL DEFAULT 0 COMMENT '0未结算 1已结算',
  `pay_channel_id`        BIGINT UNSIGNED NULL COMMENT '收支方式ID',
  `pay_channel_type`      TINYINT NULL COMMENT '收支方式类型快照',
  `pay_channel_name`      VARCHAR(64) NULL COMMENT '收支名称快照',
  `account_name`          VARCHAR(128) NULL COMMENT '户名快照',
  `bank_name`             VARCHAR(64) NULL COMMENT '开户银行快照',
  `account_no`            VARCHAR(64) NULL COMMENT '账号/收款码快照',
  `summary`               VARCHAR(200) NOT NULL COMMENT '摘要（必填，≤200字）',
  `item_count`            INT NOT NULL DEFAULT 0 COMMENT '明细行数',
  `verify_time`           DATETIME NULL COMMENT '核销/发起时间',
  `verify_by`             BIGINT UNSIGNED NULL COMMENT '发起人ID',
  `verify_by_name`        VARCHAR(50) NULL COMMENT '发起人姓名快照',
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
  KEY `idx_bill_type_status` (`bill_type`,`audit_status`,`settle_status`),
  KEY `idx_bill_business` (`business_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='账单主表（核销 + 承运商对账 + 网点对账共用）';
```

### §7.3 `biz_verification_item` 账单明细

```sql
CREATE TABLE `biz_verification_item` (
  `id`                  BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `bill_id`             BIGINT UNSIGNED NOT NULL COMMENT '账单ID',
  `fee_id`              BIGINT UNSIGNED NULL COMMENT 'biz_waybill_fee.id；收入支付方式拆分为空；运输费取车次级、落货费取子车次级事实行',
  `source_type`         TINYINT NOT NULL COMMENT '1运单 2车次 3子车次（目的网点）',
  `source_id`           BIGINT UNSIGNED NOT NULL COMMENT '来源单据ID',
  `source_no`           VARCHAR(64) NOT NULL COMMENT '来源单号快照（运单号/车次号/子车次号）',
  `trip_dest_id`        BIGINT UNSIGNED NULL COMMENT '子车次ID快照（落货费/对账明细）',
  `dest_dept_id`        BIGINT UNSIGNED NULL COMMENT '目的网点ID快照（网点对账/子车次费用）',
  `dest_dept_name`      VARCHAR(50) NULL COMMENT '目的网点名称快照',
  `dept_id`             BIGINT UNSIGNED NOT NULL COMMENT '费用归属机构快照',
  `customer_id`         BIGINT UNSIGNED NULL COMMENT '客户ID快照',
  `customer_name`       VARCHAR(128) NULL COMMENT '客户名称快照',
  `source_status`       TINYINT NULL COMMENT '源单据状态快照',
  `source_status_name`  VARCHAR(50) NULL COMMENT '源单据状态名称快照',
  `source_relate_no`    VARCHAR(64) NULL COMMENT '关联单号快照',
  `source_ship_no`      VARCHAR(64) NULL COMMENT '车次号快照',
  `source_dest_name`    VARCHAR(50) NULL COMMENT '目的网点名称快照（兼容字段，等同 dest_dept_name）',
  `source_cargo`        VARCHAR(255) NULL COMMENT '货物名称快照',
  `transfer_id`         BIGINT UNSIGNED NULL COMMENT '外转任务ID（承运商对账明细）',
  `transfer_task_no`    VARCHAR(32) NULL COMMENT '外转任务号快照（承运商对账明细）',
  `transfer_no`         VARCHAR(32) NULL COMMENT '承运商外转单号快照（承运商对账明细）',
  `transfer_time`       DATETIME NULL COMMENT '转出时间快照（承运商对账明细/实际对账区间）',
  `sign_status`         TINYINT NULL COMMENT '签收状态快照：0未签收 1已签收（对账明细）',
  `sign_time`           DATETIME NULL COMMENT '签收时间快照（对账明细）',
  `fee_code`            VARCHAR(16) NOT NULL COMMENT '费用编码：INC01-04 或 FEE00xx',
  `fee_name`            VARCHAR(64) NOT NULL COMMENT '费用名称快照',
  `fee_category`        TINYINT NOT NULL COMMENT '1收入 2成本 3代收 4代付',
  `sign`                TINYINT NOT NULL DEFAULT 1 COMMENT '1加项 2减项；全部Tab返款明细、对账账单减项为2',
  `fee_amount`          DECIMAL(14,2) NOT NULL COMMENT '费用金额快照',
  `verified_before`     DECIMAL(14,2) NOT NULL DEFAULT 0 COMMENT '本次前已核（已结算）快照',
  `pending_before`      DECIMAL(14,2) NOT NULL DEFAULT 0 COMMENT '本次前在途占用快照',
  `actual_amount`       DECIMAL(14,2) NOT NULL COMMENT '本次实际核销/对账金额（>0）',
  `verify_time`         DATETIME NULL COMMENT '核销/发起时间',
  `settle_time`         DATETIME NULL COMMENT '结算时间',
  `verify_by_name`      VARCHAR(50) NULL COMMENT '发起人姓名快照',
  `audit_by_name`       VARCHAR(50) NULL COMMENT '审核人姓名快照',
  `settle_by_name`      VARCHAR(50) NULL COMMENT '结算人姓名快照',
  `create_time`         DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time`         DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
  `deleted`             TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除：0正常 1随账单撤销',
  PRIMARY KEY (`id`),
  KEY `idx_item_bill` (`bill_id`),
  KEY `idx_item_source` (`source_type`,`source_id`,`fee_code`,`trip_dest_id`),
  KEY `idx_item_fee_id` (`fee_id`,`trip_dest_id`),
  KEY `idx_item_dept` (`dept_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='账单明细（核销/对账共用；一行=一个单据的一个费用项）';
```

### §7.4 `biz_verification_settle` 结算记录

```sql
CREATE TABLE `biz_verification_settle` (
  `id`             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `bill_id`        BIGINT UNSIGNED NOT NULL COMMENT '账单ID',
  `settle_no`      VARCHAR(20) NOT NULL COMMENT '结算单号 RAB+yyyyMMdd+4位日流水',
  `bill_no`        VARCHAR(20) NOT NULL COMMENT '账单号快照',
  `settle_amount`  DECIMAL(14,2) NOT NULL COMMENT '本次结算金额（整单全额）',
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
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='结算记录（旧号作废留痕，重结新号）';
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
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='账单操作日志（只增不删）';
```

### §7.6 `biz_verification_no_seq` 单号日流水

```sql
CREATE TABLE `biz_verification_no_seq` (
  `seq_date`    DATE NOT NULL COMMENT '流水日期',
  `prefix`      VARCHAR(8) NOT NULL COMMENT '前缀：SOA/RAB',
  `current_val` INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '当日已分配最大流水',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`seq_date`,`prefix`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='账单/结算单日流水（数据权限豁免）';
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
| GET | `/verification/trip/{id}/info` | 车次详情“核销信息”（运输费按车次、落货费按子车次） |

### §8.2 账单中心（核销 + 对账共用）

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/bills/page` | 账单分页；`tab=audit/settle`、`billType`、`businessType`、审核/结算状态、收支方式、对手方、发起人、日期区间、金额区间、排序；对账账单额外支持 `periodStart/periodEnd` |
| GET | `/bills/{id}` | 账单详情（含明细）；按 `bill_type` 返回核销列或对账列 |
| POST | `/bills/{id}/audit` | `{result:1通过/2驳回, remark}` |
| POST | `/bills/{id}/cancel-audit` | `{reason}` |
| POST | `/bills/{id}/settle` | `{remark}`；整单全额，生成 RAB |
| POST | `/bills/{id}/cancel-settle` | `{reason}` |
| POST | `/bills/{id}/revoke` | `{reason}`；逻辑删除 |
| GET | `/bills/oplogs` | 操作日志 |

### §8.3 收支方式

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/pay-channels/page` | 列表/筛选 |
| GET | `/pay-channels/options` | 发起核销/对账下拉；参数 `payDirection` |
| POST | `/pay-channels` | 新增 |
| PUT | `/pay-channels/{id}` | 编辑 |
| PUT | `/pay-channels/{id}/status` | 启用/停用 |

### §8.4 对账写入契约（服务层；本期仅预留设计，不实现）

后续网点对账/承运商对账模块调用：

```java
VerificationBill createReconBill(ReconBillCreateCmd cmd);
// cmd: billType=4/5, businessType=8/9, counterpartyType/Id/Name,
//      periodStart/End, grossReceivable, grossPayable, netAmount, payDirection,
//      payChannelId, summary, items[...]
// 返回生成的账单（含 billNo）
```

- 只允许对账模块内部调用，不开放给前端；权限由对账模块的发起按钮控制。
- 写入前必须校验 `grossReceivable - grossPayable = netAmount`、`totalAmount = |netAmount|`、明细 `Σ sign×actual` 与净额一致。

---

## §9 页面设计

### §9.1 核销管理

- 顶部三组 Tab（收入 5 / 支出 5 / 代收代付 1），组间细分隔线；切换只换费用列与数据源。
- 列表列（按 v1.2 粒度，列名按 v1.3 统一）：
  - 运单 Tab：`勾选、运单号、客户、单据状态、到车时间、核销状态、核销金额、未核金额、核销中金额、已核金额、[费用列 1~4]、操作`。
  - 运输费 Tab：`勾选、车次号、车次名称、状态、归属机构、核销状态、核销金额、未核金额、核销中金额、已核金额、现付运输费、回付运输费、现付油卡费、操作`。
  - 落货费 Tab：`勾选、车次 / 子车次、目的网点、状态、归属机构、核销状态、核销金额、未核金额、核销中金额、已核金额、到站运输费、到站卸车费、到站其他费、操作`。
- 合计行：核销金额、未核金额、核销中金额、已核金额均可合计；费用列合计显示 `—`。
- 勾选规则：仅 `未核金额 > 0` 可勾选；余额为 0 时文案区分“已被核销中账单占用 / 已全额核销”。
- 列表交互：表头排序、列筛选、单元格复制按 §16.4 统一执行；核销状态、单据状态、归属机构用下拉筛选，三个金额列与费用列用数值区间筛选，单号/客户用文本筛选。
- 发起核销：勾选 1~100 行后点页头或列表上方的「发起核销」，进入 §16.2 的“一行一单”弹窗；一张账单承载多张单据，按 §16.1 的规则校验与提交。

### §9.2 账单中心（含对账）

- 两 Tab：账单审核 / 账单结算；不新增对账 Tab。
- 列：`账单号/摘要、账单类型、业务类型、收付方向、账单金额、审核状态、结算状态、收支方式、对手方、发起人/时间、结算单号/时间、操作`；**账单类型与业务类型为两列**，各自独立下拉筛选与排序；净额、应收合计、应付合计、实际对账区间在详情抽屉展示；过程字段默认隐藏。
- 对账账单显示“承运商/网点”来源标签；明细列切换为对账专用列（车次/子车次、运单号、客户/网点、转出时间、签收状态、加/减项、金额）。
- 行内按钮按状态互斥：详情常驻；审核/取消审核（审核 Tab）；结算/取消结算（结算 Tab）；撤销（待审核/已驳回）。
- 审核/结算/详情用抽屉：账单信息条 + 核销/对账页头（只读）+ 明细 + 意见/备注 + 按钮。
- 合计行：账单金额合计 = 全部筛选结果；净额为 0 的账单不参与收付方向统计。

### §9.3 收支方式

- 列表列：`收支名称、收支方式、用途、账户名称、开户银行、账号/收款码、归属机构、状态、备注、操作`。
- 列表交互：文本列支持表头文本筛选，枚举列支持下拉筛选，均支持排序与单元格复制（§16.4）。
- 新增/编辑弹窗：字段同 §6.1；银行卡时开户银行/账号必填；名称同机构查重。
- 启停开关；本期不提供删除入口。

### §9.4 存量页面嵌入

- 运单详情 `/operation/waybill/detail` 的“核销信息”Tab 当前为空态（`frontend/src/views/operation/waybill/detail.vue:72-74`），本期填充只读核销记录。
- 运单列表新增“运费结算状态”等派生列；车次列表新增“运输费/落货费结算状态”派生列。
- 后续网点对账/承运商对账页面复用本账单中心的详情/审核/结算组件，只替换发起页与明细列。

---

## §10 权限与数据范围

### §10.1 菜单（已存在，不新增）

| 菜单ID | 名称 | 路由 | 组件（待实现） |
|---|---|---|---|
| 2301 | 核销管理 | `/finance/verification` | `finance/verification/index` |
| 2302 | 网点对账 | `/finance/branch-recon` | `finance/branchRecon/index`（后续） |
| 2303 | 承运商对账 | `/finance/carrier-recon` | `finance/carrierRecon/index`（后续） |
| 2305 | 账单中心 | `/finance/bill-center` | `finance/billCenter/index` |
| 2306 | 收支方式 | `/finance/pay-method` | `finance/payMethod/index` |

> 证据：`V2__init_sys_menu_seed.sql:53-58`。当前均无 `perms`，需新增按钮权限种子 `V50`。

### §10.2 按钮权限与 Q6 职责分离

| 页面 | 权限点 |
|---|---|
| 核销管理 | `finance:verification:list`（菜单）、`finance:verification:start`、`finance:verification:export` |
| 账单中心 | `finance:bill:list`、`finance:bill:audit`、`finance:bill:unaudit`、`finance:bill:settle`、`finance:bill:unsettle`、`finance:bill:revoke`、`finance:bill:export` |
| 收支方式 | `finance:pay_channel:list`、`finance:pay_channel:add`、`finance:pay_channel:edit`、`finance:pay_channel:toggle` |
| 网点对账（后续） | `finance:branch_recon:list/create/view/export`；**Q15 A：本期不种子** |
| 承运商对账（后续） | `finance:carrier_recon:list/create/view/export`；**Q15 A：本期不种子** |

**Q6 落地方式**：不做“审核人≠发起人”运行时校验；通过角色-按钮权限矩阵实现职责分离。建议：

| 角色 | 核销发起 | 账单审核 | 账单结算 | 账单撤销 |
|---|---|---|---|---|
| 核销经办 | ✓ | — | — | — |
| 财务审核 | — | ✓ | — | — |
| 财务结算 | — | — | ✓ | — |
| 财务主管 | — | — | — | ✓ |
| 超级管理员 | ✓ | ✓ | ✓ | ✓ |

- 同一用户只要拥有多个按钮权限，就可以自发起自审核；系统不拦截（Q6）。
- **风险提示**：yunshu 目前后端没有接口级按钮权限校验（Q10 A），按钮权限仅前端 `hasPerm` 生效；直接调用接口可绕过。若后续内控要求硬隔离，需补后端校验（本次不做）。

### §10.3 数据范围

- 新表全部带 `dept_id` 与 `create_by`；`DataScopeTables` 明确“新增业务表无需登记，必须自带 dept_id / create_by”（L8），由 MyBatis-Plus 数据权限拦截器自动过滤。
- 白名单豁免仅 `biz_verification_no_seq`（需登记）。
- 列表自动按 dept 过滤；详情/审核/结算/撤销在服务层再做一次归属校验（防 URL 直取）。
- 源费用以各自 `dept_id` 为准；账单以账单归属机构 `dept_id` 为准；对账账单的对手方机构不参与数据权限过滤（否则跨网点对账看不到）。

---

## §11 与现有 yunshu 的对接点（回归面）

| # | 对接点 | 位置 | 处理方式 |
|---|---|---|---|
| 1 | 运单收入/返款/代收款字段 | `operation/entity/BizWaybill.java:153-199`；`V13__operation_waybill.sql:78-87` | 只读；不新增核销状态列 |
| 2 | 统一费用台账 | `transport/entity/BizWaybillFee.java`；`V42__unified_fee_detail.sql` | 只读 `row_type=1, fee_status=1, deleted=0` |
| 3 | 运输费/到站运输费取数 | FEE0010/11/13 车次级（V28 L44-47）；FEE0012 子车次级（V36 L5-9）；`BizWaybillFee`（V42） | 运输费按车次直接取车次级事实；到站运输费按子车次直接取子车次级事实；**不做二次分摊** |
| 4 | 费用写入入口 | `WaybillService`、`TripFeeService.save`、`TripUnloadService.saveArrivalFees`、`DispatchService`、`TransferOutService` | 保存前调用冻结校验（运输费按车次、落货费按子车次） |
| 5 | 运单列表/详情 | `WaybillQueryService`；`operation/waybill/detail.vue:72-74` | 加派生结算状态列；填充核销信息 Tab |
| 6 | 车次列表/详情 | `TripService`；`TripFeeService` | 加运输费/落货费结算状态派生列 |
| 7 | 单号 | `BizTripNoSeqMapper` 的 `LAST_INSERT_ID` 模式 | 新增 `biz_verification_no_seq` |
| 8 | 菜单/权限 | `sys_menu`、`PermissionService` | 复用 2301/2302/2303/2305/2306；本期只补核销/账单/收支方式按钮，不补对账按钮（Q15 A） |
| 9 | 网点对账/承运商对账 | 后续模块 | 本期仅预留表字段与账单中心分支，不建页面/按钮、不实现 `createReconBill`（Q15 A） |
| 10 | 导出 | `modules/export` | 注册核销/账单/对账导出模块（P1） |
| 11 | 列设置 | `sys_column_config`、`ColumnSettingTrigger` | 新列表接入列设置 |
| 12 | 前端范式 | `SmartTable`、`StatusTag`、`request.ts`、`menuToRoute.ts` | 直接复用，不引入新组件体系 |

---

## §12 沿用 luohuo vs 必须改

### §12.1 直接沿用

| 项 | luohuo 依据 |
|---|---|
| 5 表模型（bill/item/settle/oplog + pay_channel） | `models/verification.py:36-297`；`design/verification-design.md` §4 |
| 账单生命周期（待审核/已审核/已驳回 + 未结算/已结算） | `crud/verification.py:1501-1762` |
| 三态金额与占用矩阵 | `crud/verification.py:191-238、484-500`；设计 §2.3 |
| 部分核销（实际核销≤未核，按科目顺序拆分） | `crud/verification.py:978-1042`；前端 `columns.js:96-130` |
| 冲销按实核金额回退 | 设计 §2.5 |
| 收支方式字段、条件必填、快照 5 项 | `models/verification.py:36-71`；`schemas/verification.py:28-70` |
| 对手方单字段 + 方向/角色快照 | 设计 §2.9 |
| SOA/RAB 单号 | 设计 §4.6 |
| 摘要必填≤200、驳回/取消审核/取消结算原因必填 | `schemas/verification.py:96-136` |
| 账单中心两 Tab（审核/结算）与行内按钮互斥 | `frontend/.../bill.vue:4-43` |
| **对账账单共用 bill/item、不新建对账表** | `carrier-reconciliation-design.md:31-45`；`customer-reconciliation-design.md:13-16` |
| **账单类型 4 承运商对账 / 5 客户对账、业务类型 8/9** | `models/verification.py:87-94`；`customer-reconciliation-ddl.sql:83-87` |
| **净额绝对值 + 收付方向独立 + 零净额 pay_direction=3** | `carrier-reconciliation-design.md:40-45` |
| **对账明细 recon_sign / 转出时间 / 签收快照** | `models/verification.py:196-206` |

### §12.2 必须改（含原因）

| # | 项 | luohuo 现状 | yunshu 改法 | 原因 |
|---|---|---|---|---|
| 1 | 费用载体 | `biz_fee_record` + `sys_fee_subject` | `biz_waybill_fee` + 运单支付方式字段 | yunshu 已统一费用台账；收入拆项不在台账 |
| 2 | Tab 数量 | 7 Tab | 11 Tab | 需求新增“全部/现付/到付/回付/月结/运输费”，并改为 11 项 |
| 3 | 业务类型 | 7 类（运费/落货费/返款/派送费/外转费/代收运费/代收货款） | 7 类核销 + 8 承运商往来 + 9 网点往来 | 需求映射 + Q8 对账打通 |
| 4 | 机构字段 | `org_id` | `dept_id` | yunshu 数据权限锚点 |
| 5 | 删除字段 | `is_deleted`，撤销物理 DELETE | `deleted`，撤销逻辑删除（Q5 A） | yunshu 规范 + @TableLogic |
| 6 | 并发控制 | `version` 乐观锁 | 条件更新 | yunshu 现有表无 version 规范 |
| 7 | 结算状态 | 3 态（无部分结算） | 4 态（新增部分结算） | 需求 §3 |
| 8 | 多目的网点 | 无 | `source_type=3` + `trip_dest_id`；落货费按子车次 | yunshu 一装多卸（`biz_trip_dest`，V28） |
| 9 | 运输费粒度 | 车次 | **运输费按车次（FEE0010/11/13）；落货费按子车次（FEE0012/19/20）** | Q13 澄清：只有到站运输费落子车次 |
| 10 | 收入拆项 | 按科目 SR01–SR04 | 按支付方式字段 INC01–INC04 | yunshu 支付方式拆分，不是科目 |
| 11 | 技术栈 | Python FastAPI + SQLAlchemy | Java 17 + Spring Boot 3.3 + MyBatis-Plus | 只能复刻语义，不能复制代码 |
| 12 | 审核人≠发起人 | v2.0 承运商对账强制校验 | **取消校验**（Q6） | 家伟拍板：按钮权限控制即可 |
| 13 | “全部”Tab | 无 | 净额 + 明细 `sign=2` 减项 | 需求新增；Q1 B |
| 14 | 对账类型命名 | 客户对账（bill_type=5） | **网点对账**（bill_type=5）、承运商对账（4） | yunshu 菜单叫网点对账 |

---

## §13 分期与验收

### §13.1 P0（本期）

1. 6 张表 + 序列 + 菜单按钮权限种子（Flyway V49/V50，待批准后执行）。
2. 收支方式 CRUD + 启停。
3. 核销管理：11 个 Tab + 筛选/排序/合计/勾选校验 + 发起核销抽屉（部分核销、按费用项拆行）+ 防并发。
4. 账单中心：列表 + 详情 + 审核/驳回/取消审核 + 结算/取消结算 + 撤销 + oplog；**预留 bill_type=4/5 展示分支与 net/gross/period 字段**。
5. 运单详情“核销信息”Tab；运单/车次列表派生结算状态。
6. 冻结守卫接入 5 个费用写入入口（运输费按车次、落货费按子车次）。

### §13.2 P1 / 后续

- 网点对账、承运商对账页面与取数（由各自方案落地，调用本次 `createReconBill` 契约）。
- 批量审核/结算、导出、按收支方式/业务类型/期间的核销汇总报表。
- 对账 PDF、差异比对、代收付款状态回写。

### §13.3 验收用例（必须覆盖）

1. 运费 1,000 分两次核销 600/400：状态依次为部分核销→已核销；三态金额逐笔正确。
2. 提交 500 待审核后，可核余额减少 500；撤销/驳回后恢复。
3. 结算后已核 +500、在途 −500；取消结算反向；未核金额不变。
4. 并发两请求同时核销同一费用行，仅一个成功，另一个 409 且带占用账单号。
5. 已审核账单不能撤销；已结算账单不能撤销/取消审核。
6. 费用被占用后，改单/车次费用/卸车费/派送/外转保存均被 409 拦截；运输费按车次整单拦截；落货费（FEE0012/19/20）按子车次精确拦截（同车次其他子车次不受影响）。
7. 收支方式停用后不出现在下拉；历史账单快照不变。
8. 账单金额 = Σ明细（含“全部”Tab 的 sign 口径）；列表合计 = 全筛选结果。
9. “全部”Tab 净额为负被拒绝；净额为 0 可生成无需收付账单。
10. （后续对账方案验收）承运商对账/网点对账生成的 bill_type=4/5 账单能在账单中心审核、结算、撤销；零净额账单不选收支方式可结算。
11. （后续对账方案验收）对账账单与核销账单不能重复占用同一费用行。

---

## §14 拍板确认与遗留问题

### §14.1 家伟已拍板（v1.2 全部落稿）

| # | 家伟原文 | 对应选项 | 落稿结论 | 备注 |
|---|---|---|---|---|
| Q1 | B | B 一张账单加 `sign` | 一张净额账单，返款明细 `sign=2`；负净额禁止 | — |
| Q2 | A；Q13 补充澄清 | A 运输费按车次、落货费按子车次 | **运输费按车次（FEE0010/11/13）；到站运输费移入落货费 Tab；落货费按子车次（FEE0012/19/20）** | v1.1“运输费也按子车次”的过渡口径已回退 |
| Q3 | 是 | 是/否 | 收入按支付方式字段 INC01–04 | — |
| Q4 | A | A 不限制状态 | 不限制，靠冻结守卫 | — |
| Q5 | A | A 逻辑删除 | `deleted=1` + oplog，单号不复用 | — |
| Q6 | 否 | 是/否 | 不校验审核人≠发起人，按钮权限控制 | 与 Q10 A 叠加后仅前端控制 |
| Q7 | A | A 按机构 | 收支方式按 `dept_id` | — |
| Q8 | B | B 打通 | 网点对账/承运商对账共用账单中心 | 本期只预留字段与展示分支（Q15 A） |
| Q9 | A | A 整单全额 | 一张账单一次全额结算 | — |
| Q10 | A | A 沿用现状 | 后端不补接口级权限 | 直接调接口可绕过按钮权限 |
| Q11 | A | A 禁止负净额 | 净额<0 禁止；=0 允许无需收付 | — |
| Q12 | 必填 | A 必填 | 核销/非零净额对账必填；零净额免选 | — |
| Q13 | 不是运输费按子车次，仅到站运输费按子车次 | — | **关闭分摊问题**：运输费直接取车次级费用；只有 FEE0012 按子车次 | 不新增分摊算法 |
| Q14 | A | A 仍为“4 落货费” | 落货费 Tab 业务类型保持 4，明细用 FEE0012 区分 | — |
| Q15 | A | A 不建空壳页面/按钮 | 本期不建 2302/2303 页面与按钮，不实现 `createReconBill`；只预留表字段与账单中心分支 | — |

### §14.2 仍需家伟确认

**无。Q1–Q15 已全部拍板关闭。**

---

## §16 批量核销与列表交互规范（v1.3 新增）

### §16.1 批量核销规则

- **入口**：列表页勾选多行后，页头与列表上方同时出现「发起核销（N）」/「批量发起核销」；未勾选时按钮禁用。按钮展示已选单据数与可核金额。
- **一账多单**：一张 `biz_verification_bill` 承载 N 张源单据、M 条费用明细；账单号仍只生成 1 个 `SOA` 单号；明细逐条保留 `fee_key / source_no / customer / sign / actual_amount` 快照。
- **允许同批的前提**：同一机构、同一 Tab（同一 `bill_type` + `business_type`）、同一收支方式。
- **禁止项**：跨机构混选（切换机构即清空勾选）；跨 Tab/业务类型混选（切换 Tab 即清空）；一张账单使用多个收支方式；单批超过 100 张单据（前端拦截，后端二次校验）。
- **金额口径**：账单金额 = Σ（勾选明细 `actual_amount × sign`）；净额同值；行小计、整单合计、明细合计三者必须一致，后端锁内复算，禁止前端传值直接落库。
- **校验**：净额 < 0 禁止提交；净额 = 0 允许“无需收付”，收支方式可不填（Q12）；净额 > 0 时收支方式必填。
- **提交与失败处理**：单事务、整单原子；任一行在锁内校验失败（可核不足、源单已删除、费用已变化）→ **整单回滚，不生成部分账单**，返回行级错误（单号 + 费用项 + 原因），前端定位到对应行。
- **并发**：按 `fee_id` 升序加锁，锁内重算未核金额，避免两笔核销抢占同一余额。
- **撤销/驳回**：整单释放全部明细占用；不支持单行撤销；需调整单行时撤销整单后重新发起。

### §16.2 核销弹窗明细：一行一单

- **结构**：行 = 源单据（运单 / 车次 / 子车次）；列 = 当前 Tab 的费用科目 + 本单小计。每个费用格由「勾选框 + 本次核销金额 + 可核提示」组成。
- **默认值**：全部费用项勾选，金额默认等于该费用可核金额。
- **联动**：勾选自动带出可核金额；改额只影响本格；取消勾选后输入禁用且不参与合计；行小计、整单合计随勾选与改额实时变化（返款/欠返按减项）。
- **未勾选**：不生成账单明细、不占用余额，提交后该费用项仍保持未核。
- **部分核销**：单格上限 = 该费用可核金额，超出即时钳制；行小计与整单合计同步。
- **多票同科目**：各票独立成格、独立勾选，不合并输入；账单明细逐条保留来源单号，账单详情可按“科目 + 来源单号”核对。
- **全不勾**：拦截并提示“请至少勾选一个费用项并填写核销金额”，不得生成空账单。
- **明细生成**：每个勾选项生成一条 `biz_verification_item`（`fee_key / fee_code / sign / actual_amount / verified_before / pending_before / source_no / customer`）。
- **校验顺序**：明细非空 → 行金额 > 0 且 ≤ 可核 → 净额 ≥ 0 → 净额 > 0 时收支方式必填 → 对手方/摘要必填 → 提交。

### §16.3 三态金额命名（全链路统一）

- 界面列名与文档统一为 **未核金额 / 核销中金额 / 已核金额**；不再使用“在途”作为列名。
- 状态枚举仍为：无需核销 / 未核销 / 核销中 / 部分核销 / 已核销。
- 后端字段统一：`remaining_amount / pending_amount / verified_amount`，接口 DTO 同名。
- 公式不变：已核 = 已审核且已结算；核销中 = 待审核或已审核未结算；未核 = 费用金额 − 已核 − 核销中（下限 0）。

### §16.4 列表交互规范（核销管理 / 账单中心 / 收支方式）

- **排序**：可排序列点击表头切换升/降序；数值按数值、文本按 zh-CN 拼音；当前排序列高亮箭头；默认排序为核销按到车时间倒序、账单按发起时间倒序、收支方式按 ID 升序。
- **表头筛选**：每列一个筛选入口，浮层按列类型提供：
  - 文本：包含匹配；
  - 下拉：枚举精确匹配（选项来自当前数据集）；
  - 数值区间：最小值/最大值，空值表示不限。
  应用后筛选按钮高亮；支持“清除”；与页面上方全局筛选按 AND 叠加。
- **单元格复制**：单元格悬浮显示复制按钮，复制显示文本（金额保留两位小数），toast 提示；勾选列与操作列不提供复制。
- **覆盖范围**：
  - 核销管理 11 个 Tab：单号/车次、客户/网点、单据状态、归属机构、核销状态、核销金额、未核金额、核销中金额、已核金额、各费用科目列。
  - 账单中心：账单号/摘要、账单类型、业务类型、收付方向、账单金额、审核状态、结算状态、收支方式、对手方。
  - 收支方式：收支名称、收支方式、用途、账户名称、开户银行、账号/收款码、归属机构、状态、备注。
- **状态保持与重置**：切换 Tab / 切换机构时清空列筛选与排序；页面级全局筛选与列筛选同时生效时，列表与合计均按交集计算。
- **空态**：列筛选无结果时显示“没有符合列筛选的记录 / 清除列筛选”，与全局筛选空态区分。

### §16.5 账单列拆分

- 账单列表原“账单类型 / 业务类型”合并列拆为 **账单类型**、**业务类型** 两列；账单类型用标签展示，业务类型用纯文本。
- 两列各自拥有独立的筛选枚举与排序键（`bill_type` / `business_type`），互不影响；统计口径与合计行不变。
- 本次拆列为展示层调整，**不新增表字段、不改 DDL**。

### §16.6 业务类型展示名统一（仅文案，不改枚举）

| business_type | 旧展示名 | 新展示名 |
|---|---|---|
| 1 | 运费收付 | **运费** |
| 2 | 返款支付 | **返款** |
| 3 | 运输费支付 | **运输费** |
| 4 | 落货费支付 | **落货费** |
| 5 | 外转费支付 | **外转费** |
| 6 | 派送费支付 | **派送费** |
| 7 | 代收款代收 | **代收款** |
| 8 | 承运商往来 | 承运商往来（不变） |
| 9 | 网点往来 | 网点往来（不变） |

**变更性质与影响面：**

- **仅展示名变更**：`business_type` 枚举值 1–9 不变，账单表存储值不变，接口仍返回 code；前端常量、文档、导出模板、消息/日志文案按新名渲染，不做数据回填。
- **无需 DDL、无数据迁移、无接口协议变更**；历史账单读取时按 code 映射新名，旧数据自然显示新名。
- **需要同步的位置**：前端 `BUSINESS_TEXT` 映射（原型已改）、后端枚举/注释、`sys_dict` 中若已存在 business_type 字典项、导出列头、通知模板。
- **注意**：若历史报表/导出曾按“运费收付”等旧文本做匹配，需要改为按 `business_type` code 匹配，避免改名后匹配不到。

## 附录 A：luohuo 逐项查证清单

| 查证对象 | 文件/位置 | 关键结论 |
|---|---|---|
| 核销设计定稿 | `luohuo/design/verification-design.md` §2.1–§2.9、§3.2–§3.4、§4.1–§4.6、C01–C23 | 7 Tab、部分核销、占用公式、5 表、单号、收支方式快照、撤销物理删除 |
| 核销表结构 | `luohuo/backend/app/models/verification.py:36-297` | 5 表逐字段；bill_type 1–4、business_type 1–8、net/gross/period、recon_sign、签收快照 |
| 核销 CRUD | `luohuo/backend/app/crud/verification.py` | `_occupancy_map:191-238`、`_calc_verify_status:484-500`、`fee_settle_map:504-569`、`start_verification:886-1150`、`audit_bill:1501-1560`、`settle_bill:1602-1701`、`cancel_settle_bill:1703-1762`、`revoke_bill:1768-1830`、`list_pay_channels:1881-2020` |
| 核销 API | `luohuo/backend/app/api/v1/biz/verification.py:57-550` | 列表/发起/账单/审核/结算/撤销/收支方式/运单核销 Tab |
| 核销前端 | `luohuo/frontend/src/views/biz/verification/index.vue`、`columns.js:22-130`、`bill.vue:4-43、416-449`、`system/payChannel/index.vue:68-96、123-130、179-181` | 三组 Tab、四态金额列、审核/结算两 Tab、收支方式字段 |
| 承运商对账设计 | `luohuo/design/carrier-reconciliation-design.md:31-45、63-75、106-123` | 复用 bill/item；bill_type=4；business_type=8；净额绝对值+方向；零净额 pay_direction=3；对账明细 recon_sign/签收快照；账单中心不新增 Tab |
| 客户对账设计 | `luohuo/design/customer-reconciliation-design.md:13-30、117-124、151-162` | 复用同一套；bill_type=5；business_type=9；网点/客户往来；审核/结算/撤销沿用核销 |
| 客户对账 DDL | `luohuo/design/customer-reconciliation-ddl.sql:79-118` | 只扩枚举注释，不新建对账表；对账菜单按钮独立，审核/结算沿用核销权限 |
| 对账前端 API | `luohuo/frontend/src/api/biz/verification.js` | 接口路径与动作 |

## 附录 B：yunshu 逐项查证清单

| 查证对象 | 文件/位置 | 关键结论 |
|---|---|---|
| 技术栈 | `backend/pom.xml:7-62` | Spring Boot 3.3.5 / Java 17 / MyBatis-Plus 3.5.7 / Flyway |
| 运单字段 | `V13__operation_waybill.sql:78-87`；`operation/entity/BizWaybill.java:153-199` | 现付/到付/回付/月结、现返/欠返、代收货款、状态、pay_method |
| 车次主表 | `V28__trip_base_tables.sql:33-56` | 运输费车次级字段（FEE0010/11/13）、到站汇总字段 |
| 子车次 | `V28__trip_base_tables.sql:82-117` | 一行=目的网点；到站卸车费/到站其他费（FEE0019/20） |
| 配载明细 | `V29__trip_waybill_tables.sql:7-56` | 每票归属 `trip_dest_id`，是落货费/到站运输费按子车次取数的基础 |
| 费用分摊 | `V29__trip_waybill_tables.sql:58-77` | `biz_trip_waybill_fee` 按配载单元×费用项分摊，合计等于车次费用 |
| 费用配置 | `V31__fee_type_config.sql:34-49`；`V39__fee_type_sort_and_reserved_items.sql:41-43`；`V44__enable_direct_cost_fee_types.sql` | FEE0010-13/19/20/22-27 编码与启停 |
| 到站付 | `V36__arrival_transport_fee_per_dest.sql:5-42` | FEE0012 按子车次 |
| 统一台账 | `V42__unified_fee_detail.sql:13-52`；`transport/entity/BizWaybillFee.java` | 来源事实/分摊/快照三层，fee_status/deleted/dept_id |
| 台账写入 | `FeeLedgerService.java:92-321` | 收入、返款、代收、派送、外转、车次/子车次写入点 |
| 费用编辑 | `TripFeeService.java:122-175`；`TripUnloadService.java:835-858` | 车次费用与到站费用保存 |
| 派送/外转 | `DispatchService.java:213/313/402`；`TransferOutService.java:182/249` | FEE0022/26、FEE0023/27 写入 |
| 菜单 | `V1__init_sys_menu.sql`；`V2__init_sys_menu_seed.sql:53-58`；`V37__finance_config_menu.sql` | 2301/2302/2303/2305/2306 已存在，财务父节点 1013 |
| 权限 | `PermissionService.java`；`frontend/src/stores/user.ts:51-53` | 菜单并集、按钮 perms 前端判定；后端无接口级校验 |
| 数据权限 | `common/datascope/DataScopeTables.java:8`；`DataScopeInterceptor.java` | 新业务表必须带 dept_id/create_by |
| 前端范式 | `components/base/SmartTable.vue`；`views/finance/config/components/FeeTypePanel.vue`；`utils/request.ts`；`router/menuToRoute.ts` | 列表/筛选/列设置/抽屉/请求封装 |
| 运单详情 | `frontend/src/views/operation/waybill/detail.vue:72-74` | “核销信息”Tab 现为空态，待填充 |

---

**本文档未执行任何 SQL、未修改任何代码、未提交。Q1–Q15 已全部拍板，可进入表结构评审与开发排期。**
