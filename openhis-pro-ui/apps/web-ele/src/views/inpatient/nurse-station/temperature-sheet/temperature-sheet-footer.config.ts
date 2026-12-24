/**
 * 体温单底部补充行与录入项（院点可经 `#/` override 本文件）。
 *
 * 产品默认：大便、小便、入量、其他、尿量、体重、身高。
 * 院点纸质单可增删行、改标签，并开关摄氧/出量/引流/过敏等录入项。
 *
 * 须以 `#/views/inpatient/nurse-station/temperature-sheet/temperature-sheet-footer.config` 导入。
 */

export type TemperatureSheetFooterSupplementField =
  | 'allergyDrug'
  | 'drainage'
  | 'height'
  | 'intake'
  | 'other'
  | 'output'
  | 'remark'
  | 'stoolCount'
  | 'urine'
  | 'urineCount'
  | 'weight';

export interface TemperatureSheetFooterSupplementRow {
  field: TemperatureSheetFooterSupplementField;
  label: string;
}

/** 底部补充指标行（除呼吸、血压、摄氧外） */
export const TEMPERATURE_SHEET_FOOTER_SUPPLEMENT_ROWS: readonly TemperatureSheetFooterSupplementRow[] =
  [
    { field: 'stoolCount', label: '大便次数' },
    { field: 'urineCount', label: '小便次数' },
    { field: 'intake', label: '总入量(ml)' },
    { field: 'other', label: '其他(ml)' },
    { field: 'urine', label: '尿量(ml)' },
    { field: 'weight', label: '体重(kg)' },
    { field: 'height', label: '身高(cm)' },
  ];

/** 前一日统计归属的补充项：录入日 D 的 22:00 槽保存，底部展示在 D-1 列 */
export const TEMPERATURE_SHEET_PREVIOUS_DAY_SUPPLEMENT_FIELDS: readonly TemperatureSheetFooterSupplementField[] =
  ['stoolCount', 'urineCount', 'intake', 'other', 'urine'];

/** 纸面「呼吸」行标签 */
export const TEMPERATURE_SHEET_FOOTER_RESP_LABEL = '呼吸(次/分)';

/** 纸面「血压」行标签 */
export const TEMPERATURE_SHEET_FOOTER_BP_LABEL = '血压(mmHg)';

/** 纸面「摄氧%」行标签（仅 SHOW_OXYGEN_PCT 时展示） */
export const TEMPERATURE_SHEET_FOOTER_OXYGEN_PCT_LABEL = '摄氧%';

/** 录入区是否展示摄氧%（按时点，与呼吸同槽） */
export const TEMPERATURE_SHEET_SHOW_OXYGEN_PCT_INPUT = false;

/** 录入区是否展示引流量 */
export const TEMPERATURE_SHEET_SHOW_DRAINAGE_INPUT = false;

/** 录入区是否展示过敏药物 */
export const TEMPERATURE_SHEET_SHOW_ALLERGY_DRUG_INPUT = false;

/** 录入区是否展示备注（院点；主线用「其他」） */
export const TEMPERATURE_SHEET_SHOW_REMARK_INPUT = false;

/** 录入区是否展示其他(ml) */
export const TEMPERATURE_SHEET_SHOW_OTHER_INPUT = true;

/** 录入区是否展示总出量 */
export const TEMPERATURE_SHEET_SHOW_OUTPUT_INPUT = false;

/** 录入区是否展示尿量(ml) */
export const TEMPERATURE_SHEET_SHOW_URINE_VOL_INPUT = true;

/** 录入区是否展示腹围 */
export const TEMPERATURE_SHEET_SHOW_WAIST_INPUT = true;

/** 补充录入项短标签（抽屉/批量行；未出现在底部行的项也走这里） */
export const TEMPERATURE_SHEET_EXTRA_INPUT_LABELS: Record<
  TemperatureSheetFooterSupplementField | 'waist',
  string
> = {
  allergyDrug: '过敏药物',
  drainage: '引流量',
  height: '身高',
  intake: '入量',
  other: '其他',
  output: '总出量',
  remark: '备注',
  stoolCount: '大便次数',
  urine: '尿量',
  urineCount: '小便次数',
  waist: '腹围',
  weight: '体重',
};

/** 补充录入项后缀；空串表示不展示 suffix */
export const TEMPERATURE_SHEET_EXTRA_INPUT_SUFFIXES: Record<
  TemperatureSheetFooterSupplementField | 'waist',
  string
> = {
  allergyDrug: '',
  drainage: 'ml',
  height: 'cm',
  intake: 'ml',
  other: 'ml',
  output: 'ml',
  remark: '',
  stoolCount: '次',
  urine: 'ml',
  urineCount: '次',
  waist: 'cm',
  weight: 'kg',
};

/** 拼接前一日统计项名称，供录入区提示 */
export function resolveTemperatureSheetPreviousDayTipNames(): string {
  const labelByField = new Map<string, string>(
    TEMPERATURE_SHEET_FOOTER_SUPPLEMENT_ROWS.map((row) => [row.field, row.label]),
  );
  const names: string[] = [];
  for (const field of TEMPERATURE_SHEET_PREVIOUS_DAY_SUPPLEMENT_FIELDS) {
    const label = labelByField.get(field) ?? TEMPERATURE_SHEET_EXTRA_INPUT_LABELS[field];
    if (!label) {
      continue;
    }
    names.push(label);
  }
  return names.join('、');
}
