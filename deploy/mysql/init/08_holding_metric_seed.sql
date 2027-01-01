-- Risk Analytics MVP - Phase 3C Task 1: holding 模块首批 HOLDING/ASSET 指标与 2 套 SYSTEM 模板（幂等）
SET NAMES utf8mb4;

USE risk_mvp;

-- 1. holding 首批 24 个精选指标（全部 trend_capable = 0）
-- 注：overview 已占用 vdate/mdate 指标编码，证券起息日/到期日使用 asset_vdate/asset_mdate 避免主键冲突
INSERT IGNORE INTO meta_metric
  (metric_code, metric_name, category_code, category_name, source_group, metric_kind,
   source_table, source_column, value_type, format_type, decimal_places, unit,
   trend_capable, description, status, entity_grain)
VALUES
  -- HOLDING_BASIC: vw_tag_val_pt_detail
  ('penetrate_type', '穿透类型', 'HOLDING_BASIC', '持仓属性', 'HOLDING_BASIC', 'DIRECT_COLUMN',
   'vw_tag_val_pt_detail', 'PENETRATE_TYPE', 'TEXT', 'TEXT', 2, '', 0, '持仓穿透类型', 1, 'HOLDING'),
  ('account_class_type', '会计分类', 'HOLDING_BASIC', '持仓属性', 'HOLDING_BASIC', 'DIRECT_COLUMN',
   'vw_tag_val_pt_detail', 'ACCOUNT_CLASS_TYPE', 'TEXT', 'TEXT', 2, '', 0, '持仓会计分类', 1, 'HOLDING'),
  ('plan_ast_name', '资管计划名称', 'HOLDING_BASIC', '持仓属性', 'HOLDING_BASIC', 'DIRECT_COLUMN',
   'vw_tag_val_pt_detail', 'PLAN_AST_NAME', 'TEXT', 'TEXT', 2, '', 0, '资管计划名称', 1, 'HOLDING'),
  ('plan_ast_manager_name', '资管计划管理人', 'HOLDING_BASIC', '持仓属性', 'HOLDING_BASIC', 'DIRECT_COLUMN',
   'vw_tag_val_pt_detail', 'PLAN_AST_MANAGER_NAME', 'TEXT', 'TEXT', 2, '', 0, '资管计划管理人', 1, 'HOLDING'),
  ('currency', '币种', 'HOLDING_BASIC', '持仓属性', 'HOLDING_BASIC', 'DIRECT_COLUMN',
   'vw_tag_val_pt_detail', 'CURRENCY', 'TEXT', 'TEXT', 2, '', 0, '持仓币种', 1, 'HOLDING'),

  -- HOLDING_VAL: vw_tag_val_pt_detail
  ('holding_amount', '持仓数量', 'HOLDING_VAL', '持仓估值与损益', 'HOLDING_VAL', 'DIRECT_COLUMN',
   'vw_tag_val_pt_detail', 'HOLDING_AMOUNT', 'DECIMAL', 'NUMBER', 2, '', 0, '持仓数量', 1, 'HOLDING'),
  ('full_mv', '全价市值', 'HOLDING_VAL', '持仓估值与损益', 'HOLDING_VAL', 'DIRECT_COLUMN',
   'vw_tag_val_pt_detail', 'FULL_MV', 'DECIMAL', 'AMOUNT', 2, '', 0, '全价市值', 1, 'HOLDING'),
  ('net_mv', '净价市值', 'HOLDING_VAL', '持仓估值与损益', 'HOLDING_VAL', 'DIRECT_COLUMN',
   'vw_tag_val_pt_detail', 'NET_MV', 'DECIMAL', 'AMOUNT', 2, '', 0, '净价市值', 1, 'HOLDING'),
  ('full_cost', '全价成本', 'HOLDING_VAL', '持仓估值与损益', 'HOLDING_VAL', 'DIRECT_COLUMN',
   'vw_tag_val_pt_detail', 'FULL_COST', 'DECIMAL', 'AMOUNT', 2, '', 0, '全价成本', 1, 'HOLDING'),
  ('net_cost', '净价成本', 'HOLDING_VAL', '持仓估值与损益', 'HOLDING_VAL', 'DIRECT_COLUMN',
   'vw_tag_val_pt_detail', 'NET_COST', 'DECIMAL', 'AMOUNT', 2, '', 0, '净价成本', 1, 'HOLDING'),
  ('full_price', '全价', 'HOLDING_VAL', '持仓估值与损益', 'HOLDING_VAL', 'DIRECT_COLUMN',
   'vw_tag_val_pt_detail', 'FULL_PRICE', 'DECIMAL', 'NAV', 4, '', 0, '全价', 1, 'HOLDING'),
  ('net_price', '净价', 'HOLDING_VAL', '持仓估值与损益', 'HOLDING_VAL', 'DIRECT_COLUMN',
   'vw_tag_val_pt_detail', 'NET_PRICE', 'DECIMAL', 'NAV', 4, '', 0, '净价', 1, 'HOLDING'),
  ('interest', '应计利息', 'HOLDING_VAL', '持仓估值与损益', 'HOLDING_VAL', 'DIRECT_COLUMN',
   'vw_tag_val_pt_detail', 'INTEREST', 'DECIMAL', 'AMOUNT', 2, '', 0, '应计利息', 1, 'HOLDING'),
  ('gainloss', '估值增值', 'HOLDING_VAL', '持仓估值与损益', 'HOLDING_VAL', 'DIRECT_COLUMN',
   'vw_tag_val_pt_detail', 'GAINLOSS', 'DECIMAL', 'AMOUNT', 2, '', 0, '估值增值', 1, 'HOLDING'),
  ('total_gl', '总损益', 'HOLDING_VAL', '持仓估值与损益', 'HOLDING_VAL', 'DIRECT_COLUMN',
   'vw_tag_val_pt_detail', 'TOTAL_GL', 'DECIMAL', 'AMOUNT', 2, '', 0, '总损益', 1, 'HOLDING'),

  -- ASSET_ATTR: dwd_ast_info
  ('sec_type', '金融产品大类', 'ASSET_ATTR', '证券与分类属性', 'ASSET_ATTR', 'DIRECT_COLUMN',
   'dwd_ast_info', 'SEC_TYPE', 'TEXT', 'TEXT', 2, '', 0, '金融产品大类', 1, 'ASSET'),
  ('sec_type2', '二级分类', 'ASSET_ATTR', '证券与分类属性', 'ASSET_ATTR', 'DIRECT_COLUMN',
   'dwd_ast_info', 'SEC_TYPE2', 'TEXT', 'TEXT', 2, '', 0, '金融产品二级分类', 1, 'ASSET'),
  ('industry_sw', '申万一级行业', 'ASSET_ATTR', '证券与分类属性', 'ASSET_ATTR', 'DIRECT_COLUMN',
   'dwd_ast_info', 'INDUSTRY_SW', 'TEXT', 'TEXT', 2, '', 0, '申万一级行业', 1, 'ASSET'),
  ('industry_zz', '中债主体行业', 'ASSET_ATTR', '证券与分类属性', 'ASSET_ATTR', 'DIRECT_COLUMN',
   'dwd_ast_info', 'INDUSTRY_ZZ', 'TEXT', 'TEXT', 2, '', 0, '中债主体行业', 1, 'ASSET'),
  ('customer_name', '发行人名称', 'ASSET_ATTR', '证券与分类属性', 'ASSET_ATTR', 'DIRECT_COLUMN',
   'dwd_ast_info', 'CUSTOMER_NAME', 'TEXT', 'TEXT', 2, '', 0, '发行人名称', 1, 'ASSET'),
  ('trade_market', '交易场所', 'ASSET_ATTR', '证券与分类属性', 'ASSET_ATTR', 'DIRECT_COLUMN',
   'dwd_ast_info', 'TRADE_MARKET', 'TEXT', 'TEXT', 2, '', 0, '交易场所', 1, 'ASSET'),
  ('asset_vdate', '起息日', 'ASSET_ATTR', '证券与分类属性', 'ASSET_ATTR', 'DIRECT_COLUMN',
   'dwd_ast_info', 'VDATE', 'DATE', 'DATE', 2, '', 0, '证券起息日', 1, 'ASSET'),
  ('asset_mdate', '到期日', 'ASSET_ATTR', '证券与分类属性', 'ASSET_ATTR', 'DIRECT_COLUMN',
   'dwd_ast_info', 'MDATE', 'DATE', 'DATE', 2, '', 0, '证券到期日', 1, 'ASSET'),
  ('rate', '票面利率', 'ASSET_ATTR', '证券与分类属性', 'ASSET_ATTR', 'DIRECT_COLUMN',
   'dwd_ast_info', 'RATE', 'DECIMAL', 'PERCENT', 2, '', 0, '票面利率', 1, 'ASSET');

