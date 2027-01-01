-- Risk Analytics MVP - Phase 3E Task 1: trade 模块首批 TRADE 粒度指标、ASSET 复用授权与 3 套 SYSTEM 模板（幂等）
-- 注：overview/holding 已占用 vdate/mdate/full_price/net_price 等全局指标编码，
--     交易净价/交易全价沿用 asset_vdate/asset_mdate 先例使用 trade_net_price/trade_full_price 避免主键冲突
SET NAMES utf8mb4;

USE risk_mvp;

-- 1. trade 首批 23 个 TRADE 粒度精选指标（全部 trend_capable = 0，source_table = dwd_trn_trade）
INSERT IGNORE INTO meta_metric
  (metric_code, metric_name, category_code, category_name, source_group, metric_kind,
   source_table, source_column, value_type, format_type, decimal_places, unit,
   trend_capable, description, status, entity_grain)
VALUES
  -- TRADE_BASIC: 交易核心
  ('trade_id', '交易号', 'TRADE_BASIC', '交易核心', 'TRADE_BASIC', 'DIRECT_COLUMN',
   'dwd_trn_trade', 'TRADE_ID', 'TEXT', 'TEXT', 2, '', 0, '交易流水号', 1, 'TRADE'),
  ('settle_date', '结算日期', 'TRADE_BASIC', '交易核心', 'TRADE_BASIC', 'DIRECT_COLUMN',
   'dwd_trn_trade', 'SETTLE_DATE', 'DATE', 'DATE', 2, '', 0, '交易结算日期', 1, 'TRADE'),
  ('tran_side', '交易方向', 'TRADE_BASIC', '交易核心', 'TRADE_BASIC', 'DIRECT_COLUMN',
   'dwd_trn_trade', 'TRAN_SIDE', 'TEXT', 'TEXT', 2, '', 0, '交易方向码值', 1, 'TRADE'),
  ('trade_market_trd', '交易场所', 'TRADE_BASIC', '交易核心', 'TRADE_BASIC', 'DIRECT_COLUMN',
   'dwd_trn_trade', 'TRADE_MARKET', 'TEXT', 'TEXT', 2, '', 0, '交易场所码值（交易表）', 1, 'TRADE'),
  ('cur_code', '币种', 'TRADE_BASIC', '交易核心', 'TRADE_BASIC', 'DIRECT_COLUMN',
   'dwd_trn_trade', 'CUR_CODE', 'TEXT', 'TEXT', 2, '', 0, '交易币种', 1, 'TRADE'),
  ('counter_party', '交易对手', 'TRADE_BASIC', '交易核心', 'TRADE_BASIC', 'DIRECT_COLUMN',
   'dwd_trn_trade', 'COUNTER_PARTY', 'TEXT', 'TEXT', 2, '', 0, '交易对手方', 1, 'TRADE'),
  ('trader_name', '交易员', 'TRADE_BASIC', '交易核心', 'TRADE_BASIC', 'DIRECT_COLUMN',
   'dwd_trn_trade', 'TRADER_NAME', 'TEXT', 'TEXT', 2, '', 0, '交易员姓名', 1, 'TRADE'),
  ('is_cancel', '是否撤销', 'TRADE_BASIC', '交易核心', 'TRADE_BASIC', 'DIRECT_COLUMN',
   'dwd_trn_trade', 'IS_CANCEL', 'TEXT', 'TEXT', 2, '', 0, '是否撤销记录', 1, 'TRADE'),

  -- TRADE_EXEC: 成交与价格
  ('long_quantity', '交易数量', 'TRADE_EXEC', '成交与价格', 'TRADE_EXEC', 'DIRECT_COLUMN',
   'dwd_trn_trade', 'LONG_QUANTITY', 'DECIMAL', 'NUMBER', 2, '', 0, '交易数量', 1, 'TRADE'),
  ('trade_net_price', '交易净价', 'TRADE_EXEC', '成交与价格', 'TRADE_EXEC', 'DIRECT_COLUMN',
   'dwd_trn_trade', 'NET_PRICE', 'DECIMAL', 'NAV', 4, '', 0, '交易净价', 1, 'TRADE'),
  ('trade_full_price', '交易全价', 'TRADE_EXEC', '成交与价格', 'TRADE_EXEC', 'DIRECT_COLUMN',
   'dwd_trn_trade', 'FULL_PRICE', 'DECIMAL', 'NAV', 4, '', 0, '交易全价', 1, 'TRADE'),
  ('price_yield', '成交收益率', 'TRADE_EXEC', '成交与价格', 'TRADE_EXEC', 'DIRECT_COLUMN',
   'dwd_trn_trade', 'PRICE_YIELD', 'DECIMAL', 'PERCENT', 4, '', 0, '成交收益率', 1, 'TRADE'),
  ('long_principal', '交易本金', 'TRADE_EXEC', '成交与价格', 'TRADE_EXEC', 'DIRECT_COLUMN',
   'dwd_trn_trade', 'LONG_PRINCIPAL', 'DECIMAL', 'AMOUNT', 2, '', 0, '交易本金', 1, 'TRADE'),
  ('long_interest', '交易计提利息', 'TRADE_EXEC', '成交与价格', 'TRADE_EXEC', 'DIRECT_COLUMN',
   'dwd_trn_trade', 'LONG_INTEREST', 'DECIMAL', 'AMOUNT', 2, '', 0, '交易计提利息', 1, 'TRADE'),
  ('long_amount', '交易金额', 'TRADE_EXEC', '成交与价格', 'TRADE_EXEC', 'DIRECT_COLUMN',
   'dwd_trn_trade', 'LONG_AMOUNT', 'DECIMAL', 'AMOUNT', 2, '', 0, '交易金额（LONG_AMOUNT）', 1, 'TRADE'),
  ('cprice_amt', '净价总额', 'TRADE_EXEC', '成交与价格', 'TRADE_EXEC', 'DIRECT_COLUMN',
   'dwd_trn_trade', 'CPRICE_AMT', 'DECIMAL', 'AMOUNT', 2, '', 0, '净价总额', 1, 'TRADE'),
  ('fprice_amt', '全价总额', 'TRADE_EXEC', '成交与价格', 'TRADE_EXEC', 'DIRECT_COLUMN',
   'dwd_trn_trade', 'FPRICE_AMT', 'DECIMAL', 'AMOUNT', 2, '', 0, '全价总额', 1, 'TRADE'),

  -- TRADE_FEE: 费用与税费
  ('long_tran_fee', '买入交易费用', 'TRADE_FEE', '费用与税费', 'TRADE_FEE', 'DIRECT_COLUMN',
   'dwd_trn_trade', 'LONG_TRAN_FEE', 'DECIMAL', 'AMOUNT', 2, '', 0, '买入交易费用', 1, 'TRADE'),
  ('tran_commision', '交易佣金', 'TRADE_FEE', '费用与税费', 'TRADE_FEE', 'DIRECT_COLUMN',
   'dwd_trn_trade', 'TRAN_COMMISION', 'DECIMAL', 'AMOUNT', 2, '', 0, '交易佣金', 1, 'TRADE'),
  ('f_yhs', '印花税', 'TRADE_FEE', '费用与税费', 'TRADE_FEE', 'DIRECT_COLUMN',
   'dwd_trn_trade', 'F_YHS', 'DECIMAL', 'AMOUNT', 2, '', 0, '印花税', 1, 'TRADE'),
  ('f_jsf', '经手费', 'TRADE_FEE', '费用与税费', 'TRADE_FEE', 'DIRECT_COLUMN',
   'dwd_trn_trade', 'F_JSF', 'DECIMAL', 'AMOUNT', 2, '', 0, '经手费', 1, 'TRADE'),
  ('f_ghf', '过户费', 'TRADE_FEE', '费用与税费', 'TRADE_FEE', 'DIRECT_COLUMN',
   'dwd_trn_trade', 'F_GHF', 'DECIMAL', 'AMOUNT', 2, '', 0, '过户费', 1, 'TRADE'),
  ('f_jsfwf', '结算服务费', 'TRADE_FEE', '费用与税费', 'TRADE_FEE', 'DIRECT_COLUMN',
   'dwd_trn_trade', 'F_JSFWF', 'DECIMAL', 'AMOUNT', 2, '', 0, '结算服务费', 1, 'TRADE');

