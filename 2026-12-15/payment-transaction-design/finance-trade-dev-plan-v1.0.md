# 收支交易明细 · 第一期开发计划 v1.0

> 对应方案：[README v1.1](README.md)　对应迁移：[V61__finance_trade_tables.sql](../../backend/src/main/resources/db/migration/V61__finance_trade_tables.sql)（已移入迁移目录）　影响清单：[V61-impact-list.md](V61-impact-list.md)
> 范围：第一期最小可用（列表 + 详情 + 生成 + 冲销 + 导出 + 单账户余额）。多账户、期初期末、对账中心、在线/账户支付、手工单据均不在本期。
> 前置条件：家伟确认方案与 V61 脚本；Q13（历史是否补流水）、Q14（初始账户信息）、Q15（净额为 0 是否出流水）有结论。

---

## §1 任务总览与顺序

```
阶段 0  设计定稿（本轮已完成）
   │
阶段 1  V61 建表 + 初始化账户（需确认）
   │
阶段 2  后端：实体/Mapper ──┬─ 账户余额服务 ── 生成服务 ── 接入结算/取消结算
   │                        └─ 查询/详情 API ── 导出 CSV
   │
阶段 3  前端：类型/API/字典 ──┬─ 列表页 ── 导出/权限/空态
   │                           └─ 详情抽屉（依赖详情 API 契约）
   │
阶段 4  联调验收（金额、幂等、冲销、余额、权限）
```

可并行项（前提是接口契约先定）：

- **B2 账户余额服务** 与 **B5 查询/详情 API** 可并行（都只依赖 B1 实体）。
- **F1 类型/API/字典** 可在 B5 契约确定后立即开始，不等后端实现完成。
- **F2 列表页** 与 **F3 详情抽屉** 可并行（两个组件互不依赖）。
- **B6 导出** 与 **F2 列表页** 可并行（共用同一套查询参数）。

---

## §2 阶段 1：数据库与初始化

| 任务 | 内容 | 验收标准 |
|---|---|---|
| D1 | 把 `V61__finance_trade_tables.sql` 移入 `backend/src/main/resources/db/migration/`，启动应用由 Flyway 执行 | Flyway 历史新增 V61；`biz_finance_trade`、`biz_finance_account` 存在；`SHOW CREATE TABLE` 与脚本一致 |
| D2 | V61 已幂等写入虚拟归集户（开户行/账号为空、期初 0），核对 `current_balance = opening_balance` | `biz_finance_account` 有且仅有 1 条 `account_type=1` 记录；余额为 0 |
| D3 | 代码登记 `biz_finance_account` 到 `DataScopeTables.EXEMPT_TABLES` | 普通机构账号能读到该账户；流水表不登记豁免、仍按 `dept_id` 过滤 |

> 风险提示：D1 一旦执行不可回退到「无流水」以外的状态；建议先在测试库跑一遍 V61 + 初始化 + 一张账单结算/取消结算全链路，再到生产。

---

## §3 阶段 2：后端

### §3.1 B1 实体 / Mapper / VO

| 项 | 内容 |
|---|---|
| 文件 | `modules/finance/entity/BizFinanceTrade.java`、`BizFinanceAccount.java`；`mapper/BizFinanceTradeMapper.java`、`BizFinanceAccountMapper.java`；`vo/FinanceTradeVO.java`、`FinanceTradeDetailVO.java`、`FinanceTradeSummaryVO.java` |
| 要点 | 字段与 V61 一致；`@TableName` 对应表；`deleted` 用 `@TableLogic`；Mapper 继承 `BaseMapper`，查询用 LambdaQueryWrapper + 现有分页插件；金额统一 `BigDecimal` |
| 验收 | `mvn -q compile` 通过；Mapper 能按 `settle_id`、`trade_no`、`dept_id + trade_time` 查出数据；单表 CRUD 单测通过 |

### §3.2 B2 账户余额服务

