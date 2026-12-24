import type { IEditorData } from '@hufe921/canvas-editor';

import { getClinicDocPreset } from '#/emr-canvas/templates/clinic-presets';
import {
  emptyCanvasData,
  isCanvasPayload,
  parseTemplateContent,
  toCanvasEditorData,
  wrapCanvasPayload,
  type CanvasEditorPayload,
} from '#/emr-canvas/utils/emr-content';
import type { EmrStationDoc } from '#/utils/emr/types';

export { wrapCanvasPayload };

/** 空白信封，给新建 Tab */
export function emptyStationRecordDoc(): CanvasEditorPayload {
  return wrapCanvasPayload(emptyCanvasData());
}

/** 门诊病历调试预设 */
export function outpatientCanvasPreset(): CanvasEditorPayload {
  const preset = getClinicDocPreset('OP_OUTPATIENT_RECORD');
  return wrapCanvasPayload(preset?.data ?? emptyCanvasData());
}

/**
 * 接口 content → 医生站 Canvas 信封。
 * 已是 Canvas 则原样；无法识别则空白纸（门诊病历回落门诊预设）。
 */
export function toStationRecordDoc(raw: unknown, documentTypeCode = ''): CanvasEditorPayload {
  const parsed = parseTemplateContent(raw);
  if (isCanvasPayload(parsed)) {
    return parsed;
  }
  if (isRecord(parsed) && Array.isArray(parsed.main)) {
    return wrapCanvasPayload(toCanvasEditorData(parsed));
  }
  if (documentTypeCode.trim() === 'OUTPATIENT_RECORD') {
    return outpatientCanvasPreset();
  }
  return emptyStationRecordDoc();
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

/** 从 Tab.recordDoc 取出画布 data */
export function stationDocToEditorData(doc: unknown): IEditorData {
  if (isCanvasPayload(doc)) return doc.data;
  return toStationRecordDoc(doc).data;
}

/** 存盘：已是信封则原样；否则包装为 Canvas 信封 */
export function packCanvasTabContent(doc: unknown): EmrStationDoc {
  const payload = isCanvasPayload(doc) ? doc : toStationRecordDoc(doc);
  return payload as unknown as EmrStationDoc;
}
