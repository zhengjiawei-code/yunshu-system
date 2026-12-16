# 收支交易明细 · 设计方案 v1.1（定稿）

> 日期：2026-12-16　作者：小助理　状态：**Q1–Q12 已由家伟逐项拍板，本版为定稿；本轮不写业务代码、不执行 DDL/DML、不改现有表**
> 输入：`/Users/apple/Desktop/收支交易明细设计思路.docx`（家伟提供，15 个字段）；家伟 2026-12-16 对 Q1–Q12 的答复
> 现状核对：`2026-12-02/verification-bill-paychannel/verification-design-v1.3.md`、`backend/src/main/resources/db/migration/V49__verification_bill_tables.sql`、`V59__pay_channel_scope.sql`、`BillService.settle/cancelSettle`、`FinanceNoGenerator`、前端 `finance/billCenter`、`components/base/SmartTable.vue`
> 配套产出：[V61 迁移脚本](../../backend/src/main/resources/db/migration/V61__finance_trade_tables.sql)（已移入迁移目录）、[V61 影响清单](V61-impact-list.md)、[开发计划](finance-trade-dev-plan-v1.0.md)、[原型](prototype/index.html)

## 变更记录

| 项 | v1.0 | v1.1（按拍板定稿） |
|---|---|---|
| Q1 交易类型 | 建议沿用账单枚举 | **沿用**，不新增 |
| Q2 业务来源 | 建议不新增代收/到付/月结/赔付枚举 | **不新增** |
| Q3 手工录入 | 建议禁止 | **禁止** |
| Q4 多账户 | 建议表结构预留、首期单账户 | **多账户二期再上**；首期只启用 1 个公司归集账户，不做账户管理页/调拨 |
| Q5 账户余额 | 建议首期实时维护 | **首期实时维护** |
| Q6 已冲销统计 | 建议计入发生额 | **计入** |
| Q7 退款/红冲 | 建议首期只做退款、不单独审批 | **按建议** |
| Q8 流水号 | 建议 6 位、全局连续 | **6 位** |
| Q9 归属机构 | 建议双机构字段 | **按建议** |
| Q10 对账流水粒度 | 建议逐明细生成 | **改为只生成一条净额流水**（承运商/网点对账按账单结算），数据模型与生成逻辑随之调整 |
| Q11 期初期末 | 建议只落字段 | **按建议** |
| Q12 导出 | 建议首期 CSV | **按建议** |

---

## §0 结论速览

| 项 | 结论 |
|---|---|
| 页面定位 | **资金流水台账**：账单中心结算结果的资金视角落账，只读、只增、可追溯；同时是往来对账/通道对账的明细底座 |
| 数据来源 | **只由来源单据生成，不接受独立手工录入**。唯一入口 = 账单中心「结算」事件；未来在线支付、账户支付也先落账单中心，再由同一入口生成 |
| 交易粒度 | **核销账单（bill_type 1–3）一条明细一条交易**；**对账账单（4–5）整单一条净额流水**（Q10 拍板） |
| 新增表 | 2 张：`biz_finance_trade`（交易明细）、`biz_finance_account`（资金账户）；单号复用现有 `biz_verification_no_seq`（前缀 RE/PY） |
| 改动存量表 | **0 张**。运单/车次/账单/明细均不改结构 |
| 冲销口径 | 取消结算不删不改原交易：把原交易置「已冲销」，同时生成一条 `trade_mode=2 退款` 的反向交易，成对抵消，余额可复算 |
| 交易状态 | 1 待确认 / 2 已确认 / 3 已冲销（原交易被反向冲销后置此态） |
| 首期不做 | 多账户管理与调拨、期初期末结转、银行/通道对账文件、交易审批流、在线支付与账户支付接入 |
| 拍板状态 | **Q1–Q12 已闭环**（§8）；新增 Q13 历史流水是否补录、Q14 初始归集账户信息、Q15 净额为 0 是否出流水，需在上线前确认 |

---

## §1 需求解读

### §1.1 家伟原文的 15 个字段

交易时间、结算编号、交易单号、费用名称、交易金额、交易类型、交易渠道、归集账户、账户余额、交易模式、收支类型、收支方式、三方交易编号、交易流水号。

原文同时明确了三条未来链路：

1. **账单中心结算**（主链路）：核销管理各 Tab 发起核销 → 账单中心审核 → 结算 → 按「运单号/车次号 × 费用名称」生成收支明细；一张账单里有多票运单或多条费用，就生成多条明细。
2. **手工单据**（未来）：手工收据、手工报销单的核销，数据先进入账单中心，再走同一条生成链路。
3. **在线支付 / 账户支付**（未来）：扫码付运费、网点账户预充值后现付/到付直接扣账户，成功后生成明细；渠道分别为「平台线上-银联」和「平台账户」。

### §1.2 这套页面要承载什么

| 层级 | 承载内容 | 说明 |
|---|---|---|
| L1 流水台账 | 每一笔资金进出可查、可按时间/机构/账户/往来单位汇总 | 这是页面的第一职责。核销管理看的是「业务进度」，账单中心看的是「结算动作」，交易明细看的是「钱」 |
| L2 结算闭环 | 结算 → 落账；取消结算 → 反向冲销 | 做成只增台账 + 反向交易，账实才能对得上，审计才追得动 |
| L3 对账底座 | 为网点/承运商往来对账、银行与通道对账、账户余额核对提供明细 | 期初期末、余额、导出、对账文件都建立在「一条交易一行、金额带符号、有账户有方向」之上 |

### §1.3 明确「不是什么」

| 不是 | 原因 |
|---|---|
| 不是核销/账单的第二套操作界面 | 交易明细页不提供审核、结算、改金额；这些动作留在账单中心，避免两处改同一笔钱 |
| 不是费用台账 | 费用金额、已核/核销中/可核三态留在核销管理与账单明细，交易表只存结算后的**金额快照** |
| 不是独立记账凭证 | 本项目不做会计科目/借贷分录；交易明细是资金流水，不是总账凭证。若以后要凭证，另起凭证模块由本表派生 |
| 不是手工记账入口 | 手工收据/报销单走「手工单据 → 账单中心」，避免绕过审核直接改资金 |

---

## §2 行业对标：原文未覆盖但必须有的内容

对标成熟 TMS（G7、oTMS、蓝桥、运满满企业版）与财务结算系统（用友/金蝶资金模块）的「资金流水」设计，补齐如下 10 项：

