-- ============================================================================
-- V44 运单级直达成本上线：派送费/派送其他费/外转费/外转送货费
-- 家伟 2026-12-01 拍板：
--   1) 四项全部接入统一费用台账 biz_waybill_fee（row_type=1、fee_level=1、成本、参与毛利减项）
--   2) 车次成本合计与毛利公式均计入，只归属运单最后一段配载
--   3) 删除规范：假删 deleted=1 保留审计，所有取值核算只读 deleted=0
-- 变更内容：
--   1) 启用 FEE0022/FEE0026/FEE0023/FEE0027 并修正 source_field，避免命中车次费用录入白名单
--   2) 已保存的毛利公式（sys_config.gross.formula）追加四项成本减项，幂等
-- 执行前：备份 biz_waybill_fee / sys_fee_type / sys_config
-- 回滚：
--   UPDATE sys_fee_type SET enabled=0,
--     source_field=CASE fee_code WHEN 'FEE0022' THEN 'biz_trip.total_delivery_fee'
--                                WHEN 'FEE0026' THEN 'biz_trip.total_delivery_other_fee'
--                                WHEN 'FEE0023' THEN 'biz_trip.total_transfer_fee'
--                                WHEN 'FEE0027' THEN 'biz_trip.total_transfer_delivery_fee' END
--   WHERE fee_code IN ('FEE0022','FEE0026','FEE0023','FEE0027');
--   毛利公式需从备份恢复 sys_config。
-- 风险：
--   - 仅 DML，不改表结构；四项均为系统内置成本项
--   - 毛利公式仅在已保存配置时追加，未保存时默认公式按启用项自动生成
-- ============================================================================
SET NAMES utf8mb4;

-- ----------------------------------------------------------------------------
-- 1) 启用四项并修正取数来源
--    派送两项取数来源指向派送明细；外转两项以费用台账为唯一来源（外转模块负责写入）
-- ----------------------------------------------------------------------------
UPDATE `sys_fee_type`
SET `enabled` = 1,
    `fee_category` = 2,
    `profit_enabled` = 1,
    `profit_direction` = 2,
    `source_field` = 'biz_dispatch_item.dispatch_fee',
    `sort_order` = 20,
    `remark` = '派送页录入，落派送明细快照并同步费用台账 FEE0022，按运单最后一段配载参与毛利'
WHERE `fee_code` = 'FEE0022';

UPDATE `sys_fee_type`
SET `enabled` = 1,
    `fee_category` = 2,
    `profit_enabled` = 1,
    `profit_direction` = 2,
    `source_field` = 'biz_dispatch_item.dispatch_other_fee',
    `sort_order` = 21,
    `remark` = '派送页录入，落派送明细快照并同步费用台账 FEE0026，按运单最后一段配载参与毛利'
WHERE `fee_code` = 'FEE0026';

UPDATE `sys_fee_type`
SET `enabled` = 1,
    `fee_category` = 2,
    `profit_enabled` = 1,
    `profit_direction` = 2,
    `source_field` = 'biz_waybill_fee.FEE0023',
    `sort_order` = 22,
    `remark` = '运单级外转费，由外转模块写入费用台账 FEE0023，按运单最后一段配载参与毛利'
WHERE `fee_code` = 'FEE0023';

UPDATE `sys_fee_type`
SET `enabled` = 1,
    `fee_category` = 2,
    `profit_enabled` = 1,
    `profit_direction` = 2,
    `source_field` = 'biz_waybill_fee.FEE0027',
    `sort_order` = 23,
    `remark` = '运单级外转送货费，由外转模块写入费用台账 FEE0027，按运单最后一段配载参与毛利'
WHERE `fee_code` = 'FEE0027';

-- ----------------------------------------------------------------------------
-- 2) 已保存的毛利公式追加四项成本减项（未保存则默认公式按启用项自动包含）
--    幂等：JSON_SEARCH 命中则跳过
-- ----------------------------------------------------------------------------
UPDATE `sys_config`
SET `config_value` = CAST(JSON_ARRAY_APPEND(CAST(`config_value` AS JSON), '$.items',
        CAST('{"feeCode":"FEE0022","name":"派送费","side":"sub"}' AS JSON)) AS CHAR)
WHERE `config_key` = 'gross.formula'
  AND JSON_SEARCH(CAST(`config_value` AS JSON), 'one', 'FEE0022', NULL, '$.items[*].feeCode') IS NULL;

UPDATE `sys_config`
SET `config_value` = CAST(JSON_ARRAY_APPEND(CAST(`config_value` AS JSON), '$.items',
        CAST('{"feeCode":"FEE0026","name":"派送其他费","side":"sub"}' AS JSON)) AS CHAR)
WHERE `config_key` = 'gross.formula'
  AND JSON_SEARCH(CAST(`config_value` AS JSON), 'one', 'FEE0026', NULL, '$.items[*].feeCode') IS NULL;

UPDATE `sys_config`
SET `config_value` = CAST(JSON_ARRAY_APPEND(CAST(`config_value` AS JSON), '$.items',
        CAST('{"feeCode":"FEE0023","name":"外转费","side":"sub"}' AS JSON)) AS CHAR)
WHERE `config_key` = 'gross.formula'
  AND JSON_SEARCH(CAST(`config_value` AS JSON), 'one', 'FEE0023', NULL, '$.items[*].feeCode') IS NULL;

UPDATE `sys_config`
SET `config_value` = CAST(JSON_ARRAY_APPEND(CAST(`config_value` AS JSON), '$.items',
        CAST('{"feeCode":"FEE0027","name":"外转送货费","side":"sub"}' AS JSON)) AS CHAR)
WHERE `config_key` = 'gross.formula'
  AND JSON_SEARCH(CAST(`config_value` AS JSON), 'one', 'FEE0027', NULL, '$.items[*].feeCode') IS NULL;
