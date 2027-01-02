-- Risk Analytics MVP - Phase 4A Task 1
-- RBAC 双角色种子 + sys_dict 结构迁移与码值种子 + meta_metric.dict_type 迁移回填
-- 幂等脚本：可重复执行（幂等键：INSERT ... ON DUPLICATE KEY UPDATE / INSERT IGNORE / INFORMATION_SCHEMA 守卫迁移）
SET NAMES utf8mb4;

USE risk_mvp;

-- ============================================================
-- 1. 账号种子：tester(ADMIN) 与 analyst(USER)，密码均为 Risk@123456
-- ============================================================
INSERT INTO sys_user (username, password_hash, real_name, role_code, data_scope, status)
VALUES (
  'tester',
  '$2a$10$rMd43/dh3kkmo7iUXv4GjOJAOO0yRy46AFZS1m2YnIKAbyA03SHFW',
  '测试用户',
  'ADMIN',
  'ALL',
  1
)
ON DUPLICATE KEY UPDATE role_code = 'ADMIN', status = 1;

INSERT INTO sys_user (username, password_hash, real_name, role_code, data_scope, status)
VALUES (
  'analyst',
  '$2a$10$rMd43/dh3kkmo7iUXv4GjOJAOO0yRy46AFZS1m2YnIKAbyA03SHFW',
  '分析用户',
  'USER',
  'CUSTOM',
  1
)
ON DUPLICATE KEY UPDATE role_code = 'USER', data_scope = 'CUSTOM', status = 1;

-- analyst 授权测试组合（CK dwd_ptl_info 中的常驻测试组合）
INSERT IGNORE INTO sys_user_portfolio (user_id, port_id)
SELECT u.id, seed.port_id
FROM sys_user u
JOIN (
  SELECT '0000000' AS port_id UNION ALL
  SELECT '0900099C93'
) seed ON seed.port_id IS NOT NULL
WHERE u.username = 'analyst';

