/**
 * 病案首页卫统/HQMS CSV 分批导出：按原始字节合并多批 CSV（N041=UTF-8，HQMS=GBK），并回调进度。
 *
 * 后端单次上限 200，且逐条 loadPage；前端拆小批避免网关/代理中途断连，
 * 同时用进度条反馈「可以慢、不能超时报错」。
 */

import type { BinaryExportResult } from '#/utils/export/download-binary-export';

/** 单批病案数（兼顾后端耗时与进度粒度） */
export const MRMS_CSV_EXPORT_BATCH_SIZE = 5;

/** 与后端 WeistatN041Constants / HqmsConstants 对齐 */
export const MRMS_CSV_EXPORT_MAX_RECORDS = 200;

export interface MrmsCsvBatchExportProgress {
  /** 已完成条数 */
  done: number;
  /** 总条数 */
  total: number;
  /** 当前批序号（1-based） */
  batchIndex: number;
  /** 总批次数 */
  batchCount: number;
}

/**
 * base64 → 字节。
 *
 * @param base64 导出 body
 */
function base64ToBytes(base64: string): Uint8Array {
  const binary = atob(base64.trim());
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i += 1) {
    bytes[i] = binary.charCodeAt(i) & 0xff;
  }
  return bytes;
}

/**
 * 字节 → base64。
 *
 * @param bytes CSV 字节
 */
function bytesToBase64(bytes: Uint8Array): string {
  let binary = '';
  const chunk = 0x8000;
  for (let i = 0; i < bytes.length; i += chunk) {
    const slice = bytes.subarray(i, i + chunk);
    binary += String.fromCharCode(...slice);
  }
  return btoa(binary);
}

/**
 * 跳过 CSV 首行表头（到首个 LF 之后），用于拼接后续批次。
 *
 * @param bytes 整份 CSV
 */
function skipCsvHeaderLine(bytes: Uint8Array): Uint8Array {
  for (let i = 0; i < bytes.length; i += 1) {
    if (bytes[i] === 0x0a) {
      return bytes.subarray(i + 1);
    }
  }
  return bytes;
}

/**
 * 合并多批导出结果为一份 CSV（保留首批表头与文件名）。
 *
 * @param parts 各批 BinaryExportResult（须含 body）
 */
export function mergeMrmsCsvExportParts(parts: BinaryExportResult[]): BinaryExportResult {
  if (parts.length === 0) {
    throw new Error('没有可合并的导出结果');
  }
  const first = parts[0]!;
  if (parts.length === 1) {
    return first;
  }
  const chunks: Uint8Array[] = [];
  let totalRows = 0;
  for (let i = 0; i < parts.length; i += 1) {
    const part = parts[i]!;
    const raw = (part.body ?? part.fileBytes ?? part.content)?.trim();
    if (!raw) {
      throw new Error(`第 ${i + 1} 批导出内容为空`);
    }
    const bytes = base64ToBytes(raw);
    chunks.push(i === 0 ? bytes : skipCsvHeaderLine(bytes));
    totalRows += Number(part.exportedRowCount ?? part.rowCount ?? 0) || 0;
  }
  let totalLen = 0;
  for (const c of chunks) {
    totalLen += c.length;
  }
  const merged = new Uint8Array(totalLen);
  let offset = 0;
  for (const c of chunks) {
    merged.set(c, offset);
    offset += c.length;
  }
  return {
    fileName: first.fileName,
    contentType: first.contentType,
    body: bytesToBase64(merged),
    exportedRowCount: totalRows > 0 ? totalRows : undefined,
  };
}

/**
 * 按固定大小切分主键列表。
 *
 * @param ids 病案主键
 * @param size 批大小
 */
export function chunkCaseRecordIds(
  ids: string[],
  size: number = MRMS_CSV_EXPORT_BATCH_SIZE,
): string[][] {
  const batches: string[][] = [];
  const step = size > 0 ? size : MRMS_CSV_EXPORT_BATCH_SIZE;
  for (let i = 0; i < ids.length; i += step) {
    batches.push(ids.slice(i, i + step));
  }
  return batches;
}

/**
 * 分批调用导出 API，合并为一份文件，并汇报进度。
 *
 * @param ids 病案主键（已去重）
 * @param exportOneBatch 单批导出
 * @param onProgress 进度回调
 */
export async function runMrmsCsvBatchExport(
  ids: string[],
  exportOneBatch: (caseRecordIds: string[]) => Promise<BinaryExportResult>,
  onProgress?: (progress: MrmsCsvBatchExportProgress) => void,
): Promise<BinaryExportResult> {
  if (ids.length === 0) {
    throw new Error('请先勾选已建档的病案');
  }
  if (ids.length > MRMS_CSV_EXPORT_MAX_RECORDS) {
    throw new Error(`单次最多导出 ${MRMS_CSV_EXPORT_MAX_RECORDS} 条病案`);
  }
  const batches = chunkCaseRecordIds(ids);
  const parts: BinaryExportResult[] = [];
  let done = 0;
  for (let i = 0; i < batches.length; i += 1) {
    const batch = batches[i]!;
    onProgress?.({
      done,
      total: ids.length,
      batchIndex: i + 1,
      batchCount: batches.length,
    });
    const part = await exportOneBatch(batch);
    parts.push(part);
    done += batch.length;
    onProgress?.({
      done,
      total: ids.length,
      batchIndex: i + 1,
      batchCount: batches.length,
    });
  }
  return mergeMrmsCsvExportParts(parts);
}
