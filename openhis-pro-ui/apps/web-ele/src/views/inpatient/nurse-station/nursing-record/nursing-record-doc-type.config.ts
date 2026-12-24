/**
 * 护理单据类型开关（产品默认关闭）。
 *
 * <p>院点以同名路径 override；须用 {@code #/views/inpatient/nurse-station/nursing-record/nursing-record-doc-type.config} 导入。</p>
 * <p>评估 / 血糖等院点专属纸面不落产品仓，由院点 override 整页（如博德 index）承载。</p>
 */

/** 是否展示护理子单据类型下拉。 */
export const NURSING_RECORD_DOC_TYPE_SWITCH_ENABLED = false;

/** 下拉选项（code 须与后台 NursingDocKindEnum 一致）；产品默认可空。 */
export const NURSING_RECORD_DOC_TYPE_OPTIONS: Array<{ code: string; label: string }> = [];
