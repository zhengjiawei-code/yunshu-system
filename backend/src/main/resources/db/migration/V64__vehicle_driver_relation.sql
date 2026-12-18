SET NAMES utf8mb4;

-- V64：车辆与司机档案建立 driver_id 关联，司机姓名/电话改为实时带出
-- 存储口径：sys_vehicle.driver_id = sys_driver.id 为唯一关联依据；
--           sys_vehicle.driver_name / driver_phone 按假删处理——不删列、不清数据、代码停止写入，
--           仅当 driver_id 为空（历史数据）时回退展示，避免旧值丢失。

ALTER TABLE `sys_vehicle`
  ADD COLUMN `driver_id` BIGINT UNSIGNED NULL DEFAULT NULL
    COMMENT '司机ID（sys_driver.id，V64 起为唯一关联依据）' AFTER `driver_phone`,
  ADD KEY `idx_driver_id` (`driver_id`);

-- 存量回填（可选，默认不执行，需单独确认）：
--   仅按「姓名完全相同 + 电话一致（或历史电话为空）」匹配，避免重名挂错人；
--   匹配不到的车辆保持 driver_id 为空，页面回退展示历史姓名/电话。
-- UPDATE `sys_vehicle` v
--   JOIN `sys_driver` d ON d.`deleted` = 0
--    AND d.`driver_name` = v.`driver_name`
--    AND (v.`driver_phone` IS NULL OR v.`driver_phone` = '' OR v.`driver_phone` = d.`driver_phone`)
--    SET v.`driver_id` = d.`id`, v.`update_time` = NOW()
--  WHERE v.`deleted` = 0 AND v.`driver_id` IS NULL AND v.`driver_name` IS NOT NULL;
-- 回填后自检：
-- SELECT id, plate_no, driver_name, driver_phone, driver_id FROM sys_vehicle WHERE deleted=0;

-- 回滚：
-- ALTER TABLE `sys_vehicle` DROP INDEX `idx_driver_id`, DROP COLUMN `driver_id`;
