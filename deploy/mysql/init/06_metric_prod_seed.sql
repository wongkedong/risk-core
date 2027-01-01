-- Risk Analytics MVP - Phase 3B Task 1: 首批生产宽表指标 + meta_module_metric 准入 + 3 套 SYSTEM 模板（幂等）
SET NAMES utf8mb4;

USE risk_mvp;

-- 1. 首批生产级指标（默认 DIRECT_COLUMN + 小数型 PERCENT；source_column 已对照 ClickHouse system.columns 核准）
INSERT IGNORE INTO meta_metric
  (metric_code, metric_name, category_code, category_name, source_group, metric_kind,
   source_table, source_column, value_type, format_type, decimal_places, unit,
   trend_capable, description, status)
VALUES
  -- PTL_INFO: tag_ptl_info
  ('ptl_term', '产品期限', 'PTL_INFO', '产品期限与费率', 'PTL_INFO', 'DIRECT_COLUMN', 'tag_ptl_info', 'TERM_DAYS', 'DECIMAL', 'NUMBER', 2, '', 0, '产品期限（天）', 1),
  ('rem_term', '剩余期限', 'PTL_INFO', '产品期限与费率', 'PTL_INFO', 'DIRECT_COLUMN', 'tag_ptl_info', 'PORT_REMAIN_YEARS', 'DECIMAL', 'NUMBER', 2, '', 0, '剩余期限（年）', 1),
  ('next_open_days', '距下一开放日天数', 'PTL_INFO', '产品期限与费率', 'PTL_INFO', 'DIRECT_COLUMN', 'tag_ptl_info', 'NEXT_OPEN_DAYS', 'DECIMAL', 'NUMBER', 0, '', 0, '离下一开放日期限（天）', 1),
  ('mgt_fee_rate', '管理费率', 'PTL_INFO', '产品期限与费率', 'PTL_INFO', 'DIRECT_COLUMN', 'tag_ptl_info', 'PORT_MGR_FEE', 'DECIMAL', 'PERCENT', 4, '', 0, '产品管理费率', 1),
  ('custody_fee_rate', '托管费率', 'PTL_INFO', '产品期限与费率', 'PTL_INFO', 'DIRECT_COLUMN', 'tag_ptl_info', 'PORT_CUST_FEE', 'DECIMAL', 'PERCENT', 4, '', 0, '产品托管费率', 1),

  -- PERF_DAILY: tag_ptl_perform_daily
  ('port_return_1d', '当日收益率', 'PERF_DAILY', '收益与业绩', 'PERF_DAILY', 'DIRECT_COLUMN', 'tag_ptl_perform_daily', 'PORT_RETURN_1D', 'DECIMAL', 'PERCENT', 4, '', 1, '当日组合收益率', 1),
  ('total_return', '当日总收益', 'PERF_DAILY', '收益与业绩', 'PERF_DAILY', 'DIRECT_COLUMN', 'tag_ptl_perform_daily', 'TOTAL_RETURN', 'DECIMAL', 'AMOUNT', 2, '', 1, '当日总收益（元）', 1),
  ('port_return_1m', '近1月收益率', 'PERF_DAILY', '收益与业绩', 'PERF_DAILY', 'DIRECT_COLUMN', 'tag_ptl_perform_daily', 'PORT_RETURN_1M', 'DECIMAL', 'PERCENT', 4, '', 1, '组合收益率（1月）', 1),
  ('port_return_3m', '近3月收益率', 'PERF_DAILY', '收益与业绩', 'PERF_DAILY', 'DIRECT_COLUMN', 'tag_ptl_perform_daily', 'PORT_RETURN_3M', 'DECIMAL', 'PERCENT', 4, '', 1, '组合收益率（3月）', 1),
  ('port_return_6m', '近6月收益率', 'PERF_DAILY', '收益与业绩', 'PERF_DAILY', 'DIRECT_COLUMN', 'tag_ptl_perform_daily', 'PORT_RETURN_6M', 'DECIMAL', 'PERCENT', 4, '', 1, '组合收益率（6月）', 1),
  ('port_return_1y', '今年以来收益率', 'PERF_DAILY', '收益与业绩', 'PERF_DAILY', 'DIRECT_COLUMN', 'tag_ptl_perform_daily', 'PORT_RETURN_1Y', 'DECIMAL', 'PERCENT', 4, '', 1, '组合收益率（今年以来）', 1),
  ('port_return_b', '成立以来收益率', 'PERF_DAILY', '收益与业绩', 'PERF_DAILY', 'DIRECT_COLUMN', 'tag_ptl_perform_daily', 'PORT_RETURN_B', 'DECIMAL', 'PERCENT', 4, '', 1, '组合收益率（成立以来）', 1),
  ('s_benchmark_return_1y', '今年以来市场基准', 'PERF_DAILY', '收益与业绩', 'PERF_DAILY', 'DIRECT_COLUMN', 'tag_ptl_perform_daily', 'S_BENCHMARK_RETURN_1Y', 'DECIMAL', 'PERCENT', 4, '', 1, '市场基准收益率（本年以来）', 1),
  ('s_excess_return_1y', '今年以来超额收益', 'PERF_DAILY', '收益与业绩', 'PERF_DAILY', 'DIRECT_COLUMN', 'tag_ptl_perform_daily', 'S_ALPHA_RETURN_1Y', 'DECIMAL', 'PERCENT', 4, '', 1, '市场超额收益率（本年以来）', 1),
  ('sharpe_1y', '今年以来夏普比', 'PERF_DAILY', '收益与业绩', 'PERF_DAILY', 'DIRECT_COLUMN', 'tag_ptl_perform_daily', 'SHARPE_1Y', 'DECIMAL', 'RATIO', 4, '', 1, '夏普比（本年以来）', 1),
  ('calmar_1y', '今年以来卡玛比', 'PERF_DAILY', '收益与业绩', 'PERF_DAILY', 'DIRECT_COLUMN', 'tag_ptl_perform_daily', 'CALMAR_1Y', 'DECIMAL', 'RATIO', 4, '', 1, '卡玛比（本年以来）', 1),

  -- RISK_DAILY: tag_ptl_risk_daily
  ('ptl_duration', '组合平均久期', 'RISK_DAILY', '风险与久期', 'RISK_DAILY', 'DIRECT_COLUMN', 'tag_ptl_risk_daily', 'PTL_DURATION', 'DECIMAL', 'RATIO', 4, '', 1, '组合平均久期', 1),
  ('dv01', '基点价值 DV01', 'RISK_DAILY', '风险与久期', 'RISK_DAILY', 'DIRECT_COLUMN', 'tag_ptl_risk_daily', 'DV01', 'DECIMAL', 'AMOUNT', 2, '', 1, '组合基点价值', 1),
  ('convexity', '凸性', 'RISK_DAILY', '风险与久期', 'RISK_DAILY', 'DIRECT_COLUMN', 'tag_ptl_risk_daily', 'CONVEXITY', 'DECIMAL', 'RATIO', 4, '', 1, '组合平均凸性', 1),
  ('beta', 'Beta', 'RISK_DAILY', '风险与久期', 'RISK_DAILY', 'DIRECT_COLUMN', 'tag_ptl_risk_daily', 'BETA', 'DECIMAL', 'RATIO', 4, '', 1, '组合 Beta', 1),
  ('max_drawdown_1m', '近1月最大回撤', 'RISK_DAILY', '风险与久期', 'RISK_DAILY', 'DIRECT_COLUMN', 'tag_ptl_risk_daily', 'MAX_DRAWDOWN_1M', 'DECIMAL', 'PERCENT', 4, '', 1, '最大回撤（1月）', 1),
  ('max_drawdown_3m', '近3月最大回撤', 'RISK_DAILY', '风险与久期', 'RISK_DAILY', 'DIRECT_COLUMN', 'tag_ptl_risk_daily', 'MAX_DRAWDOWN_3M', 'DECIMAL', 'PERCENT', 4, '', 1, '最大回撤（3月）', 1),
  ('max_drawdown_1y', '今年以来最大回撤', 'RISK_DAILY', '风险与久期', 'RISK_DAILY', 'DIRECT_COLUMN', 'tag_ptl_risk_daily', 'MAX_DRAWDOWN_1Y', 'DECIMAL', 'PERCENT', 4, '', 1, '最大回撤（本年）', 1),
  ('max_drawdown_b', '成立以来最大回撤', 'RISK_DAILY', '风险与久期', 'RISK_DAILY', 'DIRECT_COLUMN', 'tag_ptl_risk_daily', 'MAX_DRAWDOWN_B', 'DECIMAL', 'PERCENT', 4, '', 1, '最大回撤（成立以来）', 1),
  ('std_1y_n', '今年以来年化波动率', 'RISK_DAILY', '风险与久期', 'RISK_DAILY', 'DIRECT_COLUMN', 'tag_ptl_risk_daily', 'STD_1Y_N', 'DECIMAL', 'PERCENT', 4, '', 1, '标准差（本年以来年化）', 1),
  ('win_rate_1y', '今年以来胜率', 'RISK_DAILY', '风险与久期', 'RISK_DAILY', 'DIRECT_COLUMN', 'tag_ptl_risk_daily', 'WIN_RATE_1Y', 'DECIMAL', 'PERCENT', 4, '', 1, '胜率（本年）', 1),

  -- ALLOC_FIN: tag_ptl_fin_daily
  ('stock_percent', '股票占比', 'ALLOC_FIN', '大类资产配置(标准)', 'ALLOC_FIN', 'DIRECT_COLUMN', 'tag_ptl_fin_daily', 'STOCK_PERCENT', 'DECIMAL', 'PERCENT', 4, '', 1, '普通股持仓占比', 1),
  ('bond_percent', '债券占比', 'ALLOC_FIN', '大类资产配置(标准)', 'ALLOC_FIN', 'DIRECT_COLUMN', 'tag_ptl_fin_daily', 'BOND_PERCENT', 'DECIMAL', 'PERCENT', 4, '', 1, '债券持仓占比', 1),
  ('fund_percent', '基金占比', 'ALLOC_FIN', '大类资产配置(标准)', 'ALLOC_FIN', 'DIRECT_COLUMN', 'tag_ptl_fin_daily', 'FUND_PERCENT', 'DECIMAL', 'PERCENT', 4, '', 1, '基金持仓占比', 1),
  ('cash_percent', '现金占比', 'ALLOC_FIN', '大类资产配置(标准)', 'ALLOC_FIN', 'DIRECT_COLUMN', 'tag_ptl_fin_daily', 'CASH_PERCENT', 'DECIMAL', 'PERCENT', 4, '', 1, '现金类持仓占比', 1),
  ('non_std_percent', '非标占比', 'ALLOC_FIN', '大类资产配置(标准)', 'ALLOC_FIN', 'DIRECT_COLUMN', 'tag_ptl_fin_daily', 'NONSTAND_PERCENT', 'DECIMAL', 'PERCENT', 4, '', 1, '非标类产品持仓占比', 1),
  ('repo_percent', '回购占比', 'ALLOC_FIN', '大类资产配置(标准)', 'ALLOC_FIN', 'DIRECT_COLUMN', 'tag_ptl_fin_daily', 'REPO_LEND_PERCENT', 'DECIMAL', 'PERCENT', 4, '', 1, '逆回购占比', 1),

  -- ALLOC_ALLT: tag_ptl_asset_allt
  ('allt_cash_ratio', '现金及活期占比', 'ALLOC_ALLT', '大类资产配置(穿透)', 'ALLOC_ALLT', 'DIRECT_COLUMN', 'tag_ptl_asset_allt', 'TOTAL_ASSET_RATIO_XJJHQJS', 'DECIMAL', 'PERCENT', 4, '', 1, '现金及活期存款占比', 1),
  ('allt_deposit_ratio', '定期存款占比', 'ALLOC_ALLT', '大类资产配置(穿透)', 'ALLOC_ALLT', 'DIRECT_COLUMN', 'tag_ptl_asset_allt', 'TOTAL_ASSET_RATIO_DQCK', 'DECIMAL', 'PERCENT', 4, '', 1, '定期存款占比', 1),
  ('allt_ncd_ratio', '同业存单占比', 'ALLOC_ALLT', '大类资产配置(穿透)', 'ALLOC_ALLT', 'DIRECT_COLUMN', 'tag_ptl_asset_allt', 'TOTAL_ASSET_RATIO_TYCD', 'DECIMAL', 'PERCENT', 4, '', 1, '同业存单占比', 1),
  ('allt_bond_ratio', '债券汇总占比', 'ALLOC_ALLT', '大类资产配置(穿透)', 'ALLOC_ALLT', 'DIRECT_COLUMN', 'tag_ptl_asset_allt', 'TOTAL_ASSET_RATIO_ZQ', 'DECIMAL', 'PERCENT', 4, '', 1, '债券占比', 1),
  ('allt_non_std_ratio', '非标占比', 'ALLOC_ALLT', '大类资产配置(穿透)', 'ALLOC_ALLT', 'DIRECT_COLUMN', 'tag_ptl_asset_allt', 'TOTAL_ASSET_RATIO_FBZHZQLTZ', 'DECIMAL', 'PERCENT', 4, '', 1, '非标准化债权类投资占比', 1),
  ('allt_equity_ratio', '权益汇总占比', 'ALLOC_ALLT', '大类资产配置(穿透)', 'ALLOC_ALLT', 'DIRECT_COLUMN', 'tag_ptl_asset_allt', 'TOTAL_ASSET_RATIO_QYLTZ', 'DECIMAL', 'PERCENT', 4, '', 1, '权益类投资占比', 1),
  ('allt_fund_ratio', '公募基金汇总占比', 'ALLOC_ALLT', '大类资产配置(穿透)', 'ALLOC_ALLT', 'DIRECT_COLUMN', 'tag_ptl_asset_allt', 'TOTAL_ASSET_RATIO_GMJJ', 'DECIMAL', 'PERCENT', 4, '', 1, '公募基金占比', 1);