-- 2. meta_module_metric 准入：全部 24 个指标挂载到 holding 模块
INSERT IGNORE INTO meta_module_metric
  (module_key, metric_code, default_visible, default_trend, sort_order, enabled)
VALUES
  ('holding', 'penetrate_type', 0, 0, 1, 1),
  ('holding', 'account_class_type', 0, 0, 2, 1),
  ('holding', 'plan_ast_name', 0, 0, 3, 1),
  ('holding', 'plan_ast_manager_name', 0, 0, 4, 1),
  ('holding', 'currency', 0, 0, 5, 1),
  ('holding', 'holding_amount', 0, 0, 6, 1),
  ('holding', 'full_mv', 0, 0, 7, 1),
  ('holding', 'net_mv', 0, 0, 8, 1),
  ('holding', 'full_cost', 0, 0, 9, 1),
  ('holding', 'net_cost', 0, 0, 10, 1),
  ('holding', 'full_price', 0, 0, 11, 1),
  ('holding', 'net_price', 0, 0, 12, 1),
  ('holding', 'interest', 0, 0, 13, 1),
  ('holding', 'gainloss', 0, 0, 14, 1),
  ('holding', 'total_gl', 0, 0, 15, 1),
  ('holding', 'sec_type', 0, 0, 16, 1),
  ('holding', 'sec_type2', 0, 0, 17, 1),
  ('holding', 'industry_sw', 0, 0, 18, 1),
  ('holding', 'industry_zz', 0, 0, 19, 1),
  ('holding', 'customer_name', 0, 0, 20, 1),
  ('holding', 'trade_market', 0, 0, 21, 1),
  ('holding', 'asset_vdate', 0, 0, 22, 1),
  ('holding', 'asset_mdate', 0, 0, 23, 1),
  ('holding', 'rate', 0, 0, 24, 1);

