import { onBeforeUnmount, onMounted, ref, watch } from 'vue';

import type { EmrStationDoc } from '#/utils/emr/types';

import { isBlankEmrDoc } from './emr-dirty-check';
import { registerEmrDraftUrgentFlusher } from './emr-draft-flush-bus';
import {
  deleteEmrCanvasDraft,
  deleteEmrCanvasDraftBackup,
  getEmrCanvasDraft,
  getEmrCanvasDraftBackup,
  putEmrCanvasDraft,
  putEmrCanvasDraftBackup,
  purgeExpiredEmrCanvasDrafts,
  type EmrCanvasDraftRecord,
} from './emr-draft-store';

export type EmrLocalDraftStatus = 'dirty' | 'saved' | 'saving';

export interface EmrLocalDraftMeta {
  patientId?: string | number | null;
  encounterId?: string | number | null;
  documentId?: string | number | null;
  documentTypeCode?: string | number | null;
}

export interface UseEmrLocalDraftOptions {
  /** 当前草稿主键；空串则不写盘 */
  getDocId: () => string;
  /** 取当前纸面（应走 getJSON，勿在打字路径频繁调用） */
  getContent: () => EmrStationDoc | null;
  /** 写入记录的上下文，打开时校验防串台 */
  getMeta?: () => EmrLocalDraftMeta;
  /** 是否允许写草稿（只读时关闭） */
  isEnabled?: () => boolean;
  /** 防抖毫秒，默认 800。刷新/退出不等待，走 flushUrgent */
  debounceMs?: number;
}

/** Long / 数字 id 安全转字符串再 trim */
export function asDraftId(value: unknown): string {
  if (value == null) return '';
  return String(value).trim();
}

/**
 * Canvas 站内本地草稿：打字防抖落盘；刷新/退出登录同步写 LS。
 * 恢复弹窗由 CanvasStationEditor 产品层统一弹出。
 */