-- 2. meta_module_metric 准入：23 个 TRADE 指标挂载到 trade 模块
INSERT IGNORE INTO meta_module_metric
  (module_key, metric_code, default_visible, default_trend, sort_order, enabled)
VALUES
  ('trade', 'trade_id', 0, 0, 1, 1),
  ('trade', 'settle_date', 0, 0, 2, 1),
  ('trade', 'tran_side', 0, 0, 3, 1),
  ('trade', 'trade_market_trd', 0, 0, 4, 1),
  ('trade', 'cur_code', 0, 0, 5, 1),
  ('trade', 'counter_party', 0, 0, 6, 1),
  ('trade', 'trader_name', 0, 0, 7, 1),
  ('trade', 'is_cancel', 0, 0, 8, 1),
  ('trade', 'long_quantity', 0, 0, 9, 1),
  ('trade', 'trade_net_price', 0, 0, 10, 1),
  ('trade', 'trade_full_price', 0, 0, 11, 1),
  ('trade', 'price_yield', 0, 0, 12, 1),
  ('trade', 'long_principal', 0, 0, 13, 1),
  ('trade', 'long_interest', 0, 0, 14, 1),
  ('trade', 'long_amount', 0, 0, 15, 1),
  ('trade', 'cprice_amt', 0, 0, 16, 1),
  ('trade', 'fprice_amt', 0, 0, 17, 1),
  ('trade', 'long_tran_fee', 0, 0, 18, 1),
  ('trade', 'tran_commision', 0, 0, 19, 1),
  ('trade', 'f_yhs', 0, 0, 20, 1),
  ('trade', 'f_jsf', 0, 0, 21, 1),
  ('trade', 'f_ghf', 0, 0, 22, 1),
  ('trade', 'f_jsfwf', 0, 0, 23, 1);