| # | 能力 | 成熟做法 | 本项目落法 |
|---|---|---|---|
| 1 | 交易唯一性 | 每笔流水有全局唯一流水号，业务侧另有幂等键，防止重复结算重复记账 | `trade_no` 唯一；`idem_key = settleId:itemId:mode` 唯一，重复回调/重复点击直接幂等返回 |
| 2 | 交易类型 | 与业务单据类型同构，不另起一套枚举 | 直接沿用账单 `bill_type`：1 运单收付款 / 2 车次收付款 / 3 手工单据 / 4 承运商对账 / 5 网点对账 |
| 3 | 业务来源 | 分两层：**来源单据类型** + **业务场景**。行业里「到付/月结/代收」是费用项，不是单据类型 | `source_type`（1 运单 2 车次 3 子车次 4 手工单据） + `business_type`（沿用账单 1–9） + `fee_code/fee_name`。不新增「到付/月结/代收」枚举 |
| 4 | 往来单位 | 收付款对象必须结构化，不能只存一个名字 | `counterparty_type`（1 客户 2 网点 3 承运商 4 司机 5 其他）+ `counterparty_id` + 名称快照 + 收付角色 |
| 5 | 金额与方向 | 金额带符号 + 独立方向字段，双写互校，禁止用正负号代替方向 | `trade_type`（1 收入 2 支出）+ `amount`（收入正、支出负），入库前强校验两者一致；金额一律 `DECIMAL(14,2)`，禁止浮点 |
| 6 | 结算方式与账户 | 「渠道」和「账户」分开：渠道是收付场景，账户是资金归属 | `channel_scene`（1 平台线下 2 平台线上 3 平台账户）+ `pay_channel_*`（收支方式快照）+ `account_id`（归集账户） |
| 7 | 机构与主体 | 双机构维度：业务归属机构（算谁的业绩/成本）与结算发起机构（谁有权限看） | `dept_id` 结算发起机构（框架数据权限列）+ `biz_dept_id` 费用归属机构，两个都落表 |
| 8 | 业务日期 vs 记账日期 | 业务日期用于业绩归属，记账日期用于余额与期间 | `business_date`（业务发生日）+ `accounting_date`（结算/支付成功日）+ `period`（yyyy-MM） |
| 9 | 状态机 | 待确认 → 已确认 → 已冲销；冲销不物理删除 | 见 §5.6。取消结算 = 原交易置已冲销 + 生成退款交易 |
| 10 | 追溯与审计 | 从流水能一键回到来源单据与结算单；所有动作留痕 | `bill_id/bill_item_id/settle_id/source_id` 全链路外键 + 详情页链路图 + 审计字段 + 操作日志 |

---

## §3 与现有模块的边界和复用

### §3.1 职责矩阵

| 模块 | 职责 | 与交易明细的关系 | 复用点 |
|---|---|---|---|
| 核销管理 `/finance/verification` | 按费用 Tab 选单据、发起核销、生成账单 | 上游之一，**不直接生成交易**；核销只改变核销进度 | 费用字典、三态金额、单据快照 |
| 账单中心 `/finance/bill-center` | 审核 / 驳回 / 取消审核、结算 / 取消结算、撤销 | **唯一生成入口**：结算 → 生成交易；取消结算 → 生成退款交易 | 账单/明细/结算记录/操作日志、`SOA`/`RAB` 单号、收支方式快照 |
| 收支方式 `/finance/pay-method` | 维护渠道配置、账户信息、使用范围（全部机构/本机构/本机构及下级/指定机构） | 交易引用其 ID 并快照类型/名称/账号 | `sys_pay_channel` + `sys_pay_channel_scope`，**不复制使用范围逻辑** |
| 运单费用 / 车次费用 | 费用产生与三态核销进度 | 交易只读快照，**绝不反写**费用金额与核销状态 | `biz_waybill_fee`、车次/子车次费用 |
| 客户 / 承运商 / 网点 / 机构 | 往来单位与数据权限 | 交易做 ID + 名称快照，不级联改历史 | `sys_dept`、客户、承运商主数据 |
| 收支交易明细（本方案） | 资金流水台账、余额、对账底座 | 下游：只读、只增 | 账单结算记录、收支方式、单号序列、SmartTable 列表基座 |

### §3.2 汇总生成还是独立录入？——推荐「只由来源生成」

| 方案 | 评价 |
|---|---|
| A. 完全由来源汇总生成（推荐） | 资金与账单永远一致；对账能闭合；无需二次审核；审计链路完整。代价：手工场景必须先有单据 |
| B. 完全独立录入 | 会出现「有流水没账单/有账单没流水」，对账永远对不平；不推荐 |
| C. 两者兼有 | 只允许「手工单据」这一类走账单中心 `bill_type=3`，再由账单结算生成流水。**本质仍是 A**，但满足手工收据/报销单诉求 |

**推荐 A + 手工单据走账单中心**。理由：家伟原文说「手工单据数据也会进入账单中心」，说明手工场景本来就规划了单据载体，不需要在交易明细里再造一个录入入口。交易明细页因此**不提供新增/编辑/删除按钮**，只提供查询、详情、导出。

### §3.3 生成时机

| 触发动作 | 生成内容 | 交易状态 | 交易模式 | 渠道 |
|---|---|---|---|---|
| 账单中心「结算」 | 核销账单（1–3）：按明细逐行生成，一行一条；对账账单（4–5）：**整单只生成一条净额流水**（Q10） | 已确认 | 正常 | 平台线下（默认） |
| 账单中心「取消结算」 | 原交易置已冲销 + 按原粒度生成反向交易（明细逐行 / 对账单条） | 原：已冲销；反向：已确认 | 退款 | 同原交易 |
| 核销撤销（未结算） | 不生成任何交易 | — | — | 生成时机只在结算，撤销不涉及资金 |
| 在线支付成功（未来） | 回调成功后生成；回调前可先落「待确认」 | 待确认 → 已确认 | 正常 | 平台线上-通道名 |
| 在线支付退款（未来） | 通道退款成功后生成反向交易 | 已确认 | 退款 | 平台线上-通道名 |
| 账户支付/扣款（未来） | 扣款成功后生成 | 已确认 | 正常 | 平台账户 |

> 生成动作建议放在 `BillService.settle / cancelSettle` 同一个事务内（与现有 `biz_verification_settle` 写入同事务），保证「结算成功 ⇔ 流水存在」。若后续接在线支付异步回调，再补事件/补偿机制。

### §3.4 不重复造轮子清单

1. 交易类型、业务类型、费用编码**全部复用**账单/费用字典，不新建枚举。
2. 往来单位复用客户/承运商/网点主数据，只存快照。
3. 收支方式及其「使用范围四档」复用 `sys_pay_channel` + `sys_pay_channel_scope`，交易只存 `pay_channel_id` 与快照。
4. 单号复用 `biz_verification_no_seq`（已登记数据权限豁免），新增前缀 `RE` / `PY`，不建新序列表。
5. 列表页复用 `SmartTable` + `useColumnConfig` + `ColumnFilter` + 列设置 + 汇总行 + 导出范式，与账单中心完全同构。
6. 操作日志复用账单 `biz_verification_oplog` 展示结算动作；交易自身的冲销动作写本表审计字段（是否单建日志表见 Q7）。

---

## §4 页面结构

### §4.1 路由、菜单、权限

| 项 | 建议值 |
|---|---|
| 菜单 | 新增 `2307`，父级 `1013`（财务），名称「收支交易明细」，`/finance/trade`，组件 `finance/tradeDetail/index`，排序 70（排在账单中心 50、收支方式 60 之后） |
| 按钮权限 | `3515 finance:trade:list`（列表/详情）、`3516 finance:trade:export`（导出） |
| 数据权限 | 默认按 `dept_id`（结算发起机构）走现有 `DataScopeContext`；`biz_finance_account` 视账户类型决定是否纳入机构权限（见 Q4） |
| 只读约束 | 无新增/编辑/删除/审核/结算按钮；冲销只能由账单中心「取消结算」触发 |

