-- Risk Analytics MVP - Phase 4C Task 1
-- 台账双态表结构与 2 张标杆台账种子（sys_report_def 工作草稿 / sys_report_version 不可变发布快照）
-- 幂等脚本：可重复执行（CREATE TABLE IF NOT EXISTS + INSERT IGNORE）
SET NAMES utf8mb4;

USE risk_mvp;

-- ============================================================
-- 1. sys_report_def：工作草稿表
-- ============================================================
CREATE TABLE IF NOT EXISTS sys_report_def (
  report_code VARCHAR(128) NOT NULL COMMENT '台账编码（唯一主键）',
  report_name VARCHAR(128) NOT NULL COMMENT '台账名称',
  sql_template TEXT NOT NULL COMMENT '受控 SQL 模板（含命名占位符）',
  date_mode VARCHAR(32) NOT NULL DEFAULT 'AS_OF_DATE' COMMENT '日期模式: AS_OF_DATE/DATE_RANGE',
  enrichment_types_json TEXT NOT NULL COMMENT '声明式内存补齐类型 JSON 数组',
  filters_json TEXT NOT NULL COMMENT '筛选配置 JSON 数组',
  columns_json TEXT NOT NULL COMMENT '列配置 JSON 数组',
  menu_config_json TEXT NOT NULL COMMENT '统一菜单挂载配置 JSON',
  status VARCHAR(16) NOT NULL DEFAULT 'DRAFT' COMMENT '状态: DRAFT/PUBLISHED/DISABLED',
  published_version_no INT DEFAULT NULL COMMENT '当前线上生效版本号',
  last_dry_run_hash VARCHAR(64) DEFAULT NULL COMMENT '最近一次试运行 SQL SHA-256',
  remark VARCHAR(512) DEFAULT NULL COMMENT '备注',
  updated_by VARCHAR(64) DEFAULT NULL COMMENT '最后修改人',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (report_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='台账报表工作草稿';

-- ============================================================
-- 2. sys_report_version：不可变发布快照表
-- ============================================================
CREATE TABLE IF NOT EXISTS sys_report_version (
  id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
  report_code VARCHAR(128) NOT NULL COMMENT '台账编码',
  version_no INT NOT NULL COMMENT '版本号（同一台账自增）',
  report_name VARCHAR(128) NOT NULL COMMENT '冻结的台账名称',
  sql_template TEXT NOT NULL COMMENT '冻结的 SQL 模板',
  date_mode VARCHAR(32) NOT NULL COMMENT '冻结的日期模式',
  enrichment_types_json TEXT NOT NULL COMMENT '冻结的内存补齐类型 JSON',
  filters_json TEXT NOT NULL COMMENT '冻结的筛选配置 JSON',
  columns_json TEXT NOT NULL COMMENT '冻结的列配置 JSON',
  menu_config_json TEXT NOT NULL COMMENT '冻结的菜单挂载配置 JSON',
  remark VARCHAR(512) DEFAULT NULL COMMENT '冻结的备注',
  published_by VARCHAR(64) NOT NULL COMMENT '发布人',
  published_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '发布时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_report_version (report_code, version_no),
  KEY idx_report_version_code (report_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='台账报表不可变发布快照';

-- ============================================================
-- 3. 2 张已发布标杆台账种子（默认挂载 INVESTMENT_ANALYSIS / ledger-reports）
-- ============================================================
SET @holding_sql := 'SELECT PORT_ID, SEC_ID, SEC_NAME, ACCOUNT_CLASS_TYPE, PENETRATE_TYPE, HOLDING_AMOUNT, FULL_PRICE, FULL_MV, FULL_COST, GAINLOSS, FULL_MV * 100 AS FULL_MV_X100, replaceAll(CCY, ''CNY'', ''人民币'') AS CCY_LABEL FROM vw_tag_val_pt_detail WHERE PORT_ID IN (:portIds) AND VALID_DATE = :asOfDate AND _sign = 1 AND (length(:secKeyword) = 0 OR position(SEC_ID, :secKeyword) > 0) ORDER BY PORT_ID ASC, FULL_MV DESC, SEC_ID ASC LIMIT 500';
SET @holding_enrichment := '["PORTFOLIO_NAME","ASSET_BASIC"]';
SET @holding_filters := '[{"filterKey":"secKeyword","label":"证券代码","filterType":"TEXT","dictType":null,"required":false,"defaultValue":""}]';
SET @holding_columns := '[{"columnKey":"PORT_ID","title":"组合代码","formatType":"TEXT","decimalPlaces":0,"dictType":null,"visible":true},{"columnKey":"SEC_ID","title":"证券代码","formatType":"TEXT","decimalPlaces":0,"dictType":null,"visible":true},{"columnKey":"SEC_NAME","title":"证券名称","formatType":"TEXT","decimalPlaces":0,"dictType":null,"visible":true},{"columnKey":"ACCOUNT_CLASS_TYPE","title":"会计分类","formatType":"TEXT","decimalPlaces":0,"dictType":"ACCOUNT_CLASS_TYPE","visible":true},{"columnKey":"PENETRATE_TYPE","title":"穿透类型","formatType":"TEXT","decimalPlaces":0,"dictType":"PENETRATE_TYPE","visible":true},{"columnKey":"HOLDING_AMOUNT","title":"持仓数量","formatType":"NUMBER","decimalPlaces":2,"dictType":null,"visible":true},{"columnKey":"FULL_PRICE","title":"全价","formatType":"NAV","decimalPlaces":4,"dictType":null,"visible":true},{"columnKey":"FULL_MV","title":"全价市值","formatType":"AMOUNT","decimalPlaces":2,"dictType":null,"visible":true},{"columnKey":"FULL_COST","title":"全价成本","formatType":"AMOUNT","decimalPlaces":2,"dictType":null,"visible":true},{"columnKey":"GAINLOSS","title":"盈亏","formatType":"AMOUNT","decimalPlaces":2,"dictType":null,"visible":true},{"columnKey":"FULL_MV_X100","title":"全价市值放大100倍","formatType":"AMOUNT","decimalPlaces":2,"dictType":null,"visible":true},{"columnKey":"CCY_LABEL","title":"币种说明","formatType":"TEXT","decimalPlaces":0,"dictType":null,"visible":true}]';
SET @holding_menu := '{"menuCode":"report:holding_valuation_ledger","menuName":"持仓估值核对台账","menuType":"SQL_REPORT","groupKey":"INVESTMENT_ANALYSIS","parentMenuKey":"ledger-reports","routePath":"/reports/holding_valuation_ledger","contextMode":"portfolio-date","permissionCode":"menu:report:holding_valuation_ledger","sortOrder":10}';

INSERT IGNORE INTO sys_report_def
  (report_code, report_name, sql_template, date_mode, enrichment_types_json, filters_json,
   columns_json, menu_config_json, status, published_version_no, last_dry_run_hash, remark, updated_by)
VALUES
  ('holding_valuation_ledger', '持仓估值核对台账', @holding_sql, 'AS_OF_DATE', @holding_enrichment,
   @holding_filters, @holding_columns, @holding_menu, 'PUBLISHED', 1,
   SHA2(@holding_sql, 256), '持仓估值与成本核对标杆台账', 'system');

INSERT IGNORE INTO sys_report_version
  (report_code, version_no, report_name, sql_template, date_mode, enrichment_types_json,
   filters_json, columns_json, menu_config_json, remark, published_by)
VALUES
  ('holding_valuation_ledger', 1, '持仓估值核对台账', @holding_sql, 'AS_OF_DATE', @holding_enrichment,
   @holding_filters, @holding_columns, @holding_menu, '持仓估值与成本核对标杆台账', 'system');

SET @trade_sql := 'SELECT TRADE_ID, PORT_ID, SEC_ID, TRAN_DATE, TRAN_SIDE, TRADE_MARKET, CUR_CODE, LONG_QUANTITY, NET_PRICE, FULL_PRICE, LONG_AMOUNT, COALESCE(LONG_TRAN_FEE, 0) AS LONG_TRAN_FEE, COALESCE(TRAN_COMMISION, 0) AS TRAN_COMMISION, COALESCE(LONG_TRAN_FEE, 0) + COALESCE(TRAN_COMMISION, 0) AS TOTAL_FEE, COUNTER_PARTY FROM dwd_trn_trade WHERE PORT_ID IN (:portIds) AND TRAN_DATE BETWEEN :startDate AND :endDate AND _sign = 1 AND TRAN_SIDE LIKE ''T%'' AND (length(:tranSide) = 0 OR TRAN_SIDE = :tranSide) AND (IS_CANCEL IS NULL OR IS_CANCEL NOT IN (''1'', ''Y'')) ORDER BY TRAN_DATE DESC, TRADE_ID DESC LIMIT 1000';
SET @trade_enrichment := '["PORTFOLIO_NAME","ASSET_BASIC"]';
SET @trade_filters := '[{"filterKey":"tranSide","label":"交易方向","filterType":"SELECT","dictType":"TRAN_SIDE","required":false,"defaultValue":""}]';
SET @trade_columns := '[{"columnKey":"TRADE_ID","title":"成交编号","formatType":"TEXT","decimalPlaces":0,"dictType":null,"visible":true},{"columnKey":"PORT_ID","title":"组合代码","formatType":"TEXT","decimalPlaces":0,"dictType":null,"visible":true},{"columnKey":"SEC_ID","title":"证券代码","formatType":"TEXT","decimalPlaces":0,"dictType":null,"visible":true},{"columnKey":"TRAN_DATE","title":"交易日期","formatType":"DATE","decimalPlaces":0,"dictType":null,"visible":true},{"columnKey":"TRAN_SIDE","title":"交易方向","formatType":"TEXT","decimalPlaces":0,"dictType":"TRAN_SIDE","visible":true},{"columnKey":"TRADE_MARKET","title":"交易场所","formatType":"TEXT","decimalPlaces":0,"dictType":"TRADE_MARKET","visible":true},{"columnKey":"CUR_CODE","title":"币种","formatType":"TEXT","decimalPlaces":0,"dictType":"CUR_CODE","visible":true},{"columnKey":"LONG_QUANTITY","title":"成交数量","formatType":"NUMBER","decimalPlaces":2,"dictType":null,"visible":true},{"columnKey":"NET_PRICE","title":"净价","formatType":"NAV","decimalPlaces":4,"dictType":null,"visible":true},{"columnKey":"FULL_PRICE","title":"全价","formatType":"NAV","decimalPlaces":4,"dictType":null,"visible":true},{"columnKey":"LONG_AMOUNT","title":"成交金额","formatType":"AMOUNT","decimalPlaces":2,"dictType":null,"visible":true},{"columnKey":"LONG_TRAN_FEE","title":"交易费用","formatType":"AMOUNT","decimalPlaces":2,"dictType":null,"visible":true},{"columnKey":"TRAN_COMMISION","title":"交易佣金","formatType":"AMOUNT","decimalPlaces":2,"dictType":null,"visible":true},{"columnKey":"TOTAL_FEE","title":"费用合计","formatType":"AMOUNT","decimalPlaces":2,"dictType":null,"visible":true},{"columnKey":"COUNTER_PARTY","title":"交易对手","formatType":"TEXT","decimalPlaces":0,"dictType":null,"visible":true}]';
SET @trade_menu := '{"menuCode":"report:trade_fee_audit_ledger","menuName":"成交与税费核对台账","menuType":"SQL_REPORT","groupKey":"INVESTMENT_ANALYSIS","parentMenuKey":"ledger-reports","routePath":"/reports/trade_fee_audit_ledger","contextMode":"portfolio-date","permissionCode":"menu:report:trade_fee_audit_ledger","sortOrder":20}';

INSERT IGNORE INTO sys_report_def
  (report_code, report_name, sql_template, date_mode, enrichment_types_json, filters_json,
   columns_json, menu_config_json, status, published_version_no, last_dry_run_hash, remark, updated_by)
VALUES
  ('trade_fee_audit_ledger', '成交与税费核对台账', @trade_sql, 'DATE_RANGE', @trade_enrichment,
   @trade_filters, @trade_columns, @trade_menu, 'PUBLISHED', 1,
   SHA2(@trade_sql, 256), '成交与税费核对标杆台账', 'system');

INSERT IGNORE INTO sys_report_version
  (report_code, version_no, report_name, sql_template, date_mode, enrichment_types_json,
   filters_json, columns_json, menu_config_json, remark, published_by)
VALUES
  ('trade_fee_audit_ledger', 1, '成交与税费核对台账', @trade_sql, 'DATE_RANGE', @trade_enrichment,
   @trade_filters, @trade_columns, @trade_menu, '成交与税费核对标杆台账', 'system');
