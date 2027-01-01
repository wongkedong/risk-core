-- Risk Analytics MVP - Phase 3C Task 1: meta_metric 幂等新增 entity_grain 并回填历史指标 PORTFOLIO
SET NAMES utf8mb4;

USE risk_mvp;

SET @col_exists := (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'meta_metric' AND COLUMN_NAME = 'entity_grain'
);
SET @ddl := IF(@col_exists = 0,
  'ALTER TABLE meta_metric ADD COLUMN entity_grain VARCHAR(16) NOT NULL DEFAULT ''PORTFOLIO'' COMMENT ''实体粒度: PORTFOLIO/HOLDING/ASSET'' AFTER value_type',
  'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

UPDATE meta_metric
SET entity_grain = 'PORTFOLIO'
WHERE entity_grain IS NULL OR TRIM(entity_grain) = '';
