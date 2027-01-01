import type { NumericInput } from '@/core/format';

/** 产品总览单日指标 DTO（与 OverviewSummaryDto 1:1 对齐）。 */
export interface OverviewSummaryDto {
  portId: string;
  validDate: string | null;
  nav: NumericInput;
  ljNav: NumericInput;
  netAsset: NumericInput;
  totalAsset: NumericInput;
  totalLiability: NumericInput;
  shares: NumericInput;
  leverRatio: NumericInput;
  ccy: string | null;
}

/** 净值序列单点 DTO（与 NavPointDto 1:1 对齐）。 */
export interface NavPointDto {
  validDate: string | null;
  nav: NumericInput;
  ljNav: NumericInput;
  netAsset: NumericInput;
}