-- 3. 2 套 holding SYSTEM 模板（按 module+scope+template_name 幂等插入）
INSERT INTO user_metric_template
  (module_key, template_name, scope, owner_user_id, is_system_default,
   metric_codes_json, trend_metric_codes_json)
SELECT 'holding', '持仓核心明细', 'SYSTEM', NULL, 1,
       '["sec_type","account_class_type","penetrate_type","holding_amount","full_mv","full_cost","gainloss","total_gl"]',
       '[]'
FROM DUAL
WHERE NOT EXISTS (
  SELECT 1 FROM user_metric_template
  WHERE module_key = 'holding' AND scope = 'SYSTEM' AND template_name = '持仓核心明细'
);

INSERT INTO user_metric_template
  (module_key, template_name, scope, owner_user_id, is_system_default,
   metric_codes_json, trend_metric_codes_json)
SELECT 'holding', '持仓与证券属性全览', 'SYSTEM', NULL, 0,
       '["sec_type","sec_type2","industry_sw","industry_zz","customer_name","trade_market","asset_vdate","asset_mdate","rate","penetrate_type","account_class_type","plan_ast_name","plan_ast_manager_name","currency","holding_amount","full_mv","net_mv","full_cost","net_cost","full_price","net_price","interest","gainloss","total_gl"]',
       '[]'
FROM DUAL
WHERE NOT EXISTS (
  SELECT 1 FROM user_metric_template
  WHERE module_key = 'holding' AND scope = 'SYSTEM' AND template_name = '持仓与证券属性全览'
);
