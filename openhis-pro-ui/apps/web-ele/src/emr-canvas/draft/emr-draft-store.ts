/**
 * 病历 Canvas 本机草稿（IndexedDB）。
 * 只存纸面快照，不替代服务端保存。
 */

export const EMR_CANVAS_DRAFT_DB = 'emrCanvasDrafts';
export const EMR_CANVAS_DRAFT_STORE = 'drafts';
const DB_VERSION = 1;
/** 刷新/退出登录时 IndexedDB 来不及写完，靠同步 localStorage 保命 */
export const EMR_CANVAS_DRAFT_LS_PREFIX = 'emrCanvasDraftBackup:';

/** 超过该天数未更新的草稿可被扫描清理 */
export const EMR_CANVAS_DRAFT_TTL_MS = 30 * 24 * 60 * 60 * 1000;

export interface EmrCanvasDraftRecord {
  /** IndexedDB 主键，与 editorDocId 对齐 */
  docId: string;
  content: unknown;
  updatedAt: number;
  patientId?: string;
  encounterId?: string;
  documentId?: string;
  documentTypeCode?: string;
  contentBytes?: number;
}

function openDb(): Promise<IDBDatabase> {
  return new Promise((resolve, reject) => {
    const req = indexedDB.open(EMR_CANVAS_DRAFT_DB, DB_VERSION);
    req.onupgradeneeded = () => {
      const db = req.result;
      if (!db.objectStoreNames.contains(EMR_CANVAS_DRAFT_STORE)) {
        db.createObjectStore(EMR_CANVAS_DRAFT_STORE, { keyPath: 'docId' });
      }
    };
    req.onsuccess = () => resolve(req.result);
    req.onerror = () => reject(req.error ?? new Error('open emrCanvasDrafts failed'));
  });
}

function estimateBytes(content: unknown): number {
  try {
    return JSON.stringify(content ?? null).length;
  } catch {
    return 0;
  }
}

/** 同步写入 LS 备份：pagehide / 退出登录必须走这条，不能等 IDB */
export function putEmrCanvasDraftBackup(record: EmrCanvasDraftRecord): void {
  const docId = (record.docId ?? '').trim();
  if (!docId || record.content == null) return;
  try {
    localStorage.setItem(`${EMR_CANVAS_DRAFT_LS_PREFIX}${docId}`, JSON.stringify(record));
  } catch {
    // quota / 隐私模式
  }
}

/** 读 LS 备份（刷新后 IDB 可能还没有） */
export function getEmrCanvasDraftBackup(docId: string): EmrCanvasDraftRecord | null {
  const id = (docId ?? '').trim();
  if (!id) return null;
  try {
    const raw = localStorage.getItem(`${EMR_CANVAS_DRAFT_LS_PREFIX}${id}`);
    if (!raw) return null;
    const parsed = JSON.parse(raw) as EmrCanvasDraftRecord;
    if (!parsed?.docId || parsed.content == null) return null;
    return parsed;
  } catch {
    return null;
  }
}

/** 删 LS 备份 */
export function deleteEmrCanvasDraftBackup(docId: string): void {
  const id = (docId ?? '').trim();
  if (!id) return;
  try {
    localStorage.removeItem(`${EMR_CANVAS_DRAFT_LS_PREFIX}${id}`);
  } catch {
    // noop
  }
}

