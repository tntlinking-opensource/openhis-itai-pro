import type { LisPacsReportItem } from '#/api/basic/lis-pacs-report';

import { ElMessage } from 'element-plus';

import { listLisPacsReportByEncounterApi } from '#/api/basic/lis-pacs-report';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';

/** 检验 / 检查目录类目（短码 + 术语码） */
const LAB_EXAM_CATEGORY_CODES = new Set(['22', 'PROOF', '23', 'TEST']);

/** 是否检验/检查类目（仅认 code） */
export function isLabOrExamCatalogCode(code?: null | string): boolean {
  const raw = String(code ?? '').trim();
  if (!raw) return false;
  const upper = raw.toUpperCase();
  if (LAB_EXAM_CATEGORY_CODES.has(upper)) return true;
  if (upper.includes('LAB') || upper.includes('EXAM') || upper === 'CHECK') return true;
  return false;
}

function normalizeId(value: unknown): string {
  return preserveApiIdForRequest(value) || String(value ?? '').trim();
}

function unwrapReportList(res: unknown): LisPacsReportItem[] {
  if (Array.isArray(res)) return res as LisPacsReportItem[];
  const data = (res as { data?: LisPacsReportItem[] } | null)?.data;
  return Array.isArray(data) ? data : [];
}

function openPdfUrl(url: string) {
  window.open(url, '_blank', 'noopener,noreferrer');
}

/**
 * 按就诊拉取 LIS/PACS 报告，并按申请单号 / 申请 ID 定位后打开 PDF。
 * 无匹配或无地址时给出提示，不抛错。
 */
export async function openLisPacsReportForEncounter(params: {
  encounterId?: null | string;
  applyNo?: null | string;
  serviceRequestId?: null | string;
}): Promise<void> {
  const encounterId = normalizeId(params.encounterId);
  if (!encounterId) {
    ElMessage.warning('请先选择患者');
    return;
  }
  const applyNo = String(params.applyNo ?? '').trim();
  const serviceRequestId = normalizeId(params.serviceRequestId);

  let list: LisPacsReportItem[] = [];
  try {
    const res = await listLisPacsReportByEncounterApi(encounterId);
    list = unwrapReportList(res).map((row) => ({
      ...row,
      serviceRequestId:
        row.serviceRequestId !== undefined && row.serviceRequestId !== null
          ? String(row.serviceRequestId)
          : undefined,
    }));
  } catch (error) {
    const message = error instanceof Error && error.message ? error.message : '查询报告失败';
    ElMessage.error(message);
    return;
  }

  if (list.length === 0) {
    ElMessage.info('暂无检验/检查报告');
    return;
  }

  let matched = list;
  if (applyNo || serviceRequestId) {
    matched = list.filter((row) => {
      const rowApply = String(row.applyNo ?? '').trim();
      const rowReq = normalizeId(row.serviceRequestId);
      if (applyNo && rowApply && rowApply === applyNo) return true;
      if (serviceRequestId && rowReq && rowReq === serviceRequestId) return true;
      return false;
    });
  }

  const withUrl = matched.filter((row) => Boolean(String(row.reportPdfUrl ?? '').trim()));
  if (withUrl.length === 0) {
    ElMessage.warning(
      matched.length > 0 ? '未配置报告地址' : '未找到对应检验/检查报告',
    );
    return;
  }

  const first = withUrl[0];
  const url = String(first?.reportPdfUrl ?? '').trim();
  if (!url) {
    ElMessage.warning('未配置报告地址');
    return;
  }
  openPdfUrl(url);
  if (withUrl.length > 1) {
    ElMessage.info(`已打开第 1 份报告，共 ${withUrl.length} 份`);
  }
}