-- 2. meta_module_metric 准入：全部新指标挂载到 overview 模块
INSERT IGNORE INTO meta_module_metric
  (module_key, metric_code, default_visible, default_trend, sort_order, enabled)
VALUES
  ('overview', 'ptl_term', 0, 0, 17, 1),
  ('overview', 'rem_term', 0, 0, 18, 1),
  ('overview', 'next_open_days', 0, 0, 19, 1),
  ('overview', 'mgt_fee_rate', 0, 0, 20, 1),
  ('overview', 'custody_fee_rate', 0, 0, 21, 1),
  ('overview', 'port_return_1d', 0, 0, 22, 1),
  ('overview', 'total_return', 0, 0, 23, 1),
  ('overview', 'port_return_1m', 0, 0, 24, 1),
  ('overview', 'port_return_3m', 0, 0, 25, 1),
  ('overview', 'port_return_6m', 0, 0, 26, 1),
  ('overview', 'port_return_1y', 0, 0, 27, 1),
  ('overview', 'port_return_b', 0, 0, 28, 1),
  ('overview', 's_benchmark_return_1y', 0, 0, 29, 1),
  ('overview', 's_excess_return_1y', 0, 0, 30, 1),
  ('overview', 'sharpe_1y', 0, 0, 31, 1),
  ('overview', 'calmar_1y', 0, 0, 32, 1),
  ('overview', 'ptl_duration', 0, 0, 33, 1),
  ('overview', 'dv01', 0, 0, 34, 1),
  ('overview', 'convexity', 0, 0, 35, 1),
  ('overview', 'beta', 0, 0, 36, 1),
  ('overview', 'max_drawdown_1m', 0, 0, 37, 1),
  ('overview', 'max_drawdown_3m', 0, 0, 38, 1),
  ('overview', 'max_drawdown_1y', 0, 0, 39, 1),
  ('overview', 'max_drawdown_b', 0, 0, 40, 1),
  ('overview', 'std_1y_n', 0, 0, 41, 1),
  ('overview', 'win_rate_1y', 0, 0, 42, 1),
  ('overview', 'stock_percent', 0, 0, 43, 1),
  ('overview', 'bond_percent', 0, 0, 44, 1),
  ('overview', 'fund_percent', 0, 0, 45, 1),
  ('overview', 'cash_percent', 0, 0, 46, 1),
  ('overview', 'non_std_percent', 0, 0, 47, 1),
  ('overview', 'repo_percent', 0, 0, 48, 1),
  ('overview', 'allt_cash_ratio', 0, 0, 49, 1),
  ('overview', 'allt_deposit_ratio', 0, 0, 50, 1),
  ('overview', 'allt_ncd_ratio', 0, 0, 51, 1),
  ('overview', 'allt_bond_ratio', 0, 0, 52, 1),
  ('overview', 'allt_non_std_ratio', 0, 0, 53, 1),
  ('overview', 'allt_equity_ratio', 0, 0, 54, 1),
  ('overview', 'allt_fund_ratio', 0, 0, 55, 1);

