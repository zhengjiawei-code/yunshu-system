-- 运单列表状态筛选性能索引（待启用）
--
-- 依赖前提：签收管理的 V55__signature_management.sql 必须先合并入 main。
-- 原因：V55 当前仍在工作区未提交，若提前把本脚本放进 db/migration，
--       Flyway 会先应用 V56；之后 V55 入库时会因版本 55 < 56 触发乱序校验失败。
-- 启用方式：V55 合并后，把本文件移动到 backend/src/main/resources/db/migration/ 并随该次提交入库。
--
-- 幂等：索引已存在时不执行任何变更，可安全重复执行。
-- 覆盖场景：运单列表「状态筛选 + 按开单时间倒序」，避免 20 万级数据回表过滤与超大 NOT IN。

SET @idx_exists := (
    SELECT COUNT(*)
    FROM information_schema.statistics
    WHERE table_schema = DATABASE()
      AND table_name = 'biz_waybill'
      AND index_name = 'idx_child_status_time'
);

SET @ddl := IF(@idx_exists = 0,
    'ALTER TABLE biz_waybill ADD INDEX idx_child_status_time (is_child, deleted, status, create_time, id)',
    'SELECT 1');

PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
