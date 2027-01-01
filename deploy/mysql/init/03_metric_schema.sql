-- Risk Analytics MVP - Phase 2C 指标库与模板表（幂等，仅存语义与用户偏好，绝不存动态 SQL）
SET NAMES utf8mb4;

CREATE DATABASE IF NOT EXISTS risk_mvp
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_unicode_ci;

USE risk_mvp;

CREATE TABLE IF NOT EXISTS meta_metric (
  metric_code VARCHAR(64) NOT NULL COMMENT '指标编码',
  metric_name VARCHAR(64) NOT NULL COMMENT '指标名称',
  category_code VARCHAR(32) NOT NULL COMMENT '类别编码',
  category_name VARCHAR(64) NOT NULL COMMENT '类别名称',
  source_group VARCHAR(32) NOT NULL COMMENT '数据来源分组: BASE_INFO/VAL_SUMMARY',
  format_type VARCHAR(16) NOT NULL COMMENT '展示格式: TEXT/DATE/NAV/AMOUNT/NUMBER/RATIO/PERCENT',
  decimal_places TINYINT NOT NULL DEFAULT 2 COMMENT '小数位',
  unit VARCHAR(16) NOT NULL DEFAULT '' COMMENT '单位',
  trend_capable TINYINT NOT NULL DEFAULT 0 COMMENT '是否支持区间走势: 1是 0否',
  description VARCHAR(256) NOT NULL DEFAULT '' COMMENT '指标说明',
  status TINYINT NOT NULL DEFAULT 1 COMMENT '状态: 1启用 0停用',
  PRIMARY KEY (metric_code),
  KEY idx_category (category_code, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='指标元数据定义';

CREATE TABLE IF NOT EXISTS meta_module_metric (
  id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
  module_key VARCHAR(32) NOT NULL COMMENT '模块标识: overview/holding/trade',
  metric_code VARCHAR(64) NOT NULL COMMENT '指标编码',
  default_visible TINYINT NOT NULL DEFAULT 0 COMMENT '默认展示: 1是 0否',
  default_trend TINYINT NOT NULL DEFAULT 0 COMMENT '默认走势: 1是 0否',
  sort_order INT NOT NULL DEFAULT 0 COMMENT '模块内排序',
  enabled TINYINT NOT NULL DEFAULT 1 COMMENT '启用状态: 1启用 0停用',
  PRIMARY KEY (id),
  UNIQUE KEY uk_mod_metric (module_key, metric_code),
  KEY idx_module_enabled (module_key, enabled, sort_order)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='模块可用指标准入';

CREATE TABLE IF NOT EXISTS user_metric_template (
  id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
  module_key VARCHAR(32) NOT NULL COMMENT '模块标识',
  template_name VARCHAR(64) NOT NULL COMMENT '模板名称',
  scope VARCHAR(16) NOT NULL COMMENT '范围: SYSTEM/PRIVATE',
  owner_user_id BIGINT DEFAULT NULL COMMENT '归属用户ID（SYSTEM 为 NULL）',
  is_system_default TINYINT NOT NULL DEFAULT 0 COMMENT '是否系统默认: 1是 0否',
  metric_codes_json TEXT NOT NULL COMMENT '展示指标编码有序 JSON 数组',
  trend_metric_codes_json TEXT NOT NULL COMMENT '趋势指标编码有序 JSON 数组',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  KEY idx_module_scope_owner (module_key, scope, owner_user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户指标模板';

CREATE TABLE IF NOT EXISTS user_metric_template_default (
  user_id BIGINT NOT NULL COMMENT '用户ID',
  module_key VARCHAR(32) NOT NULL COMMENT '模块标识',
  template_id BIGINT NOT NULL COMMENT '个人默认模板ID',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (user_id, module_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户模块默认模板映射';