### §4.2 布局（草图）

```
┌──────────────────────────────────────────────────────────────────────────┐
│ 收支交易明细                                                            │
│ 统计通过系统完成的收入与支出，一条结算明细一条流水。                     │
├──────────────────────────────────────────────────────────────────────────┤
│ 统计卡：交易笔数 / 收入合计 / 支出合计 / 净流水 / 退款合计 / 归集账户余额 │
├──────────────────────────────────────────────────────────────────────────┤
│ [交易时间 本月 ▾] [收支类型 ▾] [交易类型 ▾] [交易渠道 ▾] [状态 ▾]        │
│ [流水号/单号/结算编号 搜索          ]              [重置] [导出] [列设置] │
│                                                         [20 条/页 ▾ 分页]│
├──────────────────────────────────────────────────────────────────────────┤
│ 序号 │交易流水号▲│交易时间│收支│模式│交易金额│费用名称│交易单号│结算编号│ │
│  1   │RE2026... │12-15.. │收入│正常│ +1,200 │现付运费│YD...  │RAB...  │ │
│  2   │PY2026... │12-15.. │支出│正常│  -320  │现返   │YD...  │RAB...  │ │
│  3   │PY2026... │12-15.. │支出│退款│  -200  │现返   │YD...  │RAB...  │ │
│ …    │          │        │    │    │        │        │       │        │ │
│ 合计（共 1,286 条）                │+331,200│        │       │        │ │
└──────────────────────────────────────────────────────────────────────────┘
```

### §4.3 列表字段清单

> 规范：列名居中、不换行；列宽按权重用 `width`（定宽）或 `minWidth + flex`（弹性文本列）；`maxWidth` 默认 320；**严禁合并列**；颜色只用设计 token；所有数据列默认 `sortable="custom"`，可筛列挂 `ColumnFilter`。

| # | 字段名 | 含义 | 数据来源 | 类型/格式 | 可筛 | 可排 | 列宽建议 | 默认显示 |
|---|---|---|---|---|---|---|---|---|
| 1 | 序号 | 行号，跨页连续 | 前端计算 | 数字 | 否 | 否 | width 60，左固定 | 是 |
| 2 | 交易流水号 | 资金流水唯一号，可点击进详情 | `trade_no` | RE/PY + yyyyMMdd + 6 位 | 文本 | 是 | width 200，左固定 | 是 |
| 3 | 交易时间 | 结算完成/支付成功时间 | `trade_time` | yyyy-MM-dd HH:mm:ss | 日期区间 | 是 | width 170 | 是 |
| 4 | 收支类型 | 收入/支出 | `trade_type` | 字典：1 收入 2 支出 | 下拉 | 是 | width 96 | 是 |
| 5 | 交易模式 | 正常/退款 | `trade_mode` | 字典：1 正常 2 退款 | 下拉 | 是 | width 96 | 是 |
| 6 | 交易金额 | 带符号金额，收入正、支出负 | `amount` | DECIMAL(14,2)，右对齐 + 等宽数字 | 数值区间 | 是 | width 140 | 是 |
| 7 | 费用名称 | 正常流水=现付/到付/月结/返款…；对账净额流水=「往来对账净额」 | `fee_name` 快照 | 文本（费用字典） | 下拉 | 是 | width 140 | 是 |
| 8 | 交易单号 | 运单号 / 车次号 / 手工单号；**对账净额流水取账单号** | `source_no` | 文本 | 文本 | 是 | minWidth 180，flex 1 | 是 |
| 9 | 结算编号 | 结算单号 | `settle_no` | RAB + yyyyMMdd + 4 位 | 文本 | 是 | width 180 | 是 |
| 10 | 交易类型 | 运单收付款/车次收付款/手工单据/承运商对账/网点对账 | `bill_type` | 字典（沿用账单） | 下拉 | 是 | width 120 | 是 |
| 11 | 交易渠道 | 平台线下/平台线上/平台账户 | `channel_scene` | 字典 | 下拉 | 是 | width 120 | 是 |
| 12 | 收支方式 | 微信/支付宝/银行卡/现金… | `pay_channel_name` 快照 | 文本 | 文本 | 是 | width 150 | 是 |
| 13 | 往来单位 | 客户/承运商/网点/司机 | `counterparty_name` 快照 | 文本 | 文本 | 是 | minWidth 160，flex 1 | 是 |
| 14 | 交易状态 | 待确认/已确认/已冲销 | `trade_status` | 状态徽标 | 下拉 | 是 | width 104 | 是 |
| 15 | 操作 | 详情 | — | 链接 | 否 | 否 | width 80，右固定 | 是 |
| 16 | 业务类型 | 运费/返款/运输费/落货费/外转费/派送费/代收款/承运商往来/网点往来 | `business_type` | 字典（沿用账单） | 下拉 | 是 | width 110 | 否（可开） |
| 17 | 归属机构 | 费用归属机构 | `biz_dept_id → dept_name` | 文本/机构树 | 下拉 | 是 | width 130 | 否（可开） |
| 18 | 记账日期 | 计入余额与期间的日期 | `accounting_date` | yyyy-MM-dd | 日期区间 | 是 | width 120 | 否（可开） |
| 19 | 交易后余额 | 该笔记账后归集账户余额 | `balance_after` | DECIMAL(16,2)，右对齐 | 数值区间 | 是 | width 140 | 否（可开） |
| 20 | 三方交易编号 | 银联/微信/支付宝返回号 | `third_trade_no` | 文本 | 文本 | 是 | width 190 | 否（可开） |
| 21 | 摘要 | 结算备注/冲销原因 | `remark` | 文本 | 文本 | 否 | minWidth 220，flex 2，maxWidth 320 | 否（可开） |

默认显示 15 列（含序号与操作），其余通过「列设置」开启；列顺序、显隐、宽度持久化到 `localStorage`（`finance:trade:list`），与账单中心一致。

> **对账净额流水的展示口径（Q10）**：`交易类型` 显示「承运商对账 / 网点对账」，`交易单号` 显示账单号（`source_no = bill_no`），`费用名称` 显示「往来对账净额」，`费用编码` 详情页显示 `—`；`业务类型` 显示「承运商往来 / 网点往来」（沿用账单 8/9）。这类流水不参与按费用项的下钻统计，只参与金额与往来单位汇总。

### §4.4 筛选条件

| 区域 | 条件 | 说明 |
|---|---|---|
| 快捷时间 | 今日 / 近 7 天 / 本月 / 上月 / 自定义 | 默认「本月」，作用于 `trade_time` |
| 表头筛选 | 交易流水号（文本）、交易时间（区间）、收支类型、交易模式、交易金额（区间）、费用名称、交易单号、结算编号、交易类型、交易渠道、收支方式、往来单位、交易状态 | 与列一一对应，参数 `f_<key>=...`，区间用 `min~max`，多选用逗号 |
| 全局搜索（可选） | 流水号 / 交易单号 / 结算编号 / 三方交易编号 四合一模糊 | 一期可先不做，用列筛选覆盖；二期补 |
| 重置 | 清空所有筛选并回到第 1 页 | — |

