-- Risk Analytics MVP - Phase 4B Task 1
-- 用户数据范围/启用状态幂等扩列、用户组合授权表与审计日志表（仅结构）
-- 幂等脚本：可重复执行（幂等键：INFORMATION_SCHEMA 守卫 + CREATE TABLE IF NOT EXISTS + ON DUPLICATE KEY UPDATE）
SET NAMES utf8mb4;

USE risk_mvp;

-- ============================================================
-- 1. sys_user 幂等补齐 data_scope / enabled / updated_at
-- ============================================================
SET @has_data_scope := (
  SELECT COUNT(*)
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'sys_user'
    AND COLUMN_NAME = 'data_scope'
);
SET @ddl_data_scope := IF(
  @has_data_scope = 0,
  'ALTER TABLE sys_user ADD COLUMN data_scope VARCHAR(16) NOT NULL DEFAULT ''ASSIGNED'' COMMENT ''数据范围: ALL/ASSIGNED'' AFTER role_code',
  'ALTER TABLE sys_user MODIFY COLUMN data_scope VARCHAR(16) NOT NULL DEFAULT ''ASSIGNED'' COMMENT ''数据范围: ALL/ASSIGNED'''
);
PREPARE stmt_data_scope FROM @ddl_data_scope;
EXECUTE stmt_data_scope;
DEALLOCATE PREPARE stmt_data_scope;

SET @has_enabled := (
  SELECT COUNT(*)
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'sys_user'
    AND COLUMN_NAME = 'enabled'
);
SET @ddl_enabled := IF(
  @has_enabled = 0,
  'ALTER TABLE sys_user ADD COLUMN enabled TINYINT(1) NOT NULL DEFAULT 1 COMMENT ''状态: 1启用 0停用'' AFTER status',
  'ALTER TABLE sys_user MODIFY COLUMN enabled TINYINT(1) NOT NULL DEFAULT 1 COMMENT ''状态: 1启用 0停用'''
);
PREPARE stmt_enabled FROM @ddl_enabled;
EXECUTE stmt_enabled;
DEALLOCATE PREPARE stmt_enabled;

-- 首次新增 enabled 列时从旧 status 列回填
SET @backfill_enabled := IF(
  @has_enabled = 0,
  'UPDATE sys_user SET enabled = CASE WHEN status = 0 THEN 0 ELSE 1 END',
  'SELECT 1'
);
PREPARE stmt_backfill_enabled FROM @backfill_enabled;
EXECUTE stmt_backfill_enabled;
DEALLOCATE PREPARE stmt_backfill_enabled;

SET @has_updated_at := (
  SELECT COUNT(*)
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'sys_user'
    AND COLUMN_NAME = 'updated_at'
);
SET @ddl_updated_at := IF(
  @has_updated_at = 0,
  'ALTER TABLE sys_user ADD COLUMN updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT ''更新时间''',
  'SELECT 1'
);
PREPARE stmt_updated_at FROM @ddl_updated_at;
EXECUTE stmt_updated_at;
DEALLOCATE PREPARE stmt_updated_at;

-- 历史 CUSTOM 枚举迁移为 ASSIGNED
UPDATE sys_user SET data_scope = 'ASSIGNED' WHERE data_scope = 'CUSTOM' OR data_scope IS NULL OR data_scope = '';

-- 种子账号数据范围兜底（密码均为 Risk@123456）
INSERT INTO sys_user (username, password_hash, real_name, role_code, data_scope, status, enabled)
VALUES (
  'tester',
  '$2a$10$rMd43/dh3kkmo7iUXv4GjOJAOO0yRy46AFZS1m2YnIKAbyA03SHFW',
  '测试用户',
  'ADMIN',
  'ALL',
  1,
  1
)
ON DUPLICATE KEY UPDATE role_code = 'ADMIN', data_scope = 'ALL', status = 1, enabled = 1;

INSERT INTO sys_user (username, password_hash, real_name, role_code, data_scope, status, enabled)
VALUES (
  'analyst',
  '$2a$10$rMd43/dh3kkmo7iUXv4GjOJAOO0yRy46AFZS1m2YnIKAbyA03SHFW',
  '分析用户',
  'USER',
  'ASSIGNED',
  1,
  1
)
ON DUPLICATE KEY UPDATE role_code = 'USER', data_scope = 'ASSIGNED', status = 1, enabled = 1;

-- ============================================================
-- 2. sys_user_portfolio 幂等建表与唯一索引守卫
-- ============================================================
CREATE TABLE IF NOT EXISTS sys_user_portfolio (
  id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
  user_id BIGINT NOT NULL COMMENT '用户ID',
  port_id VARCHAR(64) NOT NULL COMMENT '组合ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_user_port (user_id, port_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户组合授权';

SET @has_user_port_uk := (
  SELECT COUNT(*)
  FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'sys_user_portfolio'
    AND INDEX_NAME = 'uk_user_port'
    AND NON_UNIQUE = 0
);
SET @ddl_user_port_uk := IF(
  @has_user_port_uk = 0,
  'ALTER TABLE sys_user_portfolio ADD UNIQUE KEY uk_user_port (user_id, port_id)',
  'SELECT 1'
);
PREPARE stmt_user_port_uk FROM @ddl_user_port_uk;
EXECUTE stmt_user_port_uk;
DEALLOCATE PREPARE stmt_user_port_uk;

-- ============================================================
-- 3. sys_audit_log 幂等建表（Task 2 只读审计落库使用）
-- ============================================================
CREATE TABLE IF NOT EXISTS sys_audit_log (
  id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
  username VARCHAR(64) DEFAULT NULL COMMENT '操作人账号',
  category VARCHAR(32) NOT NULL COMMENT '动作分类: AUTH/ADMIN_WRITE/EXPORT/QUERY',
  action VARCHAR(128) NOT NULL DEFAULT '' COMMENT '动作名称',
  params_summary VARCHAR(512) DEFAULT NULL COMMENT '脱敏参数摘要',
  duration_ms BIGINT NOT NULL DEFAULT 0 COMMENT '耗时(毫秒)',
  is_slow TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否慢操作(>=3000ms)',
  status VARCHAR(16) NOT NULL DEFAULT 'SUCCESS' COMMENT '执行状态: SUCCESS/FAILED',
  error_summary VARCHAR(512) DEFAULT NULL COMMENT '错误摘要',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (id),
  KEY idx_audit_created_at (created_at),
  KEY idx_audit_username (username),
  KEY idx_audit_category (category),
  KEY idx_audit_is_slow (is_slow),
  KEY idx_audit_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='操作审计日志';
