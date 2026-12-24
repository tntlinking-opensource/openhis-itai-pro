/**
 * 住院护士站：医嘱执行 / 校对列表「医技进度」与「执行科室」展示。
 *
 * 产品默认均 true（与医生站 BR-IP-ORD-038 同口径）。
 * 院点 override：不展示医技是否执行，也不展示执行科室列/扩展行科室名。
 *
 * 须以 `#/views/inpatient/nurse-station/nurse-station-tech-execution-progress.config` 导入。
 */
export const NURSE_STATION_SHOW_TECH_EXECUTION_PROGRESS = true;

/** 护士站医嘱执行是否展示「执行科室」列，以及扩展行中的执行科室名。 */
export const NURSE_STATION_SHOW_EXECUTION_DEPT = true;
