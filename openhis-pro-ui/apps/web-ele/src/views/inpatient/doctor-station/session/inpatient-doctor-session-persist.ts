/**
 * 住院医生站多开会话：刷新后恢复打开患者、功能页、病历文书位与光标/滚动。
 * 仅 sessionStorage（关浏览器即清）；按登录用户 + 科室隔离。
 */
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';

import { INPATIENT_DOCTOR_SESSION_MAX } from './inpatient-doctor-session.constants';

const STORAGE_PREFIX = 'zxplat.inpatientDoctorSessions.v1';

export interface InpatientDoctorSessionPersistScope {
  userId: string;
  organizationId: string;
}

/** 可序列化的病历视口（滚动 + 光标选区） */
export interface InpatientDoctorEmrViewportPersist {
  documentId: string;
  left: number;
  top: number;
  range: {
    startIndex: number;
    endIndex: number;
    isCrossRowCol?: boolean;
    tableId?: string;
    startTdIndex?: number;
    endTdIndex?: number;
    startTrIndex?: number;
    endTrIndex?: number;
    zone?: unknown;
  } | null;
}

/** 多开刷新恢复快照 */
export interface InpatientDoctorSessionPersistSnapshot {
  v: 1;
  openEncounterIds: string[];
  activeEncounterId: string;
  lastTabByEncounterId: Record<string, string>;
  /** 各就诊当前激活文书（病程轮换后记住打开位） */
  emrDocumentIdByEncounter: Record<string, string>;
  /** 各就诊文书视口（光标/滚动）；documentId 须与打开文书一致才恢复 */
  emrViewportByEncounter: Record<string, InpatientDoctorEmrViewportPersist>;
}

/** 规范化业务 Long 主键为 string */
function normalizeId(value: unknown): string {
  return preserveApiIdForRequest(value) ?? String(value ?? '').trim();
}

/** 组装 sessionStorage key（用户 + 科室） */
export function buildInpatientDoctorSessionPersistKey(
  scope: InpatientDoctorSessionPersistScope,
): string {
  const userId = normalizeId(scope.userId) || 'anon';
  const organizationId = normalizeId(scope.organizationId) || '0';
  return `${STORAGE_PREFIX}:${userId}:${organizationId}`;
}

/** 空快照 */
function emptySnapshot(): InpatientDoctorSessionPersistSnapshot {
  return {
    v: 1,
    openEncounterIds: [],
    activeEncounterId: '',
    lastTabByEncounterId: {},
    emrDocumentIdByEncounter: {},
    emrViewportByEncounter: {},
  };
}

/** 清洗单个视口快照 */
function sanitizeViewport(raw: unknown): InpatientDoctorEmrViewportPersist | null {
  if (!raw || typeof raw !== 'object' || Array.isArray(raw)) {
    return null;
  }
  const src = raw as Record<string, unknown>;
  const documentId = normalizeId(src.documentId);
  if (!documentId) return null;
  const left = Number(src.left);
  const top = Number(src.top);
  let range: InpatientDoctorEmrViewportPersist['range'] = null;
  if (src.range && typeof src.range === 'object' && !Array.isArray(src.range)) {
    const r = src.range as Record<string, unknown>;
    const startIndex = Number(r.startIndex);
    const endIndex = Number(r.endIndex);
    if (Number.isFinite(startIndex) && Number.isFinite(endIndex) && startIndex >= 0 && endIndex >= 0) {
      range = {
        startIndex,
        endIndex,
        isCrossRowCol: Boolean(r.isCrossRowCol),
        tableId: r.tableId != null ? String(r.tableId) : undefined,
        startTdIndex: Number.isFinite(Number(r.startTdIndex)) ? Number(r.startTdIndex) : undefined,
        endTdIndex: Number.isFinite(Number(r.endTdIndex)) ? Number(r.endTdIndex) : undefined,
        startTrIndex: Number.isFinite(Number(r.startTrIndex)) ? Number(r.startTrIndex) : undefined,
        endTrIndex: Number.isFinite(Number(r.endTrIndex)) ? Number(r.endTrIndex) : undefined,
        zone: r.zone,
      };
    }
  }
  return {
    documentId,
    left: Number.isFinite(left) ? left : 0,
    top: Number.isFinite(top) ? top : 0,
    range,
  };
}

