/**
 * 工作台经营概览视图模型（图表组件用）。
 */

export type WorkbenchOpsScope = 'inpatient' | 'outpatient';

export interface WorkbenchOpsTrendPoint {
  label: string;
  value: number;
  /** 业务日 YYYY-MM-DD，供点击跳转。 */
  bizDate?: string;
}

export interface WorkbenchOpsSlice {
  name: string;
  value: number;
  /** 费用大类 code，供点击跳转。 */
  categoryCode?: string;
}

export interface WorkbenchOpsChartBundle {
  volumeTrend: WorkbenchOpsTrendPoint[];
  incomeTrend: WorkbenchOpsTrendPoint[];
  composition: WorkbenchOpsSlice[];
  todayVolume: number;
  /** 今日收入（万元，展示用）。 */
  todayIncome: number;
  volumeUnit: string;
  incomeUnit: string;
  volumeTitle: string;
  incomeTitle: string;
  compositionTitle: string;
  /** 趋势窗起日 YYYY-MM-DD。 */
  dateFrom?: string;
  /** 趋势窗止日 YYYY-MM-DD（今日）。 */
  dateTo?: string;
}

/** 空数据包（接口失败或加载中占位）。 */
export function createEmptyWorkbenchOpsChartBundle(
  scope: WorkbenchOpsScope,
): WorkbenchOpsChartBundle {
  const outpatient = scope === 'outpatient';
  return {
    volumeTitle: outpatient ? '门诊量' : '住院人次',
    incomeTitle: outpatient ? '门诊收入' : '住院收入',
    compositionTitle: outpatient ? '门诊收入构成' : '住院收入构成',
    volumeUnit: '人次',
    incomeUnit: '万元',
    todayVolume: 0,
    todayIncome: 0,
    volumeTrend: [],
    incomeTrend: [],
    composition: [],
    dateFrom: undefined,
    dateTo: undefined,
  };
}