/** 写入或覆盖一条草稿 */
export async function putEmrCanvasDraft(
  record: Omit<EmrCanvasDraftRecord, 'updatedAt' | 'contentBytes'> & {
    updatedAt?: number;
  },
): Promise<void> {
  const docId = (record.docId ?? '').trim();
  if (!docId) return;
  const row: EmrCanvasDraftRecord = {
    ...record,
    docId,
    updatedAt: record.updatedAt ?? Date.now(),
    contentBytes: estimateBytes(record.content),
  };
  const db = await openDb();
  try {
    await new Promise<void>((resolve, reject) => {
      const tx = db.transaction(EMR_CANVAS_DRAFT_STORE, 'readwrite');
      tx.objectStore(EMR_CANVAS_DRAFT_STORE).put(row);
      tx.oncomplete = () => resolve();
      tx.onerror = () => reject(tx.error ?? new Error('put draft failed'));
    });
  } catch (err) {
    const name = err && typeof err === 'object' && 'name' in err ? String((err as { name: string }).name) : '';
    if (name !== 'QuotaExceededError') throw err;
    await purgeEmrCanvasDraftsOldest(3);
    const db2 = await openDb();
    await new Promise<void>((resolve, reject) => {
      const tx = db2.transaction(EMR_CANVAS_DRAFT_STORE, 'readwrite');
      tx.objectStore(EMR_CANVAS_DRAFT_STORE).put(row);
      tx.oncomplete = () => resolve();
      tx.onerror = () => reject(tx.error ?? new Error('put draft retry failed'));
    });
  }
}

/** 按主键读取草稿 */
export async function getEmrCanvasDraft(docId: string): Promise<EmrCanvasDraftRecord | null> {
  const id = (docId ?? '').trim();
  if (!id) return null;
  const db = await openDb();
  return new Promise((resolve, reject) => {
    const tx = db.transaction(EMR_CANVAS_DRAFT_STORE, 'readonly');
    const req = tx.objectStore(EMR_CANVAS_DRAFT_STORE).get(id);
    req.onsuccess = () => resolve((req.result as EmrCanvasDraftRecord) ?? null);
    req.onerror = () => reject(req.error ?? new Error('get draft failed'));
  });
}

/** 删除一条草稿 */
export async function deleteEmrCanvasDraft(docId: string): Promise<void> {
  const id = (docId ?? '').trim();
  if (!id) return;
  const db = await openDb();
  await new Promise<void>((resolve, reject) => {
    const tx = db.transaction(EMR_CANVAS_DRAFT_STORE, 'readwrite');
    tx.objectStore(EMR_CANVAS_DRAFT_STORE).delete(id);
    tx.oncomplete = () => resolve();
    tx.onerror = () => reject(tx.error ?? new Error('delete draft failed'));
  });
}

/** 列出全部草稿（清理 / LRU 用） */
export async function listEmrCanvasDrafts(): Promise<EmrCanvasDraftRecord[]> {
  const db = await openDb();
  return new Promise((resolve, reject) => {
    const tx = db.transaction(EMR_CANVAS_DRAFT_STORE, 'readonly');
    const req = tx.objectStore(EMR_CANVAS_DRAFT_STORE).getAll();
    req.onsuccess = () => resolve((req.result as EmrCanvasDraftRecord[]) ?? []);
    req.onerror = () => reject(req.error ?? new Error('list drafts failed'));
  });
}

/** 删除最旧的 n 条，腾出配额 */
export async function purgeEmrCanvasDraftsOldest(count: number): Promise<void> {
  if (count <= 0) return;
  const all = await listEmrCanvasDrafts();
  all.sort((a, b) => (a.updatedAt ?? 0) - (b.updatedAt ?? 0));
  const victims = all.slice(0, count);
  await Promise.all(victims.map((row) => deleteEmrCanvasDraft(row.docId)));
}

/** 删除超过 TTL 的草稿；可保留当前正在编辑的 key */
export async function purgeExpiredEmrCanvasDrafts(options?: {
  ttlMs?: number;
  keepDocIds?: string[];
}): Promise<number> {
  const ttl = options?.ttlMs ?? EMR_CANVAS_DRAFT_TTL_MS;
  const keep = new Set((options?.keepDocIds ?? []).map((k) => k.trim()).filter(Boolean));
  const now = Date.now();
  const all = await listEmrCanvasDrafts();
  let removed = 0;
  for (const row of all) {
    if (keep.has(row.docId)) continue;
    if (now - (row.updatedAt ?? 0) <= ttl) continue;
    await deleteEmrCanvasDraft(row.docId);
    removed += 1;
  }
  return removed;
}