-- 3. 3 套新增 SYSTEM 模板（按 module+scope+template_name 幂等插入，避免与已有模板主键冲突）
INSERT INTO user_metric_template
  (module_key, template_name, scope, owner_user_id, is_system_default,
   metric_codes_json, trend_metric_codes_json)
SELECT 'overview', '收益业绩透视', 'SYSTEM', NULL, 0,
       '["port_return_1d","total_return","port_return_1m","port_return_3m","port_return_6m","port_return_1y","port_return_b","s_benchmark_return_1y","s_excess_return_1y","sharpe_1y","calmar_1y"]',
       '["port_return_1d","port_return_1y"]'
FROM DUAL
WHERE NOT EXISTS (
  SELECT 1 FROM user_metric_template
  WHERE module_key = 'overview' AND scope = 'SYSTEM' AND template_name = '收益业绩透视'
);

INSERT INTO user_metric_template
  (module_key, template_name, scope, owner_user_id, is_system_default,
   metric_codes_json, trend_metric_codes_json)
SELECT 'overview', '风险与久期监控', 'SYSTEM', NULL, 0,
       '["ptl_duration","dv01","convexity","beta","max_drawdown_1m","max_drawdown_3m","max_drawdown_1y","max_drawdown_b","std_1y_n","win_rate_1y"]',
       '["ptl_duration","max_drawdown_1y"]'
FROM DUAL
WHERE NOT EXISTS (
  SELECT 1 FROM user_metric_template
  WHERE module_key = 'overview' AND scope = 'SYSTEM' AND template_name = '风险与久期监控'
);

INSERT INTO user_metric_template
  (module_key, template_name, scope, owner_user_id, is_system_default,
   metric_codes_json, trend_metric_codes_json)
SELECT 'overview', '大类资产配置', 'SYSTEM', NULL, 0,
       '["stock_percent","bond_percent","fund_percent","cash_percent","non_std_percent","repo_percent"]',
       '["bond_percent","stock_percent","cash_percent"]'
FROM DUAL
WHERE NOT EXISTS (
  SELECT 1 FROM user_metric_template
  WHERE module_key = 'overview' AND scope = 'SYSTEM' AND template_name = '大类资产配置'
);