### §4.5 统计卡口径

统计范围 = **当前筛选命中集合（不受分页影响）**；余额卡除外。

| 卡片 | 口径 | 备注 |
|---|---|---|
| 交易笔数 | 命中行数 | 含已冲销与退款，便于核对 |
| 收入合计 | `Σ amount where amount > 0` | 含已冲销原交易（发生过的事实） |
| 支出合计 | `Σ ABS(amount) where amount < 0` | 含退款交易 |
| 净流水 | 收入合计 − 支出合计 | 取消结算后原单与退款成对抵消，净额归零 |
| 退款合计 | `Σ ABS(amount) where trade_mode = 2` | 单独看退款规模 |
| 当前归集账户余额 | `biz_finance_account.current_balance`（实时） | **不随筛选变化**，展示公司资金池现状 |

> 口径争议点：已冲销原交易是否计入收入/支出。本方案选择**计入**（发生额口径），因为「钱确实收过又退了」，这样净流水能自然归零（Q6 已拍板）。对账净额流水按整单 1 笔计入笔数，不按明细拆。

### §4.6 分页与默认排序

- 分页：`20 / 50 / 100`，默认 20；服务端分页，返回 `records / total / summary`。
- 默认排序：`trade_time DESC, id DESC`。
- 排序白名单：交易流水号、交易时间、交易金额、记账日期、交易后余额、交易状态；其余列可筛不可排。
- 金额列右对齐、`font-variant-numeric: tabular-nums`；空值统一显示 `—`。

### §4.7 详情抽屉

宽 1200px（与账单详情一致），`destroy-on-close`，头部概要与页签：

**头部概要**：交易流水号 + 标签（收支类型 / 交易模式 / 交易状态）+ 金额大字（收入绿色、支出红色、退款灰色描边）+ 交易时间 + 往来单位。

**页签 1 · 交易信息**（两栏 info-grid）

| 分组 | 字段 |
|---|---|
| 流水 | 交易流水号、交易时间、业务日期、记账日期、会计期间、交易状态 |
| 分类 | 收支类型、交易模式、交易类型、业务类型、费用名称、费用编码 |
| 金额 | 交易金额、交易后余额、原交易流水号（退款时） |
| 收付 | 交易渠道、收支方式、收付账户（户名/开户行/账号快照）、三方交易编号、三方支付时间 |
| 关系 | 往来单位 + 类型 + 收付角色、归属机构、结算机构、操作人、摘要 |

**页签 2 · 关联业务单据**

- 追溯链路（纵向 timeline）：核销账单为 `来源单据（运单/车次）` → `核销账单（账单号）` → `结算单（结算编号）` → `交易流水`；对账净额流水为 `对账账单（账单号）` → `结算单` → `交易流水`；退款交易额外展示 `原交易 → 退款交易`。
- 单据卡片：来源单据号（可跳运单/车次详情）、账单号（可跳账单中心并带 `?billNo=` 深链，复用现有深链能力）、结算编号、结算金额、结算人、结算时间。
- 费用行卡片：核销流水展示费用编码/名称、费用金额、已核金额、核销中金额、本次实核金额；**对账净额流水改为展示应收合计、应付合计、净额与对账区间**（`gross_receivable / gross_payable / net_amount / period_start / period_end`）。

**页签 3 · 操作日志**

| 时间 | 动作 | 操作人 | 说明 |
|---|---|---|---|
| 2026-12-15 10:22 | 生成流水 | 张三（结算） | 随账单 RAB… 结算生成 |
| 2026-12-15 14:05 | 冲销 / 生成退款 | 李四（取消结算） | 原因：客户退运 |

### §4.8 交互与视觉规范（对齐项目统一列表规范）

- 列名居中不换行，表头 `col-head` 结构与账单中心一致；表头筛选图标紧跟列名。
- 列宽：定宽列用 `width`，文本列用 `minWidth + flex`，全部受 `SmartTable` 的 320px 上限与 80px 下限约束；支持拖拽并持久化。
- 严禁合并列：交易类型与业务类型分开、收支类型与交易模式分开、结算编号与交易单号分开。
- 颜色：状态徽标用 `--color-success/warning/danger/info` 的 `-light-5` 底 + `-text` 字；金额正数用 `--color-success-text`、负数用 `--color-danger-text`、退款用 `--color-text-secondary`；链接用 `--color-primary`。禁止写死色值。
- 复制：单元格点击复制沿用 `SmartTable` 基座能力；流水号复制时不带空格。
- 空态：`暂无交易流水`；加载态 `v-loading`；导出中按钮 `loading`。

---

## §5 数据模型草案

### §5.1 表清单

| 表 | 用途 | 生命周期 |
|---|---|---|
| `biz_finance_trade` | 交易明细（资金流水台账） | 只增；冲销走反向交易，不物理删除 |
| `biz_finance_account` | 资金账户（归集户/通道户/网点预存户） | 首期只初始化 1 条公司归集账户 |
| `biz_verification_no_seq`（复用） | 日流水，新增前缀 `RE` / `PY` | 已有表，已登记数据权限豁免 |
| `biz_finance_trade_oplog` | 交易动作日志（冲销/红冲/人工调整） | **二期**；首期用审计字段 + 账单 oplog 覆盖 |

### §5.2 `biz_finance_trade`（交易明细）

