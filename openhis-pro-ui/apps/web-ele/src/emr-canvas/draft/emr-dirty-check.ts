import type { IEditorData } from '@hufe921/canvas-editor';

import { isBlankCanvasData, isCanvasPayload } from '#/emr-canvas/utils/emr-content';

/** JSON 全等；序列化失败视为不等 */
export function sameJson(a: unknown, b: unknown): boolean {
  try {
    return JSON.stringify(a ?? null) === JSON.stringify(b ?? null);
  } catch {
    return false;
  }
}

/** 信封或裸 IEditorData → 纸面 data */
export function editorDataOf(doc: unknown): IEditorData | null {
  if (doc == null) return null;
  if (isCanvasPayload(doc)) return doc.data;
  if (typeof doc !== 'object') return null;
  const rec = doc as Record<string, unknown>;
  if (Array.isArray(rec.main)) {
    return {
      header: Array.isArray(rec.header) ? (rec.header as IEditorData['header']) : [],
      main: rec.main as IEditorData['main'],
      footer: Array.isArray(rec.footer) ? (rec.footer as IEditorData['footer']) : [],
    };
  }
  return null;
}

/** 页眉/正文/页脚都无业务字时视为空纸 */
export function isBlankEmrDoc(doc: unknown): boolean {
  return isBlankCanvasData(editorDataOf(doc));
}

/**
 * 相对基线是否有真正未保存改动。
 * 空纸对空纸不算；当前空且基线空/无也不算。
 */
export function hasMeaningfulUnsavedChange(current: unknown, baseline: unknown): boolean {
  if (isBlankEmrDoc(current) && isBlankEmrDoc(baseline)) return false;
  if (isBlankEmrDoc(current) && baseline == null) return false;
  return !sameJson(current, baseline);
}

/** 表单快照：稳定字段序，避免 deep watch 误脏 */
export function snapshotPlainObject(value: unknown): string {
  try {
    return JSON.stringify(value ?? null);
  } catch {
    return '';
  }
}
