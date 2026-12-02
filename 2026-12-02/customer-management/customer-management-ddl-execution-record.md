# 客户管理 DDL 执行记录（V52 / V53）

- 执行时间：2026-12-02 21:13:42
- 数据库：`yunshu` @ localhost:3306，MySQL 8.0.46
- 执行方式：Flyway API（`Flyway.configure().migrate()`），未重启运行中的后端进程
- 结论：**执行成功，Flyway 版本 51 → 53**

## 1. 备份

目录：`backups/customer-management-20261202/`

| 文件 | 说明 |
|---|---|
| `before_v52_20261202_210950.sql` | `biz_customer`、`biz_waybill`、`sys_menu`、`sys_role_menu` 结构与数据 |
| `before_v52_20261202_210950_show_create.txt` | 迁移前 `SHOW CREATE TABLE`（含索引） |
| `precheck_20261202_211003.txt` | 第 0 节预检输出 |
| `postcheck_20261202_211352.txt` | 迁移后表/索引/菜单/数据量核验 |
| `after_v53_20261202_211410_show_create.txt` | 迁移后 `SHOW CREATE TABLE` |

## 2. 预检结果（执行前）

| 检查项 | 结果 |
|---|---|
| 客户名称同组织重复 | 0 条 |
| 客户电话全系统重复 | 0 条 |
| 空名称 / 空机构 | 0 条 |
| 客户总量 | **0 条** |
| 有电话客户 | 0 条 |

> `biz_customer` 当前为空，因此**没有存量重名/重电话清单**，也未合并、改名、删除任何客户数据。

## 3. 迁移执行

| 版本 | 描述 | 结果 |
|---|---|---|
| V52 | customer management | 成功 |
| V53 | customer menu perms | 成功 |
| V54 | drop customer name unique（2026-12-02 21:23 家伟修正） | 成功 |

Flyway 输出摘要：

```text
Current version of schema `yunshu`: 51
Migrating schema `yunshu` to version "52 - customer management"
Migrating schema `yunshu` to version "53 - customer menu perms"
Successfully applied 2 migrations to schema `yunshu`, now at version v53
Current version of schema `yunshu`: 53
Migrating schema `yunshu` to version "54 - drop customer name unique"
Successfully applied 1 migration to schema `yunshu`, now at version v54
```

仅有 MySQL 弃用告警（`TINYINT(1)` 显示宽度、`VALUES()` 函数），不影响执行。

### 3.1 V54 名称唯一约束取消（2026-12-02 21:23）

- 原因：家伟修正“同名不同电话是不同客户”，名称不得唯一。
- 备份：`before_v54_20261202_212313.sql`（biz_customer 结构与数据）。
- 变更：`DROP INDEX uk_customer_active_name`、`DROP COLUMN active_name_key`。
- 保留：`uk_customer_code`、`uk_customer_active_phone`。
- 数据影响：0 行客户数据改写。

## 4. 结构核验

新增表 6 张：

- `biz_customer_sender`
- `biz_customer_use_dept`
- `biz_customer_contract_file`
- `biz_salesperson`
- `biz_customer_salesperson`
- `biz_customer_no_seq`

`biz_customer` 新增索引：

| 索引 | 字段 | 唯一 |
|---|---|---|
| `uk_customer_code` | `customer_code` | 是 |
| `uk_customer_active_name` | `dept_id, active_name_key` | 是 |
| `uk_customer_active_phone` | `active_phone_key` | 是 |
| `idx_customer_company_name` | `company_name` | 否 |
| `idx_customer_use_scope` | `use_scope, status` | 否 |

`biz_waybill` 已新增：

- `salesperson_id`（`BIGINT UNSIGNED NULL`）
- `idx_salesperson(salesperson_id)`
- 原 `sales_id`、`sales_name` 保留未动

菜单/按钮已写入 14 条：

- `2002` 业务员管理（父级 `1010`）
- `3601-3608` 客户档案按钮
- `3611-3615` 业务员管理按钮

> 未自动写 `sys_role_menu`，需管理员在角色管理里按职责授权。

## 5. 数据影响

| 表 | 迁移前 | 迁移后 |
|---|---|---|
| `biz_customer` | 0 | 0 |
| `biz_waybill` | 47 | 47 |
| `biz_customer_sender` | 不存在 | 0 |
| `biz_customer_no_seq` | 不存在 | 0 |

- 未清理、未改写任何现有客户记录。
- 编码回填、历史发货人迁移实际影响 0 行（因为没有存量客户）。
- 运单仅新增列/索引，未改数据。

## 6. 运行状态

- 后端进程 `52112` 保持运行，未重启。
- `GET http://127.0.0.1:8090/v3/api-docs` 返回 `HTTP 200`。
- 新迁移文件已在：
  - `backend/src/main/resources/db/migration/V52__customer_management.sql`
  - `backend/src/main/resources/db/migration/V53__customer_menu_perms.sql`
- 下次后端重启时 Flyway 会校验并跳过已执行的 V52/V53。

## 7. 回滚

- 表结构回滚脚本见 DDL 稿第 10 节（仅评审用）。
- 数据回滚使用 `before_v52_20261202_210950.sql`。
- 注意：回滚会删除本次新增的 6 张表及 `biz_waybill.salesperson_id`，必须先确认无新业务数据依赖。

## 8. 开发前必须注意

`biz_customer.customer_code` 已是 `NOT NULL` 且无默认值。开发客户新增/自动建档时**必须先调用编码生成器**（`KH+yyyyMMdd+4位`，`biz_customer_no_seq` 原子自增），否则插入会直接失败。
