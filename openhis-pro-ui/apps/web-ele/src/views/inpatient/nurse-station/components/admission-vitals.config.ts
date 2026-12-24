/**
 * 入院体征卡院点展示开关。
 *
 * 产品/院点默认不展示呼吸、不单独拆中医诊断。
 * 院点 override 为 true。
 *
 * 须以 `#/views/inpatient/nurse-station/components/admission-vitals.config` 导入。
 */
export const SHOW_ADMISSION_RESPIRATORY = false;

/** 是否单独展示中医诊断行（入院诊断改为只显示西医）。 */
export const SHOW_ADMISSION_TCM_DIAGNOSIS = false;
