/**
 * 工作台经营概览示意数据（联调失败时可临时对照；正式路径走接口）。
 *
 * @deprecated 生产路径以 `#/api/report/workbench-ops-overview` 为准。
 */

export type {
  WorkbenchOpsChartBundle,
  WorkbenchOpsScope,
  WorkbenchOpsSlice,
  WorkbenchOpsTrendPoint,
} from './workbench-ops-charts.types';

export { createEmptyWorkbenchOpsChartBundle } from './workbench-ops-charts.types';
