# V61 迁移影响清单

> 对应脚本：[V61__finance_trade_tables.sql](../../backend/src/main/resources/db/migration/V61__finance_trade_tables.sql)（已移入迁移目录）　对应方案：[README v1.1](README.md)
> 状态：**草案，未执行**。本轮不执行 DDL/DML，确认后才把脚本移入 `backend/src/main/resources/db/migration/`。

## 1. 变更总览

| 项 | 数量 | 明细 |
|---|---|---|
| 新建表 | 2 | `biz_finance_trade`、`biz_finance_account` |
| 修改存量表 | 0 | 运单、车次、账单、账单明细、结算记录、收支方式均不改结构 |
| 存量数据回填 | 1 条初始化数据 | 仅写入 1 条虚拟归集户（`AC000001`）；历史账单不补流水（Q13） |
| 序列变更 | 0 | 复用 `biz_verification_no_seq`，新增前缀 `RE` / `PY`，不改表结构 |
| 新增索引 | 16 | `biz_finance_trade` 3 唯一 + 10 普通；`biz_finance_account` 1 唯一 + 2 普通 |
| 代码侧配套 | 3 处 | 菜单/权限（2307 + 3515/3516）、`DataScopeTables` 加 `biz_finance_account`、`FinanceNoGenerator` 复用 |

## 2. 新建表与预计行数

| 表 | 初始行数 | 增长来源 | 量级估算（示例口径，需按实际业务校准） |
|---|---|---|---|
| `biz_finance_trade` | 0 | ① 核销账单结算：每张账单明细 1 行；② 对账账单结算：每张账单 1 行；③ 取消结算：再生成等量退款行；④ 未来在线/账户支付 | 假设日均结算 300 张账单、平均 2.5 条明细 → 约 750 行/日；加对账约 20 行/日 → 约 28 万行/年；单行约 600–800 字节，年增约 200–250 MB（含索引） |
| `biz_finance_account` | 0（初始化后 1） | V61 幂等写入 1 条虚拟归集户，首期不新增 | 1 行 |

> 量级估算只用于判断索引与分页是否够用：28 万行/年属于小表，InnoDB 单表 + 现有分页完全够；不需要分区、不需要分库。

## 3. 涉及现有表（只读 / 同事务写）

| 现有表 | 关系 | V61 影响 |
|---|---|---|
| `biz_verification_bill` | 生成时读取 `dept_id/bill_type/business_type/net_amount/counterparty_*/pay_channel_*/settle_*` | 不改结构、不新增列；`settle` 事务内多一次读 |
| `biz_verification_item` | 核销账单按行生成，读取 `dept_id/source_*/fee_*/sign/actual_amount` | 不改结构；`settle` 事务内多一次批量读 |
| `biz_verification_settle` | 流水通过 `settle_id` 关联 | 不改结构；流水生成与它同事务 |
| `biz_verification_oplog` | 冲销原因复用现有「取消结算」日志 | 不改结构 |
| `sys_pay_channel` | 流水存 `pay_channel_id` + 类型/名称/账号快照 | 不改结构；不复制使用范围逻辑 |
| `sys_dept` | `dept_id`（结算发起）/ `biz_dept_id`（费用归属） | 不改结构 |
| `biz_verification_no_seq` | 取 `RE` / `PY` 日流水 | 不改结构；`prefix VARCHAR(8)`、`current_val INT UNSIGNED` 均够用 |

**对现有事务的影响**：`BillService.settle` / `cancelSettle` 会在原事务内新增「读明细 + 取号 + 锁账户 + 批量插流水」。建议实现为：

1. 账户余额只 `SELECT ... FOR UPDATE` 一次、`UPDATE` 一次（按账单汇总差额），不逐行更新；
2. 流水用批量 insert（单账单明细上限 `MAX_BATCH=100`，最多 100 行）；
3. 任何一行失败整单回滚，与现有「整单原子」一致。

## 4. DDL 风险点与处置