export function useEmrLocalDraft(opts: UseEmrLocalDraftOptions) {
  const status = ref<EmrLocalDraftStatus>('saved');
  const lastSavedAt = ref<null | number>(null);

  let timer: ReturnType<typeof setTimeout> | null = null;
  const debounceMs = opts.debounceMs ?? 800;
  let purgedOnce = false;
  /** 最近一次成功序列化的正文，getJSON 失败时的退路 */
  let lastSnapshot: EmrStationDoc | null = null;
  let unregisterUrgent: (() => void) | null = null;

  function clearTimer() {
    if (timer !== null) {
      clearTimeout(timer);
      timer = null;
    }
  }

  function enabled(): boolean {
    if (opts.isEnabled && !opts.isEnabled()) return false;
    return Boolean(asDraftId(opts.getDocId()));
  }

  function buildMetaFields() {
    const meta = opts.getMeta?.() ?? {};
    return {
      patientId: asDraftId(meta.patientId) || undefined,
      encounterId: asDraftId(meta.encounterId) || undefined,
      documentId: asDraftId(meta.documentId) || undefined,
      documentTypeCode: asDraftId(meta.documentTypeCode) || undefined,
    };
  }

  function buildRow(docId: string, content: EmrStationDoc): EmrCanvasDraftRecord {
    return {
      docId,
      content,
      updatedAt: Date.now(),
      ...buildMetaFields(),
    };
  }

  /** 同步写 LS，立刻可被刷新后的 checkDraft 读到 */
  function persistLocal(docId: string, content: EmrStationDoc): EmrCanvasDraftRecord {
    const row = buildRow(docId, content);
    putEmrCanvasDraftBackup(row);
    lastSnapshot = content;
    lastSavedAt.value = row.updatedAt;
    return row;
  }

  async function persist(docId: string, content: EmrStationDoc): Promise<void> {
    const row = persistLocal(docId, content);
    await putEmrCanvasDraft(row);
  }

  /** 尽量取直播纸面，失败才用上次快照 */
  function readLiveOrSnapshot(): EmrStationDoc | null {
    try {
      const live = opts.getContent();
      if (live) return live;
    } catch {
      // 编辑器正在拆，退回快照
    }
    return lastSnapshot;
  }

  async function flush(): Promise<void> {
    clearTimer();
    if (!enabled()) return;
    const docId = asDraftId(opts.getDocId());
    if (!docId) return;
    const content = readLiveOrSnapshot();
    if (!content) return;
    // 空纸不当草稿：反复打开空白签不会越积越多
    if (isBlankEmrDoc(content)) return;

    status.value = 'saving';
    try {
      await persist(docId, content);
      // 落盘成功仍保持 dirty：相对服务端仍未点「保存」
      status.value = 'dirty';
    } catch {
      status.value = 'dirty';
      persistLocal(docId, content);
    }
  }

  /**
   * 刷新 / 退出登录 / 页签隐藏：同步写 LS，IDB 尽力而为。
   * 必须读直播纸面，不能只用过期 lastSnapshot。
   */
  function flushUrgent(): void {
    if (!enabled()) return;
    if (status.value !== 'dirty' && timer === null) return;
    const docId = asDraftId(opts.getDocId());
    if (!docId) return;
    const content = readLiveOrSnapshot();
    if (!content || isBlankEmrDoc(content)) return;
    const row = persistLocal(docId, content);
    status.value = 'dirty';
    void putEmrCanvasDraft(row).catch(() => {
      // IDB 来不及写完时 LS 已经在
    });
  }

  function markDirty() {
    if (!enabled()) return;
    status.value = 'dirty';
    clearTimer();
    timer = setTimeout(() => {
      timer = null;
      void flush();
    }, debounceMs);
  }

  /** 服务端载入/保存成功后：取消待写定时器，不删 IndexedDB（删盘用 clearDraft） */
  function markSaved() {
    clearTimer();
    status.value = 'saved';
  }

  async function checkDraft(): Promise<EmrCanvasDraftRecord | null> {
    const docId = asDraftId(opts.getDocId());
    if (!docId) return null;
    let fromIdb: EmrCanvasDraftRecord | null = null;
    try {
      fromIdb = await getEmrCanvasDraft(docId);
    } catch {
      fromIdb = null;
    }
    const fromLs = getEmrCanvasDraftBackup(docId);
    // 紧急落盘先写 LS，IDB 可能仍是上一版，取更新的那份
    if (fromIdb?.content != null && fromLs?.content != null) {
      return (fromLs.updatedAt ?? 0) > (fromIdb.updatedAt ?? 0) ? fromLs : fromIdb;
    }
    if (fromIdb?.content != null) return fromIdb;
    return fromLs;
  }

  async function clearDraft(): Promise<void> {
    clearTimer();
    const docId = asDraftId(opts.getDocId());
    status.value = 'saved';
    lastSnapshot = null;
    lastSavedAt.value = null;
    if (!docId) return;
    deleteEmrCanvasDraftBackup(docId);
    try {
      await deleteEmrCanvasDraft(docId);
    } catch {
      // noop
    }
  }

  function onPageHide() {
    flushUrgent();
  }

  function onVisibilityChange() {
    if (document.visibilityState === 'hidden') {
      flushUrgent();
    }
  }

  onMounted(() => {
    if (typeof window === 'undefined') return;
    unregisterUrgent = registerEmrDraftUrgentFlusher(flushUrgent);
    window.addEventListener('pagehide', onPageHide);
    window.addEventListener('beforeunload', onPageHide);
    document.addEventListener('visibilitychange', onVisibilityChange);
    if (!purgedOnce) {
      purgedOnce = true;
      void purgeExpiredEmrCanvasDrafts().catch(() => {});
    }
  });

  onBeforeUnmount(() => {
    flushUrgent();
    clearTimer();
    unregisterUrgent?.();
    unregisterUrgent = null;
    if (typeof window !== 'undefined') {
      window.removeEventListener('pagehide', onPageHide);
      window.removeEventListener('beforeunload', onPageHide);
      document.removeEventListener('visibilitychange', onVisibilityChange);
    }
  });

  // docId 变化：取消旧定时器；若新 key 无稿而旧 key 有稿则迁移（新建落库后 emr-draft-* → emr-doc-*）
  watch(
    () => asDraftId(opts.getDocId()),
    (nextId, prevId) => {
      clearTimer();
      if (!nextId || !prevId || nextId === prevId) return;
      void (async () => {
        try {
          const existing = await getEmrCanvasDraft(nextId);
          if (existing?.content != null) return;
          const lsExisting = getEmrCanvasDraftBackup(nextId);
          if (lsExisting?.content != null) return;
          const old = (await getEmrCanvasDraft(prevId)) ?? getEmrCanvasDraftBackup(prevId);
          if (!old?.content) return;
          await persist(nextId, old.content as EmrStationDoc);
          deleteEmrCanvasDraftBackup(prevId);
          await deleteEmrCanvasDraft(prevId).catch(() => {});
        } catch {
          // noop
        }
      })();
    },
  );

  return {
    status,
    lastSavedAt,
    markDirty,
    markSaved,
    flush,
    flushUrgent,
    checkDraft,
    clearDraft,
  };
}
