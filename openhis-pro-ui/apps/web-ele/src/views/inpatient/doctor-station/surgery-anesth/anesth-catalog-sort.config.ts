/**
 * 麻醉选品：项目编码 → 置顶排序号（越小越靠前）。
 *
 * 主线为空。院点在
 * `projects/project-H\{code\}/overrides/…`
 * 写入常用主项顺序。
 *
 * 须以 `#/views/inpatient/doctor-station/surgery-anesth/anesth-catalog-sort.config` 导入。
 */
export const ANESTH_CATALOG_BUS_NO_SORT_PRIORITY: Record<string, number> = {};