-- 3. Phase 3C 已入库的 ASSET 粒度证券属性指标复用授权至 trade 模块（零重复定义）
INSERT IGNORE INTO meta_module_metric
  (module_key, metric_code, default_visible, default_trend, sort_order, enabled)
VALUES
  ('trade', 'sec_type', 0, 0, 24, 1),
  ('trade', 'sec_type2', 0, 0, 25, 1),
  ('trade', 'industry_sw', 0, 0, 26, 1),
  ('trade', 'industry_zz', 0, 0, 27, 1),
  ('trade', 'customer_name', 0, 0, 28, 1),
  ('trade', 'trade_market', 0, 0, 29, 1),
  ('trade', 'asset_vdate', 0, 0, 30, 1),
  ('trade', 'asset_mdate', 0, 0, 31, 1),
  ('trade', 'rate', 0, 0, 32, 1);

-- 4. 3 套 trade SYSTEM 模板（按 module+scope+template_name 幂等插入）
INSERT INTO user_metric_template
  (module_key, template_name, scope, owner_user_id, is_system_default,
   metric_codes_json, trend_metric_codes_json)
SELECT 'trade', '标准成交明细', 'SYSTEM', NULL, 1,
       '["tran_side","sec_type","long_quantity","trade_full_price","long_amount","long_tran_fee","tran_commision","counter_party","settle_date"]',
       '[]'
FROM DUAL
WHERE NOT EXISTS (
  SELECT 1 FROM user_metric_template
  WHERE module_key = 'trade' AND scope = 'SYSTEM' AND template_name = '标准成交明细'
);

INSERT INTO user_metric_template
  (module_key, template_name, scope, owner_user_id, is_system_default,
   metric_codes_json, trend_metric_codes_json)
SELECT 'trade', '债券收益与结算', 'SYSTEM', NULL, 0,
       '["tran_side","sec_type","industry_zz","trade_net_price","trade_full_price","price_yield","long_principal","long_interest","long_amount","settle_date","counter_party"]',
       '[]'
FROM DUAL
WHERE NOT EXISTS (
  SELECT 1 FROM user_metric_template
  WHERE module_key = 'trade' AND scope = 'SYSTEM' AND template_name = '债券收益与结算'
);

INSERT INTO user_metric_template
  (module_key, template_name, scope, owner_user_id, is_system_default,
   metric_codes_json, trend_metric_codes_json)
SELECT 'trade', '税费成本拆解', 'SYSTEM', NULL, 0,
       '["tran_side","long_amount","long_tran_fee","tran_commision","f_yhs","f_jsf","f_ghf","f_jsfwf"]',
       '[]'
FROM DUAL
WHERE NOT EXISTS (
  SELECT 1 FROM user_metric_template
  WHERE module_key = 'trade' AND scope = 'SYSTEM' AND template_name = '税费成本拆解'
);