-- ============================================================
-- 2. sys_dict 结构迁移与建表
--    目标结构：id, dict_type, dict_code, dict_label, sort_order, enabled, remark, updated_at
--    唯一索引 (dict_type, dict_code)
-- ============================================================
CREATE TABLE IF NOT EXISTS sys_dict (
  id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
  dict_type VARCHAR(64) NOT NULL COMMENT '字典类型',
  dict_code VARCHAR(64) NOT NULL COMMENT '字典项编码',
  dict_label VARCHAR(128) NOT NULL COMMENT '字典项名称',
  sort_order INT NOT NULL DEFAULT 0 COMMENT '排序',
  enabled TINYINT NOT NULL DEFAULT 1 COMMENT '状态: 1启用 0停用',
  remark VARCHAR(256) DEFAULT NULL COMMENT '备注',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_type_code (dict_type, dict_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='静态字典';

-- 旧结构（item_code/item_label/status）守卫迁移到新结构；新表已就位时跳过
SET @legacy_dict := (
  SELECT COUNT(*)
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'sys_dict'
    AND COLUMN_NAME = 'item_code'
);
SET @migrate_dict_ddl = IF(
  @legacy_dict > 0,
  CONCAT(
    'ALTER TABLE sys_dict ',
    'CHANGE COLUMN item_code dict_code VARCHAR(64) NOT NULL COMMENT ''字典项编码'', ',
    'CHANGE COLUMN item_label dict_label VARCHAR(128) NOT NULL COMMENT ''字典项名称'', ',
    'CHANGE COLUMN status enabled TINYINT NOT NULL DEFAULT 1 COMMENT ''状态: 1启用 0停用'', ',
    'ADD COLUMN remark VARCHAR(256) DEFAULT NULL COMMENT ''备注'' AFTER enabled, ',
    'ADD COLUMN updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT ''更新时间'' AFTER remark'
  ),
  'SELECT 1'
);
PREPARE migrate_dict_stmt FROM @migrate_dict_ddl;
EXECUTE migrate_dict_stmt;
DEALLOCATE PREPARE migrate_dict_stmt;

-- ============================================================
-- 3. sys_dict 首批金融高频码值种子（ON DUPLICATE KEY UPDATE 幂等）
--    码值标签来源：源端静态数据字典（tm_sttc_datadict）
-- ============================================================
INSERT INTO sys_dict (dict_type, dict_code, dict_label, sort_order, enabled, remark)
VALUES
  -- 交易方向 TRAN_SIDE（数据中以 T 开头为资产交易方向）
  ('TRAN_SIDE', 'T01', '买入', 1, 1, '交易方向'),
  ('TRAN_SIDE', 'T02', '卖出', 2, 1, '交易方向'),
  ('TRAN_SIDE', 'T03', '行权-回售', 3, 1, '交易方向'),
  ('TRAN_SIDE', 'T04', '申购', 4, 1, '交易方向'),
  ('TRAN_SIDE', 'T05', '申购确认', 5, 1, '交易方向'),
  ('TRAN_SIDE', 'T06', '赎回', 6, 1, '交易方向'),
  ('TRAN_SIDE', 'T07', '到期', 7, 1, '交易方向'),
  ('TRAN_SIDE', 'T08', '还本', 8, 1, '交易方向'),
  ('TRAN_SIDE', 'T09', '收息', 9, 1, '交易方向'),
  ('TRAN_SIDE', 'T11', '现金分红', 11, 1, '交易方向'),
  ('TRAN_SIDE', 'T12', '红利再投', 12, 1, '交易方向'),
  ('TRAN_SIDE', 'T13', '除权登记', 13, 1, '交易方向'),
  ('TRAN_SIDE', 'T14', '外汇即期', 14, 1, '交易方向'),
  ('TRAN_SIDE', 'T15', '外汇远期', 15, 1, '交易方向'),
  ('TRAN_SIDE', 'T16', '外汇掉期', 16, 1, '交易方向'),
  ('TRAN_SIDE', 'T17', '利率互换', 17, 1, '交易方向'),
  ('TRAN_SIDE', 'T18', '认购确认', 18, 1, '交易方向'),
  ('TRAN_SIDE', 'T19', '赎回确认', 19, 1, '交易方向'),
  ('TRAN_SIDE', 'T20', '转入', 20, 1, '交易方向'),
  ('TRAN_SIDE', 'T21', '转出', 21, 1, '交易方向'),
  ('TRAN_SIDE', 'T22', '收息到账', 22, 1, '交易方向'),
  ('TRAN_SIDE', 'T23', '还本到账', 23, 1, '交易方向'),
  ('TRAN_SIDE', 'T24', '赎回到账', 24, 1, '交易方向'),
  ('TRAN_SIDE', 'T35', '资产重分类', 35, 1, '交易方向'),
  ('TRAN_SIDE', 'T38', '提前支取', 38, 1, '交易方向'),
  ('TRAN_SIDE', 'T45', '付息', 45, 1, '交易方向'),
  ('TRAN_SIDE', 'T52', '认购', 52, 1, '交易方向'),
  ('TRAN_SIDE', 'T71', '本金逾期转回', 71, 1, '交易方向'),
  ('TRAN_SIDE', 'T98', '收取', 98, 1, '交易方向'),
  ('TRAN_SIDE', 'T99', '支付', 99, 1, '交易方向'),
  ('TRAN_SIDE', 'HK01', '银证转账', 101, 1, '交易方向'),
  ('TRAN_SIDE', 'HK02', '证银转账', 102, 1, '交易方向'),
  -- 交易场所 TRADE_MARKET
  ('TRADE_MARKET', '01', '银行间', 1, 1, '交易场所'),
  ('TRADE_MARKET', '03', '上海证券交易所', 3, 1, '交易场所'),
  ('TRADE_MARKET', '04', '深圳证券交易所', 4, 1, '交易场所'),
  ('TRADE_MARKET', '09', 'OTC场外', 9, 1, '交易场所'),
  ('TRADE_MARKET', '13', '上海期货交易所', 13, 1, '交易场所'),
  ('TRADE_MARKET', '60', '中国金融期货交易所', 60, 1, '交易场所'),
  ('TRADE_MARKET', '99', '其他', 99, 1, '交易场所'),
  -- 币种 CUR_CODE（含源端数值码 1/2/3 与标准字母码）
  ('CUR_CODE', 'CNY', '人民币', 1, 1, '币种'),
  ('CUR_CODE', 'USD', '美元', 2, 1, '币种'),
  ('CUR_CODE', 'HKD', '港币', 3, 1, '币种'),
  ('CUR_CODE', 'EUR', '欧元', 4, 1, '币种'),
  ('CUR_CODE', 'JPY', '日元', 5, 1, '币种'),
  ('CUR_CODE', '1', '人民币(CNY)', 21, 1, '币种(源端数值码)'),
  ('CUR_CODE', '2', '港元(HKD)', 22, 1, '币种(源端数值码)'),
  ('CUR_CODE', '3', '美元(USD)', 23, 1, '币种(源端数值码)'),
  -- 会计分类 ACCOUNT_CLASS_TYPE
  ('ACCOUNT_CLASS_TYPE', 'AC', '摊余成本类', 1, 1, '会计分类'),
  ('ACCOUNT_CLASS_TYPE', 'FVOCI', '公允价值变动计入其他综合收益', 2, 1, '会计分类'),
  ('ACCOUNT_CLASS_TYPE', 'FVTPL', '公允价值变动计入当期损益', 3, 1, '会计分类'),
  ('ACCOUNT_CLASS_TYPE', 'SELL', '卖空', 4, 1, '会计分类'),
  -- 穿透类型 PENETRATE_TYPE
  ('PENETRATE_TYPE', '00', '直投不可穿透', 1, 1, '穿透类型'),
  ('PENETRATE_TYPE', '01', '直投自主专户', 2, 1, '穿透类型'),
  ('PENETRATE_TYPE', '02', '直投委外专户', 3, 1, '穿透类型'),
  ('PENETRATE_TYPE', '11', '自主专户穿透', 4, 1, '穿透类型'),
  ('PENETRATE_TYPE', '12', '委外专户穿透', 5, 1, '穿透类型'),
  -- 是否撤销 IS_CANCEL
  ('IS_CANCEL', '0', '正常', 1, 1, '是否撤销'),
  ('IS_CANCEL', 'N', '正常', 2, 1, '是否撤销'),
  ('IS_CANCEL', '1', '已撤销', 3, 1, '是否撤销'),
  ('IS_CANCEL', 'Y', '已撤销', 4, 1, '是否撤销')
ON DUPLICATE KEY UPDATE
  dict_label = VALUES(dict_label),
  sort_order = VALUES(sort_order),
  enabled = VALUES(enabled),
  remark = VALUES(remark);

-- ============================================================
-- 4. meta_metric 幂等新增可空列 dict_type 并回填码值类指标
-- ============================================================
SET @metric_dict_col := (
  SELECT COUNT(*)
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'meta_metric'
    AND COLUMN_NAME = 'dict_type'
);
SET @metric_dict_ddl = IF(
  @metric_dict_col = 0,
  'ALTER TABLE meta_metric ADD COLUMN dict_type VARCHAR(64) DEFAULT NULL COMMENT ''字典类型(关联 sys_dict.dict_type)'' AFTER unit',
  'SELECT 1'
);
PREPARE metric_dict_stmt FROM @metric_dict_ddl;
EXECUTE metric_dict_stmt;
DEALLOCATE PREPARE metric_dict_stmt;

UPDATE meta_metric SET dict_type = 'TRAN_SIDE' WHERE metric_code = 'tran_side';
UPDATE meta_metric SET dict_type = 'TRADE_MARKET' WHERE metric_code IN ('trade_market', 'trade_market_trd');
UPDATE meta_metric SET dict_type = 'CUR_CODE' WHERE metric_code IN ('cur_code', 'currency');
UPDATE meta_metric SET dict_type = 'ACCOUNT_CLASS_TYPE' WHERE metric_code = 'account_class_type';
UPDATE meta_metric SET dict_type = 'PENETRATE_TYPE' WHERE metric_code = 'penetrate_type';
UPDATE meta_metric SET dict_type = 'IS_CANCEL' WHERE metric_code = 'is_cancel';
