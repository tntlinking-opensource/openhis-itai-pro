/**
 * 本机草稿紧急落盘总线。
 * 刷新 / 退出登录时 Vue 正在拆树，必须同步把纸面写入 localStorage。
 */

type UrgentFlusher = () => void;

const urgentFlushers = new Set<UrgentFlusher>();

/** 编辑器挂载时登记，卸载时退订 */
export function registerEmrDraftUrgentFlusher(fn: UrgentFlusher): () => void {
  urgentFlushers.add(fn);
  return () => {
    urgentFlushers.delete(fn);
  };
}

/** 退出登录 / 压测「模拟退出」：所有打开的病历立刻同步落盘 */
export function flushAllEmrDraftsUrgent(): void {
  for (const fn of urgentFlushers) {
    try {
      fn();
    } catch {
      // 单份失败不影响其它文书
    }
  }
}
