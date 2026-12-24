/**
 * 住院医生站是否展示「手术申请」入口（手术 Tab + 医嘱快捷「手术申请」）。
 *
 * 主线默认开启。院点走嘱托形式手术时，在
 * `projects/project-H\{code\}/overrides/…`
 * 覆盖为 false。
 * 与 {@link INPATIENT_SURGERY_ANESTH_ENABLED} 解耦：关本开关不藏麻醉 Tab。
 * 须以 `#/views/inpatient/surgery-anesth/inpatient-surgery-apply.config` 导入。
 */
export const INPATIENT_SURGERY_APPLY_FORM_ENABLED = true;