/** 清洗并截断快照（上限与多开上限一致） */
function sanitizeSnapshot(
  raw: unknown,
): InpatientDoctorSessionPersistSnapshot | null {
  if (!raw || typeof raw !== 'object' || Array.isArray(raw)) {
    return null;
  }
  const src = raw as Record<string, unknown>;
  if (src.v !== 1) {
    return null;
  }
  const openRaw = Array.isArray(src.openEncounterIds) ? src.openEncounterIds : [];
  // 去重并保序，截断到多开上限
  const seen = new Set<string>();
  const openEncounterIds: string[] = [];
  for (const item of openRaw) {
    const id = normalizeId(item);
    if (!id || seen.has(id)) continue;
    seen.add(id);
    openEncounterIds.push(id);
    if (openEncounterIds.length >= INPATIENT_DOCTOR_SESSION_MAX) break;
  }

  const activeEncounterId = normalizeId(src.activeEncounterId);
  const lastTabByEncounterId: Record<string, string> = {};
  const lastTabRaw =
    src.lastTabByEncounterId &&
    typeof src.lastTabByEncounterId === 'object' &&
    !Array.isArray(src.lastTabByEncounterId)
      ? (src.lastTabByEncounterId as Record<string, unknown>)
      : {};
  for (const [key, tab] of Object.entries(lastTabRaw)) {
    const encounterId = normalizeId(key);
    const tabName = String(tab ?? '').trim();
    if (!encounterId || !tabName) continue;
    lastTabByEncounterId[encounterId] = tabName;
  }

  const emrDocumentIdByEncounter: Record<string, string> = {};
  const emrRaw =
    src.emrDocumentIdByEncounter &&
    typeof src.emrDocumentIdByEncounter === 'object' &&
    !Array.isArray(src.emrDocumentIdByEncounter)
      ? (src.emrDocumentIdByEncounter as Record<string, unknown>)
      : {};
  for (const [key, docId] of Object.entries(emrRaw)) {
    const encounterId = normalizeId(key);
    const documentId = normalizeId(docId);
    if (!encounterId || !documentId) continue;
    emrDocumentIdByEncounter[encounterId] = documentId;
  }

  const emrViewportByEncounter: Record<string, InpatientDoctorEmrViewportPersist> = {};
  const vpRaw =
    src.emrViewportByEncounter &&
    typeof src.emrViewportByEncounter === 'object' &&
    !Array.isArray(src.emrViewportByEncounter)
      ? (src.emrViewportByEncounter as Record<string, unknown>)
      : {};
  for (const [key, vp] of Object.entries(vpRaw)) {
    const encounterId = normalizeId(key);
    if (!encounterId) continue;
    const cleaned = sanitizeViewport(vp);
    if (!cleaned) continue;
    emrViewportByEncounter[encounterId] = cleaned;
  }

  return {
    v: 1,
    openEncounterIds,
    activeEncounterId: openEncounterIds.includes(activeEncounterId)
      ? activeEncounterId
      : (openEncounterIds[0] ?? ''),
    lastTabByEncounterId,
    emrDocumentIdByEncounter,
    emrViewportByEncounter,
  };
}

/** 读取多开恢复快照 */
export function readInpatientDoctorSessionPersist(
  scope: InpatientDoctorSessionPersistScope,
): InpatientDoctorSessionPersistSnapshot | null {
  try {
    const raw = sessionStorage.getItem(buildInpatientDoctorSessionPersistKey(scope));
    if (!raw) return null;
    return sanitizeSnapshot(JSON.parse(raw) as unknown);
  } catch {
    return null;
  }
}

/** 整份写回多开恢复快照 */
export function writeInpatientDoctorSessionPersist(
  scope: InpatientDoctorSessionPersistScope,
  snapshot: InpatientDoctorSessionPersistSnapshot,
): void {
  const cleaned = sanitizeSnapshot(snapshot) ?? emptySnapshot();
  try {
    if (cleaned.openEncounterIds.length === 0) {
      sessionStorage.removeItem(buildInpatientDoctorSessionPersistKey(scope));
      return;
    }
    sessionStorage.setItem(
      buildInpatientDoctorSessionPersistKey(scope),
      JSON.stringify(cleaned),
    );
  } catch {
    // 隐私模式 / 配额满：忽略，不影响主流程
  }
}

/** 清空多开恢复快照 */
export function clearInpatientDoctorSessionPersist(
  scope: InpatientDoctorSessionPersistScope,
): void {
  try {
    sessionStorage.removeItem(buildInpatientDoctorSessionPersistKey(scope));
  } catch {
    // ignore
  }
}

/**
 * 只更新某就诊当前打开的文书主键（病历内轮换时调用）。
 * 无会话快照时不新建（避免无顶栏时残留孤儿文书位）。
 */
export function patchInpatientDoctorSessionEmrDocumentId(
  scope: InpatientDoctorSessionPersistScope,
  encounterId: unknown,
  documentId: unknown,
): void {
  const encounterKey = normalizeId(encounterId);
  if (!encounterKey) return;
  const prev = readInpatientDoctorSessionPersist(scope);
  if (!prev || !prev.openEncounterIds.includes(encounterKey)) {
    return;
  }
  const nextDocId = normalizeId(documentId);
  const nextEmr = { ...prev.emrDocumentIdByEncounter };
  const nextVp = { ...prev.emrViewportByEncounter };
  if (nextDocId) {
    nextEmr[encounterKey] = nextDocId;
    const oldVp = nextVp[encounterKey];
    // 换文书则丢掉旧光标位
    if (oldVp && oldVp.documentId !== nextDocId) {
      delete nextVp[encounterKey];
    }
  } else {
    delete nextEmr[encounterKey];
    delete nextVp[encounterKey];
  }
  writeInpatientDoctorSessionPersist(scope, {
    ...prev,
    emrDocumentIdByEncounter: nextEmr,
    emrViewportByEncounter: nextVp,
  });
}
