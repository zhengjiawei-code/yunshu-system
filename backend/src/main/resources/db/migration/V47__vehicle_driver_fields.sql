-- V47：补车辆司机信息字段（v1.2 约定继续使用 driver_name/driver_phone，但 V32 建表时未包含）
ALTER TABLE sys_vehicle
  ADD COLUMN driver_name VARCHAR(20) NULL COMMENT '司机姓名' AFTER remark,
  ADD COLUMN driver_phone VARCHAR(20) NULL COMMENT '司机电话' AFTER driver_name;