| # | 风险点 | 说明 | 处置 |
|---|---|---|---|
| 1 | 事务时长 | 结算事务从「3 写」变成「3 写 + N 插入 + 1 账户更新」 | 批量插入 + 账户单次更新；单账单上限 100 行，实测应 < 100ms |
| 2 | 唯一键冲突 | 重复点击结算、支付回调重试可能重复插入 | `uk_trade_idem(idem_key)` 兜底；Service 捕获 `DuplicateKeyException` 返回既有记录，不报错 |
| 3 | `bill_item_id=NULL` 破坏唯一性 | MySQL 唯一索引允许多个 NULL，对账净额流水会失去幂等 | 对账净额固定写 `0`（`NOT NULL DEFAULT 0`），不用 NULL |
| 4 | 账户表被数据权限误拦 | `DataScopeSqlHandler` 按 `dept_id` 过滤所有非豁免表，总部账户 `dept_id=0` 在「本机构/本机构及下级」档位下查不到 | 把 `biz_finance_account` 加入 `DataScopeTables.EXEMPT_TABLES`，可见性由 Service 控制（首期只读默认归集户） |
| 5 | 流水表被误删 | 台账语义要求只增 | 不提供删除 API；`deleted` 仅为框架兼容，Service 禁止置 1；回滚只能整表删除（需先导出） |
| 6 | 字符集/排序规则 | 与 V49/V59 不一致会导致 JOIN 排序报错 | 统一 `utf8mb4 / utf8mb4_0900_ai_ci` |
| 7 | 时间字段默认值 | MySQL 8 支持 `DATETIME DEFAULT CURRENT_TIMESTAMP` / `ON UPDATE` | 与 V49 完全一致，无兼容问题 |
| 8 | 物理外键 | 与现有风格不一致，且会阻塞账单撤销/删除 | 不建外键，靠索引 + 逻辑关联 |
| 9 | 金额精度 | 浮点会造成对账尾差 | 金额 `DECIMAL(14,2)`，余额 `DECIMAL(16,2)`，禁止 float/double |
| 10 | 索引过多影响写入 | 流水表 13 个索引，写入放大约 2–3 倍 | 当前写入量（日均 < 1 千行）无压力；后续若接在线支付高频写入，再评估合并 `idx_trade_time` |
| 11 | Flyway 半执行 | 手工执行过一半再跑 Flyway 会版本冲突 | 脚本用 `CREATE TABLE IF NOT EXISTS` 降低风险；仍建议只在目标环境由 Flyway 执行，不手工跑 |
| 12 | 初始账户期初 | 期初填错会导致后续余额全部偏移 | V61 已幂等写入虚拟归集户（期初 0）；生产上线前如账户有实际余额，需按财务账调整 `opening_balance/current_balance` 后再启用结算 |

## 5. 上线顺序

1. 家伟确认本方案 + V61 脚本 → 脚本移入 `db/migration`（已完成）。
2. 备份 `biz_verification_no_seq` 与财务相关表（已完成，见 `backups/v61_20261216/`）。
3. 执行 Flyway（应用启动自动）→ 验证 2 张表存在、索引正确（已完成，见 [V61-execution-record.md](V61-execution-record.md)）。
4. 核对虚拟归集户 `current_balance = opening_balance = 0`（已完成）。
5. 灰度一张测试账单：结算 → 查流水 → 取消结算 → 查冲销与退款 → 核对余额回退。
6. 放开菜单 `2307` 与按钮权限 `3515/3516` 给财务角色。

## 6. 回滚

```sql
DROP TABLE IF EXISTS `biz_finance_trade`;
DROP TABLE IF EXISTS `biz_finance_account`;
```

- 仅在**未产生业务流水**或已导出流水的前提下回滚。
- 若已产生流水：先导出 CSV 留档，再删表；账户余额随之丢失，需以财务账为准重新初始化。
- 代码侧回滚：撤掉 `settle/cancelSettle` 中的流水生成调用与菜单权限即可，存量账单/结算数据不受影响。
