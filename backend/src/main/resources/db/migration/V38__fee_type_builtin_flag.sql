-- 费用类型新增“系统内置”标识：1=系统内置，0=自定义
ALTER TABLE `sys_fee_type`
  ADD COLUMN `is_builtin` TINYINT(1) NOT NULL DEFAULT 0
  COMMENT '是否系统内置：1=内置（不可启停/删除），0=自定义'
  AFTER `profit_direction`;
