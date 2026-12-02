# 开单打印 DDL 清单（待确认，未执行）

> 日期：2026-12-02
> 目标库：`yunshu`（MySQL 8）
> 草案：`V48__waybill_print.sql.draft`（同目录，未放入 `db/migration`，不会自动执行）
> 设计：`waybill-print-design-v1.4.md`

## 1. 变更范围

| # | 对象 | 类型 | 说明 |
|---|---|---|---|
| 1 | `sys_print_config` | 新建表 | 全局打印配置，固定单行 id=1 |
| 2 | `sys_print_template` | 新建表 | 小票模版，GLOBAL / PERSONAL 双 scope |
| 3 | `sys_print_machine_config` | 新建表 | 按电脑保存的打印机绑定，机器识别后端自动 |
| 4 | `sys_print_reprint_log` | 新建表 | 补打留痕，一票一类型一行 |
| 5 | `sys_menu` | 新增 8 行 | 1110 菜单 + 3427/3428/3429 + 3430/3431 + 3432/3433 |
| 6 | `sys_role_menu` | 新增若干行 | 已有 1202 的角色授打印机设置/补打；已有 1108 的角色授打印配置 |

**不 ALTER 任何存量业务表，不 UPDATE/DELETE 存量业务数据。**

## 2. 影响行数

| 对象 | 预计行数 | 说明 |
|---|---:|---|
| `sys_print_config` | 1 | 种子单行 |
| `sys_print_template` | 2 | 全局默认 + 全局简约 |
| `sys_print_machine_config` | 0 | 首次访问时自动建档 |
| `sys_print_reprint_log` | 0 | 首次补打时写入 |
| `sys_menu` | 8 | 显式 ID，`ON DUPLICATE KEY UPDATE` 可重复执行 |
| `sys_role_menu` | 角色数 × 5 + 角色数 × 2 | 按现有授权回填，预计 ≤ 20 行 |

存量表行的**修改**：0 行；`sys_menu` 若现场已占用 1110/3427-3433，会被本脚本覆盖，需先跑第 5 节预检。

## 3. 风险

| 风险 | 等级 | 处理 |
|---|---|---|
| 菜单 ID 1110/3427-3433 被现场手工菜单占用 | 中 | 已预检：1110、3427-3433 均空闲（原 3417-3421 已被转出/车辆占用，已改用新 ID） |
| 角色授权回填把打印权限授给了不该有的角色 | 中 | 仅回填「已有 1202 开单揽收」或「已有 1108 系统配置」的角色；admin 直通 |
| `sys_print_template` 同 scope 下默认不唯一 | 低 | 服务层事务内保证唯一，DB 只建普通索引 |
| 新表未加入数据权限豁免，导致查询被追加 `1=0` | 低 | 代码同步把 4 表加入 `DataScopeTables.EXEMPT_TABLES` |
| 首次访问并发建机器记录 | 低 | `machine_key` 唯一键 + 指纹索引，服务层捕获重复后重查 |

## 4. 回滚

```sql
-- 1) 授权与菜单
DELETE FROM sys_role_menu WHERE menu_id IN (1110,3427,3428,3429,3430,3431,3432,3433);
DELETE FROM sys_menu WHERE id IN (1110,3427,3428,3429,3430,3431,3432,3433);

-- 2) 新表（按依赖顺序；确认无需保留留痕时执行）
DROP TABLE IF EXISTS sys_print_reprint_log;
DROP TABLE IF EXISTS sys_print_machine_config;
DROP TABLE IF EXISTS sys_print_template;
DROP TABLE IF EXISTS sys_print_config;
```

> 回滚会丢失已产生的打印机绑定和补打留痕；如需保留，只回滚菜单/权限，保留表。

## 5. 执行前预检（只读）

```sql
-- 5.1 菜单 ID 是否被占用
SELECT id, menu_name, menu_type, perms
FROM sys_menu
WHERE id IN (1110,3427,3428,3429,3430,3431,3432,3433);

-- 5.2 权限码是否已存在
SELECT id, menu_name, perms
FROM sys_menu
WHERE perms IN ('print:setting:view','print:setting:edit','print:setting:manage-others',
                'system:config:print:view','system:config:print:edit',
                'operation:waybill:reprint-label','operation:waybill:reprint-receipt')
  AND deleted = 0;

-- 5.3 回填影响面
SELECT r.id, r.role_name, r.role_code
FROM sys_role r
WHERE r.deleted = 0
  AND EXISTS (SELECT 1 FROM sys_role_menu rm WHERE rm.role_id = r.id AND rm.menu_id = 1202);

SELECT r.id, r.role_name, r.role_code
FROM sys_role r
WHERE r.deleted = 0
  AND EXISTS (SELECT 1 FROM sys_role_menu rm WHERE rm.role_id = r.id AND rm.menu_id = 1108);

-- 5.4 表是否已存在
SELECT table_name FROM information_schema.tables
WHERE table_schema = DATABASE()
  AND table_name IN ('sys_print_config','sys_print_template',
                     'sys_print_machine_config','sys_print_reprint_log');
```

## 6. 执行与备份

1. 执行前备份：`mysqldump` 备份 `sys_menu`、`sys_role_menu`，以及 4 张新表（若已存在）。
2. 需要提供 `YUNSHU_DB_PASSWORD`（当前环境未注入，预检/备份/实测都需要）。
3. 把草案移入 `backend/src/main/resources/db/migration/V48__waybill_print.sql`。
4. 启动后端触发 Flyway；确认 `flyway_schema_history` 出现 V48 且 `success=1`。
5. 抽查 8 条菜单、2 条全局模版、1 条全局配置。

## 7. 执行记录（2026-12-02）

- 预检：1110、3427-3433 空闲；原计划 3417-3421 已被转出/车辆菜单占用，已改用 3427-3433。
- 备份：`/tmp/yunshu-print-ddl-backup-20261202-133543.sql`（25K，含 `sys_menu`、`sys_role_menu`）。
- 执行：后端启动触发 Flyway，`V48` 成功，`flyway_schema_history` 记录 `success=1`。
- 实际影响：4 张新表；`sys_print_config` 1 行；`sys_print_template` 2 行；`sys_menu` 8 行；`sys_role_menu` 7 行。
- 测试数据已清理：测试指纹机器配置 1 条、补打留痕 2 条、接口测试模版 1 条。
- 回滚仍按第 4 节执行；需要保留留痕时只回滚菜单/权限。
