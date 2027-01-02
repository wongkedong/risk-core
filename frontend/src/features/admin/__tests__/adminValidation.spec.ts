import { describe, expect, it } from 'vitest';
import type { CkColumnInfoDto, SaveAdminMetricPayload, SaveSystemTemplatePayload } from '../types';
import {
  allowedModulesForGrain,
  pruneModuleKeys,
  suggestFromColumn,
  validateMetricForm,
  validateSystemTemplateForm,
} from '../adminValidation';

function metricForm(overrides: Partial<SaveAdminMetricPayload> = {}): SaveAdminMetricPayload {
  return {
    metricCode: 'nav_new',
    metricName: '单位净值',
    categoryCode: 'C1',
    categoryName: '净值',
    sourceGroup: 'G',
    metricKind: 'DIRECT_COLUMN',
    sourceTable: 'dwd_val_summary',
    sourceColumn: 'NAV',
    valueType: 'DECIMAL',
    entityGrain: 'PORTFOLIO',
    dictType: null,
    formatType: 'NAV',
    decimalPlaces: 4,
    unit: '',
    trendCapable: 1,
    description: '',
    status: 1,
    moduleKeys: ['overview'],
    ...overrides,
  };
}

function templateForm(overrides: Partial<SaveSystemTemplatePayload> = {}): SaveSystemTemplatePayload {
  return {
    moduleKey: 'trade',
    templateName: '交易默认模板',
    metricCodes: ['tran_side', 'long_amount'],
    trendMetricCodes: ['long_amount'],
    isSystemDefault: 1,
    ...overrides,
  };
}

describe('features/admin/adminValidation 粒度模块映射', () => {
  it('allowedModulesForGrain 与后端白名单一致', () => {
    expect(allowedModulesForGrain('PORTFOLIO')).toEqual(['overview']);
    expect(allowedModulesForGrain('HOLDING')).toEqual(['holding']);
    expect(allowedModulesForGrain('TRADE')).toEqual(['trade']);
    expect(allowedModulesForGrain('ASSET')).toEqual(['holding', 'trade']);
    expect(allowedModulesForGrain('UNKNOWN')).toEqual([]);
    expect(allowedModulesForGrain(null)).toEqual([]);
  });

  it('pruneModuleKeys 剔除不兼容模块并保留合法项', () => {
    expect(pruneModuleKeys(['overview', 'holding'], 'ASSET')).toEqual(['holding']);
    expect(pruneModuleKeys(['overview', 'trade'], 'TRADE')).toEqual(['trade']);
    expect(pruneModuleKeys(['overview'], 'PORTFOLIO')).toEqual(['overview']);
    expect(pruneModuleKeys(['overview', 'trade'], null)).toEqual([]);
  });
});

describe('features/admin/adminValidation 列建议与表单校验', () => {
  it('suggestFromColumn 按 CK 类型推荐名称、格式与取值类型', () => {
    const decimal: CkColumnInfoDto = {
      columnName: 'FULL_MV', dataType: 'Decimal(20, 4)', comment: ' 全价市值 ', registered: false,
    };
    expect(suggestFromColumn(decimal)).toEqual({
      metricName: '全价市值', formatType: 'NUMBER', valueType: 'DECIMAL',
    });

    const date: CkColumnInfoDto = {
      columnName: 'VALID_DATE', dataType: 'Date', comment: null, registered: false,
    };
    expect(suggestFromColumn(date)).toEqual({
      metricName: '', formatType: 'DATE', valueType: 'DATE',
    });

    const text: CkColumnInfoDto = {
      columnName: 'TRAN_SIDE', dataType: 'String', comment: '交易方向', registered: true,
    };
    expect(suggestFromColumn(text)).toEqual({
      metricName: '交易方向', formatType: 'TEXT', valueType: 'TEXT',
    });
    expect(suggestFromColumn(null)).toEqual({
      metricName: '', formatType: 'TEXT', valueType: 'TEXT',
    });
  });

  it('validateMetricForm 拦截编码、必填与直连列缺失', () => {
    expect(validateMetricForm(metricForm())).toBeNull();
    expect(validateMetricForm(metricForm({ metricCode: 'Bad_Code' })))
      .toBe('指标编码必须为小写字母开头的字母数字下划线');
    expect(validateMetricForm(metricForm({ metricName: ' ' }))).toBe('指标名称不能为空');
    expect(validateMetricForm(metricForm({ categoryCode: '' }))).toBe('类别编码与类别名称不能为空');
    expect(validateMetricForm(metricForm({ sourceColumn: '' })))
      .toBe('直连列指标必须选择来源表与物理列');
    expect(validateMetricForm(metricForm({ entityGrain: 'WRONG' }))).toBe('实体粒度非法');
    expect(validateMetricForm(metricForm({ metricKind: 'COMPUTED', sourceTable: '', sourceColumn: '' })))
      .toBeNull();
  });

  it('validateSystemTemplateForm 拦截空列与非法趋势列', () => {
    expect(validateSystemTemplateForm(templateForm())).toBeNull();
    expect(validateSystemTemplateForm(templateForm({ templateName: '' })))
      .toBe('模板名称长度必须在 1~64 字符之间');
    expect(validateSystemTemplateForm(templateForm({ metricCodes: [] })))
      .toBe('至少勾选 1 个展示指标');
    expect(validateSystemTemplateForm(templateForm({ trendMetricCodes: ['sec_type'] })))
      .toBe('默认走势列必须是展示列的子集');
  });
});