```sql
CREATE TABLE `biz_finance_trade` (
  `id`                BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `trade_no`          VARCHAR(24) NOT NULL COMMENT '交易流水号：RE/PY+yyyyMMdd+6位日流水，全局唯一',
  `trade_type`        TINYINT NOT NULL COMMENT '收支类型：1收入 2支出',
  `trade_mode`        TINYINT NOT NULL DEFAULT 1 COMMENT '交易模式：1正常 2退款（反向）',
  `trade_status`      TINYINT NOT NULL DEFAULT 2 COMMENT '状态：1待确认 2已确认 3已冲销',
  `trade_time`        DATETIME NOT NULL COMMENT '交易时间：结算完成/支付成功时间',
  `amount`            DECIMAL(14,2) NOT NULL COMMENT '带符号金额：收入正、支出负',
  `currency`          CHAR(3) NOT NULL DEFAULT 'CNY' COMMENT '币种',
  `bill_id`           BIGINT UNSIGNED NOT NULL COMMENT '账单ID',
  `bill_no`           VARCHAR(20) NOT NULL COMMENT '账单号快照',
  `bill_type`         TINYINT NOT NULL COMMENT '交易类型（沿用账单）：1运单收付款 2车次收付款 3手工单据 4承运商对账 5网点对账',
  `business_type`     TINYINT NOT NULL COMMENT '业务类型（沿用账单）：1运费 2返款 3运输费 4落货费 5外转费 6派送费 7代收款 8承运商往来 9网点往来',
  `bill_item_id`      BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '账单明细ID；核销账单=明细行ID，对账账单净额流水=0',
  `settle_id`         BIGINT UNSIGNED NOT NULL COMMENT '结算记录ID',
  `settle_no`         VARCHAR(20) NOT NULL COMMENT '结算编号快照',
  `source_type`       TINYINT NOT NULL COMMENT '来源单据类型：1运单 2车次 3子车次 4手工单据 5对账账单',
  `source_id`         BIGINT UNSIGNED NOT NULL COMMENT '来源单据ID；对账净额流水=账单ID',
  `source_no`         VARCHAR(64) NOT NULL COMMENT '交易单号：运单号/车次号/手工单号；对账净额流水=账单号',
  `fee_id`            BIGINT UNSIGNED NULL COMMENT '费用行ID（biz_waybill_fee.id 等，可空）',
  `fee_code`          VARCHAR(16) NULL COMMENT '费用编码（统计口径）；对账净额流水为空',
  `fee_name`          VARCHAR(64) NULL COMMENT '费用名称快照；对账净额流水固定为「往来对账净额」',
  `fee_category`      TINYINT NULL COMMENT '费用分类快照：1收入 2成本 3代收 4代付',
  `counterparty_type` TINYINT NULL COMMENT '往来单位类型：1客户 2网点 3承运商 4司机 5其他',
  `counterparty_id`   BIGINT UNSIGNED NULL COMMENT '往来单位ID',
  `counterparty_name` VARCHAR(128) NULL COMMENT '往来单位名称快照',
  `counterparty_role` TINYINT NULL COMMENT '收付角色：1付款人 2收款人',
  `channel_scene`     TINYINT NOT NULL DEFAULT 1 COMMENT '交易渠道：1平台线下 2平台线上 3平台账户',
  `third_trade_no`    VARCHAR(64) NULL COMMENT '三方交易编号（银联/微信/支付宝）',
  `third_pay_time`    DATETIME NULL COMMENT '三方支付/退款成功时间',
  `pay_channel_id`    BIGINT UNSIGNED NULL COMMENT '收支方式ID',
  `pay_channel_type`  TINYINT NULL COMMENT '收支方式类型快照：1微信 2支付宝 3银行卡 4其他 5现金',
  `pay_channel_name`  VARCHAR(64) NULL COMMENT '收支方式名称快照',
  `account_id`        BIGINT UNSIGNED NOT NULL COMMENT '资金账户ID（首期固定为公司归集户）',
  `account_name`      VARCHAR(128) NOT NULL COMMENT '账户户名快照',
  `account_bank`      VARCHAR(64) NULL COMMENT '开户银行快照',
  `account_no`        VARCHAR(64) NULL COMMENT '账号/收款码快照',
  `balance_before`    DECIMAL(16,2) NOT NULL COMMENT '记账前账户余额',
  `balance_after`     DECIMAL(16,2) NOT NULL COMMENT '记账后账户余额',
  `dept_id`           BIGINT UNSIGNED NOT NULL COMMENT '结算发起机构（数据权限口径，取账单 dept_id；框架按此列过滤）',
  `biz_dept_id`       BIGINT UNSIGNED NOT NULL COMMENT '费用归属机构（统计口径，取账单明细 dept_id 快照）',
  `customer_id`       BIGINT UNSIGNED NULL COMMENT '客户ID快照',
  `customer_name`     VARCHAR(128) NULL COMMENT '客户名称快照',
  `business_date`     DATE NOT NULL COMMENT '业务日期：来源单据业务发生日',
  `accounting_date`   DATE NOT NULL COMMENT '记账日期：结算/支付成功日',
  `period`            CHAR(7) NOT NULL COMMENT '会计期间 yyyy-MM',
  `reverse_of_id`     BIGINT UNSIGNED NULL COMMENT '被冲销的原交易ID（退款交易填写）',
  `reversed_by_id`    BIGINT UNSIGNED NULL COMMENT '冲销它的退款交易ID（原交易填写）',
  `settle_by`         BIGINT UNSIGNED NULL COMMENT '结算人ID',
  `settle_by_name`    VARCHAR(50) NULL COMMENT '结算人姓名快照',
  `remark`            VARCHAR(500) NULL COMMENT '摘要/冲销原因',
  `idem_key`          VARCHAR(96) NOT NULL COMMENT '幂等键：settleId:billItemId:mode（对账净额 billItemId=0）',
  `create_by`         BIGINT UNSIGNED NULL COMMENT '创建人',
  `create_time`       DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_by`         BIGINT UNSIGNED NULL COMMENT '修改人',
  `update_time`       DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
  `deleted`           TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除：台账禁止置1，保留字段兼容框架',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_trade_no` (`trade_no`),
  UNIQUE KEY `uk_trade_idem` (`idem_key`),
  UNIQUE KEY `uk_trade_settle_item` (`settle_id`,`bill_item_id`,`trade_mode`),
  KEY `idx_trade_time` (`trade_time`),
  KEY `idx_trade_dept_time` (`dept_id`,`trade_time`),
  KEY `idx_trade_bizdept_time` (`biz_dept_id`,`accounting_date`),
  KEY `idx_trade_bill` (`bill_id`),
  KEY `idx_trade_settle` (`settle_id`),
  KEY `idx_trade_source` (`source_type`,`source_id`),
  KEY `idx_trade_counterparty` (`counterparty_type`,`counterparty_id`),
  KEY `idx_trade_account_time` (`account_id`,`trade_time`),
  KEY `idx_trade_fee` (`fee_code`,`trade_time`),
  KEY `idx_trade_status` (`trade_status`,`trade_mode`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='收支交易明细（资金流水台账，只增；冲销走反向交易）';
```

> 两条生成粒度（Q10）：
> - **核销账单（bill_type 1–3）**：一条账单明细一条流水，`bill_item_id` 取 `biz_verification_item.id`，`fee_code/fee_name` 取明细快照。
> - **对账账单（bill_type 4–5）**：整单只生成一条净额流水，`bill_item_id=0`、`source_type=5`、`source_id=bill_id`、`source_no=bill_no`、`fee_code=NULL`、`fee_name='往来对账净额'`；`trade_type` 按 `bill.net_amount` 正负判定，`amount=bill.net_amount`。净额为 0 时不生成流水（与账单「无需收付」一致）。
> - 因此 `balance_*`、`period` 等字段全部为首期实值字段，不是预留空列。

### §5.3 `biz_finance_account`（资金账户）

```sql
CREATE TABLE `biz_finance_account` (
  `id`              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `account_code`    VARCHAR(32) NOT NULL COMMENT '账户编码：AC+6位，全局唯一',
  `account_name`    VARCHAR(128) NOT NULL COMMENT '账户名称/户名',
  `account_type`    TINYINT NOT NULL COMMENT '1公司归集户 2支付通道户 3网点预存户 4其他',
  `dept_id`         BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '归属机构：0=总部全局，>0=网点预存户',
  `pay_channel_id`  BIGINT UNSIGNED NULL COMMENT '关联收支方式（通道户填写）',
  `bank_name`       VARCHAR(64) NULL COMMENT '开户银行',
  `account_no`      VARCHAR(64) NULL COMMENT '银行账号/收款码',
  `currency`        CHAR(3) NOT NULL DEFAULT 'CNY' COMMENT '币种',
  `opening_date`    DATE NULL COMMENT '期初日期',
  `opening_balance` DECIMAL(16,2) NOT NULL DEFAULT 0 COMMENT '期初余额',
  `current_balance` DECIMAL(16,2) NOT NULL DEFAULT 0 COMMENT '当前余额（随流水原子累加）',
  `status`          TINYINT NOT NULL DEFAULT 1 COMMENT '1启用 0停用',
  `remark`          VARCHAR(500) NULL COMMENT '备注',
  `create_by`       BIGINT UNSIGNED NULL COMMENT '创建人',
  `create_time`     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_by`       BIGINT UNSIGNED NULL COMMENT '修改人',
  `update_time`     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
  `deleted`         TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_account_code` (`account_code`),
  KEY `idx_account_type` (`account_type`,`status`),
  KEY `idx_account_dept` (`dept_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='资金账户（归集户/通道户/网点预存户）';
```

余额维护规则（必须先定，影响实现）：

1. 结算事务内：`UPDATE biz_finance_account SET current_balance = current_balance + #{amount} WHERE id = #{accountId}`，随后回查得到 `balance_after`，反推 `balance_before` 写入流水。原子累加，不读改写。
2. 取消结算：原交易置已冲销，退款交易金额取反，余额自然回退，**不直接改历史流水**。
3. 账户 `current_balance` 允许被「期初 + 全部流水」重算校验（二期做余额巡检）。
4. **首期账户口径（Q4）**：只启用 1 条 `account_type=1` 的公司归集账户，代码里取「启用中的归集户」作为默认账户；不做账户管理页、不做调拨、不建网点预存户。表结构按多账户预留，二期直接加数据与页面，不改表。
5. 该账户由 V61 以幂等 `INSERT ... WHERE NOT EXISTS` 写入 1 条虚拟归集户（户名「公司归集户（虚拟）」，开户行/账号为空，期初取上线时点实际余额；家伟 2026-12-16 定稿），执行证据见 [V61-execution-record.md](V61-execution-record.md)。

### §5.4 单号规则

| 流水 | 前缀 | 格式 | 说明 |
|---|---|---|---|
| 收入流水 | `RE` | `RE + yyyyMMdd + 6 位日流水` | 复用 `biz_verification_no_seq(seq_date, prefix)` |
| 支出流水 | `PY` | `PY + yyyyMMdd + 6 位日流水` | 同上 |

- 沿用 `FinanceNoGenerator.next(prefix)`，在结算事务内取号，保证同事务回滚不留号（与现有一致）。
- 位数按 Q8 拍板为 **6 位**（单日单方向上限 999,999 笔），与现有 SOA/RAB 的 4 位保持各自独立规则，不改存量序列。

### §5.5 唯一约束与幂等

| 约束 | 作用 |
|---|---|
| `uk_trade_no` | 流水号全局唯一 |
| `uk_trade_idem (idem_key)` | 结算/回调重复触发时幂等：重复插入直接捕获唯一键冲突并返回既有记录 |
| `uk_trade_settle_item (settle_id, bill_item_id, trade_mode)` | 同一结算单同一条明细，正常/退款各只能有一条；重结会产生新 `settle_id`，天然不冲突。对账净额流水 `bill_item_id=0`，同一结算单也只允许一条 |

> 没有用 `(bill_item_id, trade_mode)` 做唯一：同一账单明细在「取消结算后重结」时会产生多条正常流水，但分属不同 `settle_id`，属于合法历史。`bill_item_id` 用 `0` 而不是 `NULL`，正是为了让对账净额流水也受这条唯一约束保护（MySQL 唯一索引允许多个 NULL，会失去幂等）。

### §5.6 状态机与冲销规则

```
              结算成功                 取消结算
   [待确认] ─────────► [已确认] ──────────────► [已冲销]
      │                  ▲   │                     │
      │ 在线支付失败      │   │ 生成反向退款交易      │
      └──────► [已作废] ──┘   └──────────► 新 [已确认] 退款交易
```

| 状态 | 含义 | 可进入条件 | 是否计入余额 | 是否计入统计 |
|---|---|---|---|---|
| 1 待确认 | 已发起但资金未落定（在线支付回调前、账户扣款处理中） | 仅线上/账户渠道 | 否 | 否 |
| 2 已确认 | 资金已确认收付 | 线下结算即写；线上/账户回调成功 | 是 | 是（含退款交易） |
| 3 已冲销 | 原交易被反向冲销 | 取消结算时把原交易置为此态 | 曾计入，已由退款抵消 | 是（发生额口径，与退款成对归零） |

冲销规则：

1. **不物理删除、不改金额、不改方向**；原交易只改 `trade_status=3`、写 `reversed_by_id`。
2. 生成退款交易：金额取反、`trade_mode=2`、`reverse_of_id=原交易ID`、`settle_id/settle_no` 沿用原结算单（便于按结算单核对）。
3. 退款交易与普通交易共用列表，靠「交易模式」列区分；统计卡单列「退款合计」。
4. 冲销原因写入退款交易 `remark`，并进入账单 oplog（现有「取消结算」动作已记录原因）。

### §5.7 生成时序

**结算（BillService.settle，同事务）**

```
1. 校验账单：已审核、未结算
2. 取结算单号 RAB...
3. 更新账单 settle_status=1、settle_no、settle_time
4. 写 biz_verification_settle(status=1)
5. 更新 item.settle_time
6. 【新增】按账单类型决定粒度：
     a. bill_type 1–3：遍历 item，计算带符号金额，逐行生成
     b. bill_type 4–5：整单一条净额流水（bill_item_id=0，amount=net_amount）
     c. 每笔：取流水号 RE/PY → 账户余额原子累加 → 写 biz_finance_trade（status=2，mode=1，idem_key）
        · `dept_id` = 账单 `dept_id`（结算发起，权限列）
        · `biz_dept_id` = 明细 `dept_id`（费用归属；对账单取账单 `dept_id`）
7. totalsService.refreshBill
8. 写 oplog（现有）
```

**金额与方向计算（复用现有明细字段，不新增口径）**

| 来源 | 规则 |
|---|---|
| 运单/车次/手工单据账单（bill_type 1–3） | `amount = sign == 2 ? -actual_amount : actual_amount`；`amount > 0` → 收入，`< 0` → 支出；每行一条 |
| 承运商/网点对账账单（bill_type 4–5） | 不拆明细：`amount = bill.net_amount`；`> 0` 收入、`< 0` 支出；`= 0` 不生成流水；整单一条 |
| 兜底校验 | `Σ amount == bill.net_amount`（核销按账单金额、对账按净额），不等则整单回滚并告警 |

**取消结算（BillService.cancelSettle，同事务）**

```
1. 校验已结算
2. 账单 settle_status=0，清空 settle_no
3. biz_verification_settle.status=2，写取消原因
4. 【新增】按 settle_id 查正常流水（核销单多行、对账单一条）：
     a. 逐条置 trade_status=3，写 reversed_by_id
     b. 逐条生成反向退款流水（金额取反、mode=2、reverse_of_id）
     c. 账户余额原子累加反向金额
5. 清空 item.settle_time
6. refreshBill + oplog
```

### §5.8 与现有表关联

| 关联 | 方式 | 说明 |
|---|---|---|
| `biz_verification_bill` | `bill_id` + `bill_no` 快照 | 详情跳账单中心 `?billNo=` |
| `biz_verification_item` | `bill_item_id` + `fee_id` | 核销账单：一条明细一条流水；对账账单：`bill_item_id=0`，不回指明细 |
| `biz_verification_settle` | `settle_id` + `settle_no` 快照 | 按结算单核对；取消结算后 status=2 |
| `sys_pay_channel` | `pay_channel_id` + 类型/名称快照 | 收支方式改名不影响历史 |
| `sys_dept` | `dept_id`（结算发起）/ `biz_dept_id`（费用归属） | 双机构维度，`dept_id` 同时是数据权限列 |
| 运单 / 车次 / 子车次 | `source_type` + `source_id` + `source_no` 快照 | 不建物理外键，靠索引 |
| `biz_verification_no_seq` | 复用，前缀 RE/PY | 已豁免数据权限 |

### §5.9 数据权限

- 交易表带 `dept_id`（= 结算发起机构），直接复用现有拦截器（`DataScopeSqlHandler` 固定按 `dept_id` 过滤），无需改框架；列表默认按结算发起机构过滤。
- `biz_dept_id`（费用归属）用于统计与网点考核，不参与权限过滤，避免「发起在总部、费用归网点」时看不到。
- `biz_finance_account`：总部归集户 `dept_id=0` 视为全局；网点预存户按 `dept_id` 纳入权限（二期上多账户时生效）。
- 单号序列表已是豁免表，无需重复登记。

### §5.10 预留规划：现在落表 vs 只留接口

| 能力 | 首期落表/落字段 | 说明 |
|---|---|---|
| 多资金账户 | ✅ `account_id` + `biz_finance_account` 表 | 表结构按多账户预留；**首期只启用 1 条公司归集户**，账户管理与调拨二期再做（Q4） |
| 期初期末 / 余额 | ✅ `opening_balance/current_balance/balance_before/after/period` | 余额首期就要能显示，否则「账户余额」列无值 |
| 往来对账 | ✅ `counterparty_*` + `bill_id` + `source_*` | 对账页面二期，不建对账表 |
| 导出 / 对账文件 | ✅ 复用 CSV 导出范式 | 银行/通道对账文件二期，不落表 |
| 审批流 | ✅ `trade_status=1 待确认` 留位 | 首期不接工作流引擎，不建审批表 |
| 冲销 / 红冲 | ✅ `trade_mode=2` + `reverse_of_id/reversed_by_id` | 红冲（改金额重开）二期，不在首期 |
| 跨机构数据权限 | ✅ `dept_id`（结算发起）/ `biz_dept_id`（费用归属）双字段 | 复用现有机构树与 DataScope，不登记豁免 |
| 会计凭证 / 科目 | ❌ 不落表 | 本项目不做总账；若以后要做，另起凭证模块由流水派生 |
| 多币种 | ⚠️ 只落 `currency` 默认 CNY | 不建汇率表 |

---

## §6 原文 15 字段 → 建议调整对照表

| # | 原文 | 建议字段 | 处理 | 调整原因 |
|---|---|---|---|---|
| 1 | 交易时间 | `trade_time`，另加 `business_date` / `accounting_date` / `period` | 保留 + 拆三个日期 | 交易时间用于展示；业务日期用于业绩归属；记账日期与期间用于余额和期末对账。三者混用会导致跨月结算对不上 |
| 2 | 结算编号 | `settle_id` + `settle_no` | 保留，补 ID | 单号会因取消结算重结而变化，必须用 ID 定位；单号做快照展示 |
| 3 | 交易单号 | `source_type` + `source_id` + `source_no` | 拆分 | 运单号和车次号可能重号，只有一个字符串无法判断该跳哪个详情，也无法建索引；对账净额流水的「交易单号」取账单号（`source_type=5`） |
| 4 | 费用名称 | `fee_code` + `fee_name` | 拆编码 + 名称 | 名称用于展示，编码用于统计与筛选；费用改名后历史仍按快照展示；对账净额流水 `fee_code=NULL`、`fee_name='往来对账净额'` |
| 5 | 交易金额 | `amount` DECIMAL(14,2) 带符号 | 保留口径，明确精度 | 收入正、支出负，与 `trade_type` 强校验；禁止 float/double |
| 6 | 交易类型 | `bill_type` | 沿用账单枚举 | 与账单中心 1–5 完全一致，不新增第二套枚举 |
| 7 | 交易渠道 | `channel_scene`（1 线下 / 2 线上 / 3 账户）+ `third_trade_no` | 拆分 | 原文把渠道和三方号混在一起；渠道是场景枚举，三方号是通道返回值，用途不同 |
| 8 | 归集账户 | `account_id` + 户名/开户行/账号快照 | 文本改维度引用 | 账户要能维护、多账户、算余额；纯文本无法统计「某账户流水」。首期只启用 1 条公司归集户，多账户二期（Q4） |
| 9 | 账户余额 | `balance_before` + `balance_after` | 拆两个快照 | 只有余额无法核对变动是否正确；前后余额 + 金额可自校验 |
| 10 | 交易模式 | `trade_mode`（1 正常 2 退款）+ `reverse_of_id` | 扩展 | 退款必须能追到原交易，否则对账时不知道冲的是哪一笔 |
| 11 | 收支类型 | `trade_type`（1 收入 2 支出） | 保留 | 与金额符号强校验，双写防错 |
| 12 | 收支方式 | `pay_channel_id` + 类型/名称快照 | 保留，改引用 | 复用 `sys_pay_channel` 与「使用范围」能力，不复制配置 |
| 13 | 三方交易编号 | `third_trade_no` + `third_pay_time` | 保留 + 补时间 | 通道对账需要支付成功时间，回调可能晚于交易时间 |
| 14 | 交易流水号 | `trade_no`，RE/PY + yyyyMMdd + 6 位 | 调整位数 | 原文 4 位上限 9999/日/方向，高峰期有溢出风险；6 位留余量（见 Q8） |
| 15 | （原文无） | `trade_status` | 新增 | 在线支付/账户支付需要「待确认」；冲销需要「已冲销」 |
| 16 | （原文无） | `counterparty_type/id/name/role` | 新增 | 往来对账、账龄、按客户/承运商汇总的前提 |
| 17 | （原文无） | `dept_id`（结算发起）+ `biz_dept_id`（费用归属）+ `customer_*` | 新增 | 数据权限 + 业绩归属 + 客户维度统计；`dept_id` 沿用框架数据权限列名 |
| 18 | （原文无） | `idem_key` | 新增 | 重复结算、支付回调重试的幂等保障 |
| 19 | （原文无） | `create_* / update_* / settle_by / remark` | 新增 | 审计与追溯 |
| 20 | （原文无） | `currency` | 新增（默认 CNY） | 预留多币种，避免以后改主键结构 |
| 21 | （原文无） | 生成粒度：核销按明细、对账按净额 | 新增规则 | Q10 拍板；避免对账账单同时含应收应付时被拆成多条流水，导致往来单位口径分裂 |

---

## §7 分期建议

### §7.1 第一期（最小可用，建议与账单中心同批上线）

1. 建 2 张表 + 复用单号序列 + 菜单/权限（2307、3515/3516）。
2. `BillService.settle` / `cancelSettle` 同事务生成/冲销流水；金额方向规则 + 净额校验。
3. 列表页（统计卡 + 列筛选 + 排序 + 列设置 + 汇总行 + 分页）、详情抽屉三页签、CSV 导出。
4. 账户：初始化 1 条公司归集账户；实时余额 + 前后余额快照。
5. 数据权限按结算发起机构；机构显示按费用归属。

**验收口径**：任选一张已结算的核销账单，能在交易明细按结算编号查到与明细行数一致的流水，Σ金额 = 账单金额；任选一张对账账单，只生成 1 条净额流水且金额 = `net_amount`；取消结算后原流水变已冲销、出现等额退款流水、账户余额回退；列表合计与统计卡一致。详细任务与每步验收见 [finance-trade-dev-plan-v1.0.md](finance-trade-dev-plan-v1.0.md)。

### §7.2 第二期

- 多账户管理与账户调拨；网点预存户（充值/扣款流水）。
- 期初期末结转、余额巡检（期初 + 流水 = 当前余额）。
- 往来对账中心（网点/承运商对账页面）、账龄。
- 在线支付、账户支付接入（渠道线上/账户，待确认态 + 回调幂等）。
- 手工单据全链路（账单 `bill_type=3` 的真正录入页）。
- 交易动作日志表、冲销审批流。

### §7.3 第三期

- 银行/通道对账文件导入与自动勾对、差异处理。
- 资金日报/月报、按机构/客户/线路的资金分析。
- 红冲（改金额重开）、跨机构结算、凭证派生。

---

## §8 拍板结果与待确认项

### §8.1 Q1–Q12 拍板结果（2026-12-16）

| # | 问题 | 家伟答复 | 落地影响 |
|---|---|---|---|
| Q1 | 交易类型是否沿用账单 5 类？ | **沿用，不新增** | `bill_type` 直接用 1–5，前后端字典复用 `BILL_TYPE_TEXT` |
| Q2 | 是否新增代收/到付/月结/赔付枚举？ | **不新增** | 代收/到付/月结落 `fee_code`；赔付暂不建来源，未来若上线再加 `business_type=10` |
| Q3 | 是否允许手工新增/修改交易？ | **不允许** | 页面无新增/编辑/删除；手工收据/报销单走账单中心 `bill_type=3` |
| Q4 | 多账户是否首期就上？ | **暂不上，二期再上** | 首期保留 1 条公司归集户承载余额（不留空账户则「账户余额」无值），不做账户管理页、调拨、网点预存户 |
| Q5 | 账户余额是否首期实时维护？ | **是** | 结算事务内原子累加 + 前后余额快照；期初取上线时点余额 |
| Q6 | 已冲销原交易是否计入收支合计？ | **计入** | 统计卡按发生额口径，退款与原交易成对抵消，净流水归零 |
| Q7 | 退款/红冲是否分开？冲销是否审批？ | **按建议** | 首期只有退款（随取消结算自动生成、不单独审批）；红冲二期 |
| Q8 | 流水号位数与连续性？ | **6 位** | `RE/PY + yyyyMMdd + 6 位`，全局连续、不按机构分段 |
| Q9 | 归属机构口径？ | **按建议（双字段）** | `dept_id`（列名沿用框架）= 结算发起，管数据权限；`biz_dept_id` = 费用归属，管统计 |
| Q10 | 对账账单流水粒度？ | **只生成一条净额流水** | `bill_item_id=0`、`source_type=5`、`source_no=bill_no`、`amount=net_amount`；净额 0 不生成 |
| Q11 | 期初期末是否首期做？ | **按建议** | 只落 `period` / `accounting_date`，期末结转二期 |
| Q12 | 导出范围？ | **按建议** | 首期 CSV 明细导出；银行/通道对账文件二期 |

### §8.2 仍需在上线前确认（不影响建表，只影响初始化与数据口径）

| # | 问题 | 小助理建议 | 需要谁提供 |
|---|---|---|---|
| Q13 | 上线前已结算的历史账单是否补生成流水？ | **不补**。流水从上线日启用，期初余额取上线时点实际余额；历史账单只在账单中心可查，交易明细不回溯。若补历史，期初必须改为 0 并逐单重算，风险和工时都翻倍 | 家伟拍板 |
| Q14 | 初始归集账户的名称、开户行、账号、期初余额 | 已定稿：V61 幂等写入 1 条虚拟归集户，开户行/账号留空，期初=上线时点实际余额（本地/测试为 0） | 已执行 |
| Q15 | 对账账单净额为 0 时是否生成 0 元流水？ | **不生成**，与现有「无需收付」口径一致；列表里通过账单中心查看该账单 | 家伟确认 |

---

## §9 附录

### §9.1 配套产出

| 文件 | 内容 |
|---|---|
| [V61__finance_trade_tables.sql](../../backend/src/main/resources/db/migration/V61__finance_trade_tables.sql) | V61 迁移脚本（已移入迁移目录）：2 张表完整 DDL、回滚、虚拟归集户初始化 |
| [V61-impact-list.md](V61-impact-list.md) | 影响清单：新建表、涉及现有表、行数影响、DDL 风险点、上线顺序 |
| [finance-trade-dev-plan-v1.0.md](finance-trade-dev-plan-v1.0.md) | 第一期开发计划：任务拆解、顺序、并行项、验收标准、二期扩展点 |
| [prototype/index.html](prototype/index.html) | 列表页 + 统计卡 + 筛选 + 详情抽屉三页签的静态原型（无外部依赖），用于确认信息层级与列宽 |

### §9.2 查证清单

| 结论 | 依据 |
|---|---|
| 账单类型/业务类型/收付方向枚举 | `V49__verification_bill_tables.sql` L53–55；`FinanceEnums.java` |
| 结算单号 RAB + 日期 + 4 位 | `FinanceNoGenerator.java`；`BillService.settle` L185 |
| 取消结算逻辑（置未结算 + settle.status=2） | `BillService.cancelSettle` |
| 账单明细字段与 `actual_amount/sign` | `V49` L115–161 |
| 收支方式四档使用范围 | `V59__pay_channel_scope.sql` |
| 单号序列已登记数据权限豁免 | `V49` L214 注释；`biz_verification_no_seq` |
| 列表规范（SmartTable/列宽/居中/列筛选/汇总） | `frontend/src/components/base/SmartTable.vue`；`billCenter/components/BillTable.vue` |
| 设计 token | `frontend/src/styles/variables.css` |
| 财务菜单与按钮权限 | `V2__init_sys_menu_seed.sql` L53–58；`V50__finance_verification_perms.sql` |
| 机构树与数据权限 | `V4__init_sys_dept.sql`；`DataScopeContext` |

### §9.3 本轮边界声明

- 未新增/修改任何 Java、Vue 业务代码；未执行任何 DDL/DML；未改数据库。
- V61 脚本已按家伟 2026-12-16 授权移入 `backend/src/main/resources/db/migration/` 并由 Flyway 启动执行；执行前后证据见 `V61-execution-record.md`。
- 确认后才把脚本移入 `backend/src/main/resources/db/migration/`（当前最大 V60，本脚本顺延为 V61）。
