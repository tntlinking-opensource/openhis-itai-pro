/**
 * 本机草稿恢复弹窗：按 docId 合并预约，避免编辑器重建连弹多层。
 */

const timers = new Map<string, ReturnType<typeof setTimeout>>();
/** 已问过（恢复/丢弃）的文书：用户再改字之前不再问 */
const silencedDocIds = new Set<string>();
let offering = false;

/** 同一 docId 只保留最后一次预约 */
export function scheduleDraftOffer(docId: string, run: () => void, delayMs = 400) {
  const id = (docId ?? '').trim();
  if (!id) return;
  const prev = timers.get(id);
  if (prev != null) clearTimeout(prev);
  timers.set(
    id,
    setTimeout(() => {
      timers.delete(id);
      run();
    }, delayMs),
  );
}

/** 卸载或换 key 时取消未触发的预约 */
export function cancelDraftOffer(docId: string) {
  const id = (docId ?? '').trim();
  if (!id) return;
  const prev = timers.get(id);
  if (prev == null) return;
  clearTimeout(prev);
  timers.delete(id);
}

/** 是否已有弹窗在问 */
export function isDraftOfferBusy(): boolean {
  return offering;
}

/** 抢锁；已有弹窗则失败 */
export function beginDraftOffer(): boolean {
  if (offering) return false;
  offering = true;
  return true;
}

/** 释放弹窗锁 */
export function endDraftOffer() {
  offering = false;
}

/** 这份文书本会话先别再问（点过恢复/丢弃） */
export function silenceDraftOffer(docId: string) {
  const id = (docId ?? '').trim();
  if (!id) return;
  silencedDocIds.add(id);
}

/** 是否已静默过 */
export function isDraftOfferSilenced(docId: string): boolean {
  return silencedDocIds.has((docId ?? '').trim());
}

/** 用户又改了字：允许下次打开再问 */
export function resumeDraftOffer(docId: string) {
  const id = (docId ?? '').trim();
  if (!id) return;
  silencedDocIds.delete(id);
}

/** 测试页重置锁与静默表 */
export function resetDraftOfferLockForTests() {
  for (const timer of timers.values()) clearTimeout(timer);
  timers.clear();
  silencedDocIds.clear();
  offering = false;
}
