-- Risk Analytics MVP - 种子数据
-- 默认测试账号: tester / Risk@123456 (BCrypt)
SET NAMES utf8mb4;

USE risk_mvp;

INSERT IGNORE INTO sys_user (username, password_hash, real_name, role_code, data_scope, status)
VALUES (
  'tester',
  '$2a$10$rMd43/dh3kkmo7iUXv4GjOJAOO0yRy46AFZS1m2YnIKAbyA03SHFW',
  '测试用户',
  'USER',
  'ALL',
  1
);

INSERT IGNORE INTO sys_config (config_key, config_value, description)
VALUES
  ('platform_date', '2026-12-31', '系统平台日 (yyyy-MM-dd)'),
  ('default_date_range_days', '90', '默认日期区间天数');
