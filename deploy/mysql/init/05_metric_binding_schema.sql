-- Risk Analytics MVP - Phase 3B Task 1: meta_metric 物理绑定列幂等扩展与存量回填
SET NAMES utf8mb4;

USE risk_mvp;

-- 1. 幂等新增物理绑定 4 列（通过 INFORMATION_SCHEMA 条件判断，重复执行安全）
SET @col_exists := (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'meta_metric' AND COLUMN_NAME = 'metric_kind'
);
SET @ddl := IF(@col_exists = 0,
  'ALTER TABLE meta_metric ADD COLUMN metric_kind VARCHAR(16) NOT NULL DEFAULT ''DIRECT_COLUMN'' COMMENT ''指标类型: DIRECT_COLUMN/COMPUTED'' AFTER source_group',
  'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col_exists := (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'meta_metric' AND COLUMN_NAME = 'source_table'
);
SET @ddl := IF(@col_exists = 0,
  'ALTER TABLE meta_metric ADD COLUMN source_table VARCHAR(64) NOT NULL DEFAULT '''' COMMENT ''物理来源表: RegisteredCkTable 白名单表名'' AFTER metric_kind',
  'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col_exists := (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'meta_metric' AND COLUMN_NAME = 'source_column'
);
SET @ddl := IF(@col_exists = 0,
  'ALTER TABLE meta_metric ADD COLUMN source_column VARCHAR(64) NOT NULL DEFAULT '''' COMMENT ''物理列名（仅允许纯列名）'' AFTER source_table',
  'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col_exists := (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'meta_metric' AND COLUMN_NAME = 'value_type'
);
SET @ddl := IF(@col_exists = 0,
  'ALTER TABLE meta_metric ADD COLUMN value_type VARCHAR(16) NOT NULL DEFAULT ''DECIMAL'' COMMENT ''取值类型: DECIMAL/TEXT/DATE'' AFTER source_column',
  'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 2. 回填 Phase 2C 已有 BASE_INFO 9 列 -> dwd_ptl_info
UPDATE meta_metric
SET metric_kind = 'DIRECT_COLUMN', source_table = 'dwd_ptl_info', source_column = 'PORT_ID', value_type = 'TEXT'
WHERE metric_code = 'port_id';
UPDATE meta_metric
SET metric_kind = 'DIRECT_COLUMN', source_table = 'dwd_ptl_info', source_column = 'PORT_NAME', value_type = 'TEXT'
WHERE metric_code = 'port_name';
UPDATE meta_metric
SET metric_kind = 'DIRECT_COLUMN', source_table = 'dwd_ptl_info', source_column = 'PORT_TYPE', value_type = 'TEXT'
WHERE metric_code = 'port_type';
UPDATE meta_metric
SET metric_kind = 'DIRECT_COLUMN', source_table = 'dwd_ptl_info', source_column = 'CCY', value_type = 'TEXT'
WHERE metric_code = 'ccy';
UPDATE meta_metric
SET metric_kind = 'DIRECT_COLUMN', source_table = 'dwd_ptl_info', source_column = 'MANAGERS', value_type = 'TEXT'
WHERE metric_code = 'managers';
UPDATE meta_metric
SET metric_kind = 'DIRECT_COLUMN', source_table = 'dwd_ptl_info', source_column = 'DEAL_DEPT', value_type = 'TEXT'
WHERE metric_code = 'deal_dept';
UPDATE meta_metric
SET metric_kind = 'DIRECT_COLUMN', source_table = 'dwd_ptl_info', source_column = 'VDATE', value_type = 'DATE'
WHERE metric_code = 'vdate';
UPDATE meta_metric
SET metric_kind = 'DIRECT_COLUMN', source_table = 'dwd_ptl_info', source_column = 'MDATE', value_type = 'DATE'
WHERE metric_code = 'mdate';
UPDATE meta_metric
SET metric_kind = 'DIRECT_COLUMN', source_table = 'dwd_ptl_info', source_column = 'PORT_STAT', value_type = 'TEXT'
WHERE metric_code = 'port_stat';

-- 3. 回填 Phase 2C 已有 VAL_SUMMARY 7 列 -> dwd_val_summary（列名与 CK 物理列保持一致）
UPDATE meta_metric
SET metric_kind = 'DIRECT_COLUMN', source_table = 'dwd_val_summary', source_column = 'NAV', value_type = 'DECIMAL'
WHERE metric_code = 'nav';
UPDATE meta_metric
SET metric_kind = 'DIRECT_COLUMN', source_table = 'dwd_val_summary', source_column = 'LJ_NAV', value_type = 'DECIMAL'
WHERE metric_code = 'lj_nav';
UPDATE meta_metric
SET metric_kind = 'DIRECT_COLUMN', source_table = 'dwd_val_summary', source_column = 'NET_ASSET', value_type = 'DECIMAL'
WHERE metric_code = 'net_asset';
UPDATE meta_metric
SET metric_kind = 'DIRECT_COLUMN', source_table = 'dwd_val_summary', source_column = 'TOTAL_ASSET', value_type = 'DECIMAL'
WHERE metric_code = 'total_asset';
UPDATE meta_metric
SET metric_kind = 'DIRECT_COLUMN', source_table = 'dwd_val_summary', source_column = 'LIABILITY', value_type = 'DECIMAL'
WHERE metric_code = 'total_liability';
UPDATE meta_metric
SET metric_kind = 'DIRECT_COLUMN', source_table = 'dwd_val_summary', source_column = 'SHARES', value_type = 'DECIMAL'
WHERE metric_code = 'shares';
UPDATE meta_metric
SET metric_kind = 'DIRECT_COLUMN', source_table = 'dwd_val_summary', source_column = 'LEVER_RATIO', value_type = 'DECIMAL'
WHERE metric_code = 'lever_ratio';
