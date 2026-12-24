import type { EmrMetadataField } from '#/emr-canvas/constants/emr-metadata';

/** 选项类元数据落纸面的展示方式（定义层不区分；插入默认下拉，右键可改） */
export type MetaChoiceDisplay = 'select' | 'checkbox';

/** 是否为选项类字段（select / multi_select，或已配静态选项） */
export function isMetaChoiceField(field: Pick<EmrMetadataField, 'controlType' | 'options'>): boolean {
  const controlType = String(field.controlType ?? '')
    .trim()
    .toLowerCase();
  if (controlType === 'select' || controlType === 'multi_select') return true;
  return Array.isArray(field.options) && field.options.length > 0;
}
