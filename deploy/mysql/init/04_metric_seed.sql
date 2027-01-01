-- Risk Analytics MVP - Phase 2C Task 1 指标种子：overview 首批 16 指标 + 3 套 SYSTEM 模板（幂等）
SET NAMES utf8mb4;

USE risk_mvp;

INSERT IGNORE INTO meta_metric
  (metric_code, metric_name, category_code, category_name, source_group, format_type,
   decimal_places, unit, trend_capable, description, status)
VALUES
  ('port_id', '组合代码', 'BASE_INFO', '产品基本信息', 'BASE_INFO', 'TEXT', 2, '', 0, '组合唯一代码', 1),
  ('port_name', '组合名称', 'BASE_INFO', '产品基本信息', 'BASE_INFO', 'TEXT', 2, '', 0, '组合名称', 1),
  ('port_type', '产品类型', 'BASE_INFO', '产品基本信息', 'BASE_INFO', 'TEXT', 2, '', 0, '产品类型', 1),
  ('ccy', '币种', 'BASE_INFO', '产品基本信息', 'BASE_INFO', 'TEXT', 2, '', 0, '计价币种', 1),
  ('managers', '投资经理', 'BASE_INFO', '产品基本信息', 'BASE_INFO', 'TEXT', 2, '', 0, '投资经理', 1),
  ('deal_dept', '管理部门', 'BASE_INFO', '产品基本信息', 'BASE_INFO', 'TEXT', 2, '', 0, '管理部门', 1),
  ('vdate', '成立日期', 'BASE_INFO', '产品基本信息', 'BASE_INFO', 'DATE', 2, '', 0, '产品成立日期', 1),
  ('mdate', '到期日期', 'BASE_INFO', '产品基本信息', 'BASE_INFO', 'DATE', 2, '', 0, '产品到期日期', 1),
  ('port_stat', '组合状态', 'BASE_INFO', '产品基本信息', 'BASE_INFO', 'TEXT', 2, '', 0, '组合当前状态', 1),
  ('nav', '单位净值', 'VAL_SUMMARY', '估值与规模', 'VAL_SUMMARY', 'NAV', 4, '', 1, '单位净值', 1),
  ('lj_nav', '累计净值', 'VAL_SUMMARY', '估值与规模', 'VAL_SUMMARY', 'NAV', 4, '', 1, '累计净值', 1),
  ('net_asset', '资产净值', 'VAL_SUMMARY', '估值与规模', 'VAL_SUMMARY', 'AMOUNT', 2, '', 1, '资产净值', 1),
  ('total_asset', '资产总值', 'VAL_SUMMARY', '估值与规模', 'VAL_SUMMARY', 'AMOUNT', 2, '', 1, '资产总值', 1),
  ('total_liability', '总负债', 'VAL_SUMMARY', '估值与规模', 'VAL_SUMMARY', 'AMOUNT', 2, '', 1, '总负债', 1),
  ('shares', '总份额', 'VAL_SUMMARY', '估值与规模', 'VAL_SUMMARY', 'NUMBER', 2, '', 1, '总份额', 1),
  ('lever_ratio', '杠杆率', 'VAL_SUMMARY', '估值与规模', 'VAL_SUMMARY', 'RATIO', 2, '', 1, '杠杆率', 1);

INSERT IGNORE INTO meta_module_metric
  (module_key, metric_code, default_visible, default_trend, sort_order, enabled)
VALUES
  ('overview', 'port_id', 1, 0, 1, 1),
  ('overview', 'port_name', 1, 0, 2, 1),
  ('overview', 'port_type', 1, 0, 3, 1),
  ('overview', 'ccy', 1, 0, 4, 1),
  ('overview', 'managers', 1, 0, 5, 1),
  ('overview', 'deal_dept', 1, 0, 6, 1),
  ('overview', 'vdate', 1, 0, 7, 1),
  ('overview', 'mdate', 1, 0, 8, 1),
  ('overview', 'port_stat', 1, 0, 9, 1),
  ('overview', 'nav', 1, 1, 10, 1),
  ('overview', 'lj_nav', 1, 1, 11, 1),
  ('overview', 'net_asset', 1, 0, 12, 1),
  ('overview', 'total_asset', 1, 0, 13, 1),
  ('overview', 'total_liability', 1, 0, 14, 1),
  ('overview', 'shares', 1, 0, 15, 1),
  ('overview', 'lever_ratio', 1, 0, 16, 1);

-- SYSTEM 模板使用固定主键保证重复导入幂等
INSERT IGNORE INTO user_metric_template
  (id, module_key, template_name, scope, owner_user_id, is_system_default,
   metric_codes_json, trend_metric_codes_json)
VALUES
  (1, 'overview', '全部基础指标', 'SYSTEM', NULL, 1,
   '["port_id","port_name","port_type","ccy","managers","deal_dept","vdate","mdate","port_stat","nav","lj_nav","net_asset","total_asset","total_liability","shares","lever_ratio"]',
   '["nav","lj_nav"]'),
  (2, 'overview', '产品基本信息', 'SYSTEM', NULL, 0,
   '["port_id","port_name","port_type","ccy","managers","deal_dept","vdate","mdate","port_stat"]',
   '[]'),
  (3, 'overview', '估值规模概览', 'SYSTEM', NULL, 0,
   '["nav","lj_nav","net_asset","total_asset","total_liability","shares","lever_ratio"]',
   '["nav","lj_nav","net_asset"]');
