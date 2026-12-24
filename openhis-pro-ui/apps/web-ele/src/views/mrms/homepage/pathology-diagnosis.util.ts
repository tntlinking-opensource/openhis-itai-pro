/**
 * 病案首页病理诊断：多选目录 + 自由文本混用。
 * 持久化为多条 `diagTypeCode=pathology` 子表行（单码≤32）；界面用逗号拼接展示。
 */
import type { DiagnosisLineDto } from '#/api/mrms/types';

import { newDiagnosisRow } from './homepage-form.util';

/** 病理展示/导出片段分隔符（对齐老 EMR pathDiagnose / pathIcdCode） */
export const PATHOLOGY_SEGMENT_SEP = ',';

/** 肿瘤形态学目录确认条目 */
export interface PathologyCatalogPick {
  code: string;
  name: string;
}

/**
 * 按类型筛出病理行（保持全表相对顺序）。
 *
 * @param diagnoses 首页诊断子表
 */
export function listPathologyRows(diagnoses: DiagnosisLineDto[] | undefined): DiagnosisLineDto[] {
  return (diagnoses ?? []).filter((r) => r.diagTypeCode === 'pathology');
}

/**
 * 病理名称展示串（逗号拼接；空段跳过）。
 *
 * @param diagnoses 首页诊断子表
 */
export function joinPathologyNames(diagnoses: DiagnosisLineDto[] | undefined): string {
  return listPathologyRows(diagnoses)
    .map((r) => String(r.diagName ?? '').trim())
    .filter((n) => n.length > 0)
    .join(PATHOLOGY_SEGMENT_SEP);
}

/**
 * 病理形态学编码展示串（仅有码行；逗号拼接）。
 *
 * @param diagnoses 首页诊断子表
 */
export function joinPathologyCodes(diagnoses: DiagnosisLineDto[] | undefined): string {
  return listPathologyRows(diagnoses)
    .map((r) => String(r.diagCode ?? '').trim())
    .filter((c) => c.length > 0)
    .join(PATHOLOGY_SEGMENT_SEP);
}

/**
 * 将展示串按逗号拆成名称片段（trim；丢弃空段）。
 *
 * @param text 输入框文本
 */
export function splitPathologyNameSegments(text: string): string[] {
  const raw = String(text ?? '');
  if (!raw.trim()) {
    return [];
  }
  return raw
    .split(PATHOLOGY_SEGMENT_SEP)
    .map((s) => s.trim())
    .filter((s) => s.length > 0);
}

/**
 * 按入院→出院→特殊稳定重排并重写 sortNo。
 *
 * @param list 诊断全表
 */
export function reorderDiagnosesKeepGroups(list: DiagnosisLineDto[]): DiagnosisLineDto[] {
  const admission = list.filter(
    (r) => r.diagTypeCode === 'admission_main' || r.diagTypeCode === 'admission_other',
  );
  const discharge = list.filter(
    (r) => r.diagTypeCode === 'discharge_main' || r.diagTypeCode === 'discharge_other',
  );
  const special = list.filter(
    (r) => r.diagTypeCode === 'pathology' || r.diagTypeCode === 'injury_poison',
  );
  const next = [...admission, ...discharge, ...special];
  next.forEach((row, i) => {
    row.sortNo = i + 1;
  });
  return next;
}

/**
 * 自由文本回写：按逗号片段重建病理行。
 * 同名优先保留已有行（保住形态学编码）；新片段落无码自由文本行；消失的片段删除。
 *
 * @param diagnoses 当前诊断全表
 * @param text 病理诊断输入框文本
 */
export function applyPathologyFreeText(
  diagnoses: DiagnosisLineDto[],
  text: string,
): DiagnosisLineDto[] {
  const segments = splitPathologyNameSegments(text);
  const others = diagnoses.filter((r) => r.diagTypeCode !== 'pathology');
  // 空文本：去掉全部病理行
  if (segments.length === 0) {
    return reorderDiagnosesKeepGroups(others);
  }
  const existing = listPathologyRows(diagnoses);
  const used = new Set<DiagnosisLineDto>();
  const nextPathology: DiagnosisLineDto[] = [];
  for (const name of segments) {
    // 同名且尚未占用：复用原行以保留 diagCode
    const matched = existing.find((r) => !used.has(r) && String(r.diagName ?? '').trim() === name);
    if (matched) {
      used.add(matched);
      nextPathology.push(matched);
      continue;
    }
    const row = newDiagnosisRow('pathology', 0);
    row.diagName = name;
    row.diagCode = '';
    nextPathology.push(row);
  }
  return reorderDiagnosesKeepGroups([...others, ...nextPathology]);
}

/**
 * 目录多选追加：按编码去重后追加病理行（可与已有自由文本行并存）。
 *
 * @param diagnoses 当前诊断全表
 * @param picks 形态学目录选中项
 */
export function appendPathologyCatalogPicks(
  diagnoses: DiagnosisLineDto[],
  picks: PathologyCatalogPick[],
): DiagnosisLineDto[] {
  const normalized: PathologyCatalogPick[] = [];
  for (const pick of picks) {
    const code = String(pick.code ?? '').trim();
    const name = String(pick.name ?? '').trim();
    // 无码无名称：跳过无效项
    if (!code && !name) {
      continue;
    }
    normalized.push({ code, name });
  }
  // 无可追加项：原表返回
  if (normalized.length === 0) {
    return diagnoses;
  }
  const existingCodes = new Set(
    listPathologyRows(diagnoses)
      .map((r) => String(r.diagCode ?? '').trim())
      .filter((c) => c.length > 0),
  );
  const others = diagnoses.filter((r) => r.diagTypeCode !== 'pathology');
  const pathology = [...listPathologyRows(diagnoses)];
  for (const pick of normalized) {
    // 已有同码：不重复追加
    if (pick.code && existingCodes.has(pick.code)) {
      continue;
    }
    const row = newDiagnosisRow('pathology', 0);
    row.diagCode = pick.code;
    row.diagName = pick.name;
    pathology.push(row);
    if (pick.code) {
      existingCodes.add(pick.code);
    }
  }
  return reorderDiagnosesKeepGroups([...others, ...pathology]);
}

/**
 * 清空全部病理子表行。
 *
 * @param diagnoses 当前诊断全表
 */
export function clearPathologyRows(diagnoses: DiagnosisLineDto[]): DiagnosisLineDto[] {
  const others = diagnoses.filter((r) => r.diagTypeCode !== 'pathology');
  return reorderDiagnosesKeepGroups(others);
}
