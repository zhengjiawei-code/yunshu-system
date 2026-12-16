# V61 执行记录

> 执行时间：2026-12-16 12:05（Asia/Shanghai）　执行人：小助理　授权：家伟 2026-12-16 明确批准
> 脚本：[V61__finance_trade_tables.sql](../../backend/src/main/resources/db/migration/V61__finance_trade_tables.sql)
> 口径：Q13 不补历史流水；Q14 仅 1 条虚拟归集户、开户行/账号留空；Q15 对账净额为 0 不生成流水；Q4 不做多账户管理与调拨，保留 1 条归集户承载余额。

## 1. 执行前备份

| 项 | 内容 |
|---|---|
| 备份目录 | `/Users/apple/Desktop/君达文件/yunshu-system/backups/v61_20261216/` |
| 全库结构 | `schema_before_v61.sql`（164 KB，`mysqldump --no-data`，含全部表建表语句） |
| Flyway 历史 | `flyway_schema_history_before_v61.sql`（8.9 KB，含数据） |
| 执行前状态 | `flyway_schema_history` 共 60 条，最大 V60，`failed=0` |

## 2. 执行方式

- 将脚本移入 `backend/src/main/resources/db/migration/`，重新 `mvn -q -DskipTests package`。
- 后端由 LaunchAgent `yunshu-backend`（`~/Library/LaunchAgents/yunshu-backend.plist`，端口 8090，KeepAlive）守护；停止旧进程后由守护进程自动拉起新 jar，**Flyway 在 Spring Boot 启动时正常执行**。
- 未手工执行 DDL，未跳过 Flyway。

## 3. 执行结果

| 校验项 | 结果 |
|---|---|
| Flyway 版本 | 61 条记录，最大 **V61 finance trade tables**，`success=1` |
| 失败数 | `SUM(success=0) = 0` |
| 新表 | `biz_finance_trade`、`biz_finance_account` |
| 字段数 | 56 / 19（与方案 §5.2 / §5.3 一致） |
| 索引 | 16 个（不含 PRIMARY）：交易表 13（3 唯一 + 10 普通）、账户表 3（1 唯一 + 2 普通），名称与脚本一致 |
| 外键 | 0 条（按设计不建物理外键） |
| 字符集/排序 | 两表均 `utf8mb4` / `utf8mb4_0900_ai_ci` |
| 表注释 | 与脚本一致 |
| 初始化数据 | 1 条：`AC000001 / 公司归集户（虚拟）/ account_type=1 / dept_id=0 / bank_name=NULL / account_no=NULL / 期初=当前=0.00 / status=1` |

## 4. 与设计稿的差异（已获授权）

| 项 | 设计稿 | 实际执行 |
|---|---|---|
| 初始化账户 | 迁移不插数据，上线单独执行 SQL | **V61 内以 `INSERT ... WHERE NOT EXISTS` 幂等写入 1 条虚拟归集户**（家伟 2026-12-16 口径定稿；避免部署后无账户导致结算失败） |

## 5. 回滚

```sql
DROP TABLE IF EXISTS `biz_finance_trade`;
DROP TABLE IF EXISTS `biz_finance_account`;
```

仅在未产生流水或已导出流水的前提下回滚；Flyway 需同步删除 V61 历史记录或重建库（不建议）。

## 6. 遗留

- 后端代码尚未接入流水生成；在代码上线前，结算不会写入流水，账户余额保持 0。
- 前端页面尚未开发。
- 构建、提测、发布测试环境见开发计划。