| 项 | 内容 |
|---|---|
| 文件 | `service/FinanceAccountService.java` |
| 能力 | ① 取默认归集户（`account_type=1 AND status=1 AND deleted=0`，多于 1 条报错）；② `lockAccount(id)` 用 `SELECT ... FOR UPDATE`；③ 按账单汇总差额一次 `UPDATE current_balance = current_balance + ?`；④ 回查余额，供流水写 `balance_before/after`；⑤ 余额重算校验方法（期初 + Σ流水，供测试/巡检用） |
| 关键约束 | **不逐行更新账户**；同一事务内只锁一次、只更新一次；金额方向与流水一致（支出为负） |
| 验收 | 并发 10 个线程同时结算不同账单，最终 `current_balance = 期初 + Σamount` 无偏差；单测覆盖正数、负数、零差额 |

### §3.3 B3 生成服务（核心）

| 项 | 内容 |
|---|---|
| 文件 | `service/FinanceTradeGenerateService.java` |
| 能力 | ① 按账单类型选粒度：`bill_type 1–3` 逐明细、`4–5` 整单净额；② 金额与方向计算（`sign` 规则、对账 `net_amount`、净额 0 不生成）；③ 取号 `RE/PY`（复用 `FinanceNoGenerator`）；④ 组装快照（账单、明细、收支方式、往来单位、机构、客户）；⑤ `idem_key` 与批量插入；⑥ 兜底校验 `Σamount == bill.net_amount` |
| 幂等 | 先按 `idem_key` 查重，命中直接返回；插入时捕获 `DuplicateKeyException` 并回查返回，不抛业务异常 |
| 金额规则 | 核销：`amount = sign==2 ? -actual : actual`；对账：`amount = net_amount`；`trade_type` 由符号决定，双写校验 |
| 验收 | 单测覆盖：现付运费（收入）、返款（支出）、含减项的「全部」Tab、对账净额正/负/零；批量插入 100 行成功；`Σamount = net_amount` 断言通过；重复调用不产生重复流水 |

### §3.4 B4 接入结算与取消结算

| 项 | 内容 |
|---|---|
| 文件 | `service/BillService.java`（在 `settle` / `cancelSettle` 内调用生成/冲销服务） |
| 结算时机 | 在写 `biz_verification_settle` 之后、`refreshBill` 之前调用生成；同一事务；失败整单回滚 |
| 冲销逻辑 | 按 `settle_id` 查正常流水 → 逐条置 `trade_status=3` + `reversed_by_id` → 生成等额反向退款流水（`trade_mode=2`、`reverse_of_id` 指向原流水、`idem_key` 的 mode 段不同）→ 账户余额累加反向金额 |
| 边界 | 核销撤销（未结算）不生成流水；已冲销流水不可再次冲销；`trade_status=1` 的待确认流水不参与冲销 |
| 验收 | 结算后流水行数 = 核销明细行数（对账 = 1）；取消结算后原流水全部为已冲销、退款流水等额反向、账户余额回到结算前；重复调用 `cancelSettle` 被现有状态校验拦截且不产生多余流水 |

### §3.5 B5 查询 / 详情 API

| 项 | 内容 |
|---|---|
| 文件 | `controller/FinanceTradeController.java`、`service/FinanceTradeQueryService.java` |
| 接口 | `GET /finance/trade/page`（分页 + 列筛选 + 排序 + summary）、`GET /finance/trade/{id}`（详情：交易 + 账单/结算/来源单据 + 费用行/对账区间）、`GET /finance/trade/export`（CSV） |
| 筛选参数 | 沿用现有 `f_<key>` 约定（区间 `min~max`、多选逗号），字段与 §4.4 一致；排序白名单校验，非法字段回落到默认排序 |
| 统计 | summary 返回 `totalCount / incomeAmount / expenseAmount / netAmount / refundAmount`；口径按 §4.5；另返回账户实时余额（不随筛选） |
| 权限 | `@PreAuthorize` 或现有权限校验方式；数据权限由 `dept_id` 自动过滤，不手写机构条件 |
| 验收 | 按结算编号、流水号、时间区间、收支类型、交易类型、状态均能筛出正确结果；排序切换正确；summary 与列表 SQL 合计一致；无权限账号看不到其他机构流水 |

### §3.6 B6 导出 CSV

| 项 | 内容 |
|---|---|
| 文件 | 复用 `BillService` 的导出范式与 `downloadCsv` 前端工具 |
| 要点 | 导出列 = 当前可见列（或固定全量列，二选一，建议固定全量）；金额带符号、日期格式化、UTF-8 BOM 防 Excel 乱码；导出同样受数据权限约束 |
| 验收 | 导出文件行数 = 命中总数（不分页）；金额与页面一致；Excel 打开中文不乱码；无权限账号无法导出 |

### §3.7 B7 菜单与权限

| 项 | 内容 |
|---|---|
| 菜单 | 新增 `2307`，父级 `1013`，名称「收支交易明细」，`/finance/trade`，组件 `finance/tradeDetail/index`，排序 70 |
| 按钮 | `3515 finance:trade:list`、`3516 finance:trade:export` |
| 验收 | 管理员分配后菜单可见；未授权账号看不到菜单/导出按钮；后端接口同样拦截 |

### §3.8 B8 后端自测

- 单测：金额规则、粒度选择、幂等、冲销、余额并发。
- 集成：测试库跑「结算 → 查流水 → 取消结算 → 查冲销 → 重结 → 再查」完整链路。
- 数据校验 SQL：`SELECT SUM(amount) FROM biz_finance_trade WHERE settle_id=?` 与账单金额比对。

---

## §4 阶段 3：前端

### §4.1 F1 类型 / API / 字典

| 项 | 内容 |
|---|---|
| 文件 | `types/finance.ts`（`FinanceTradeRecord`、`FinanceTradeDetail`、`FinanceTradeSummary`）、`api/finance.ts`（`getTradePage / getTradeDetail / exportTrades`）、`utils/financeDict.ts`（`TRADE_TYPE_TEXT`、`TRADE_MODE_TEXT`、`TRADE_STATUS_TEXT`、`CHANNEL_SCENE_TEXT`） |
| 要点 | 交易类型复用 `BILL_TYPE_TEXT`；业务类型复用 `BUSINESS_TEXT`；状态/模式新增字典；对账净额流水的 `fee_name` 兜底「往来对账净额」 |
| 验收 | `npm run build` 通过；字典文案与后端枚举一一对应，无硬编码中文散落在组件里 |

### §4.2 F2 列表页

| 项 | 内容 |
|---|---|
| 文件 | `views/finance/tradeDetail/index.vue`、`components/TradeTable.vue` |
| 结构 | 页头（标题+只读说明）→ 6 张统计卡 → 工具条（筛选/重置/导出/列设置/分页）→ `SmartTable` → 汇总行 |
| 列 | 按 README §4.3：默认 15 列，可选 6 列；定宽列用 `width`，文本列 `minWidth + flex`（交易单号 flex 1、往来单位 flex 1、摘要 flex 2 + maxWidth 320）；列名居中不换行；严禁合并列 |
| 交互 | 表头筛选复用 `ColumnFilter`；排序 `sortable="custom"`；列设置持久化 `finance:trade:list`；金额右对齐 + 等宽；状态徽标用 token |
| 验收 | 1920 与 1440 宽度下无横向错位；统计卡随筛选联动、余额卡不联动；分页 20/50/100 正确；列显隐/顺序/宽度刷新后保留；空态与加载态正常 |

### §4.3 F3 详情抽屉

| 项 | 内容 |
|---|---|
| 文件 | `components/TradeDetailDrawer.vue` |
| 结构 | 宽 1200px；头部概要（流水号 + 标签 + 金额大字 + 时间 + 往来单位）；三页签：交易信息 / 关联业务单据 / 操作日志 |
| 交易信息 | 五组 info-grid：流水、分类、金额、收付、关系（字段见 README §4.7） |
| 关联单据 | 核销流水展示「来源单据 → 核销账单 → 结算单 → 流水」时间线；对账净额流水展示「对账账单 → 结算单 → 流水」；退款流水展示「原交易 → 退款交易」；账单号可跳 `/finance/bill-center?billNo=` |
| 操作日志 | 生成、冲销/退款记录；无记录时展示占位说明 |
| 验收 | 三种粒度（核销/对账/退款）各打开一次，字段无空缺错位；深链能带出正确账单；抽屉关闭后列表状态不丢 |

### §4.4 F4 交互与视觉收口

- 列居中、不换行、无合并列；颜色只引用 `--color-*` token。
- 金额正负颜色、退款灰色描边、状态徽标四态与账单中心一致。
- 导出中 loading、失败提示、无数据提示。
- 权限：无 `finance:trade:export` 不渲染导出按钮。

---

## §5 阶段 4：联调验收清单

| # | 场景 | 预期 |
|---|---|---|
| 1 | 核销账单结算 | 流水行数 = 明细行数，Σ金额 = 账单金额，账户余额增加 |
| 2 | 对账账单结算 | 只生成 1 条净额流水，金额 = `net_amount`，交易单号 = 账单号 |
| 3 | 对账净额为 0 | 不生成流水，账单可正常结算 |
| 4 | 取消结算 | 原流水置已冲销；生成等额退款；余额回退到结算前；统计净流水归零 |
| 5 | 取消后重结 | 新结算单号生成新流水；旧流水保留为已冲销 |
| 6 | 重复点击结算/重复冲销 | 幂等，无重复流水，无余额偏差 |
| 7 | 数据权限 | 网点账号仅见本机构（及下级）流水；费用归属为其他机构的流水仍按结算发起机构可见 |
| 8 | 统计卡 | 笔数、收入、支出、净额、退款与列表合计一致；余额卡与账户表一致 |
| 9 | 导出 | 行数 = 总数，金额/日期与页面一致，Excel 中文正常 |
| 10 | 历史数据 | 上线前账单不产生流水，页面无脏数据；期初余额与财务账一致 |

---

## §6 二期扩展点（不在本期，仅登记）

| 扩展 | 承接方式 | 需要新增/改动 |
|---|---|---|
| 多账户管理与调拨 | `biz_finance_account` 加数据 + 账户管理页 | 新增调拨流水类型（`trade_mode` 扩展或独立表）、账户权限 |
| 网点预存户（充值/扣款） | 账户 `account_type=3` | 充值单/扣款单来源、账户支付接入 |
| 期初期末结转 | 现有 `opening_balance/current_balance/period` | 期末快照表、余额巡检任务 |
| 往来对账中心 | 现有 `counterparty_*` + `bill_id` | 对账页面、账龄、差异处理 |
| 在线支付 / 账户支付 | `channel_scene=2/3` + `third_trade_no` + `trade_status=1` | 通道对接、回调幂等、待确认转已确认 |
| 手工单据 | 账单 `bill_type=3` | 手工单据录入页 + 审核流 |
| 交易动作日志 / 审批 | `biz_finance_trade_oplog`（二期建表） | 冲销审批、操作留痕 |
| 对账文件（银行/通道） | 不落表 | 文件导入、自动勾对、差异池 |

---

## §7 工时与人员建议（不含等待确认时间）

| 阶段 | 内容 | 建议投入 |
|---|---|---|
| 阶段 1 | V61 + 初始化 + 验证 | 后端 0.5 人日 + 财务配合 |
| 阶段 2 | B1–B8 | 后端 4–5 人日（生成与冲销占一半） |
| 阶段 3 | F1–F4 | 前端 3–4 人日 |
| 阶段 4 | 联调验收 | 前后端各 1 人日 |

> 工时只作排期参考，实际以联调问题量为准；不包含家伟确认与财务提供账户信息的时间。
