/** 旧版本地模板列表缓存键（已废弃，进入页面时清除） */
const LEGACY_TEMPLATE_LIST_STORAGE_KEY = 'zxplat-emr-templates-v1';

/** 旧版病历编辑器草稿 IndexedDB 库名（进入页面时整库删除） */
const LEGACY_EDITOR_DRAFT_DB_NAME = 'emrEditorDrafts';

/** 清除旧版 localStorage 模板列表 */
function purgeLegacyTemplateListStorage(): void {
  try {
    localStorage.removeItem(LEGACY_TEMPLATE_LIST_STORAGE_KEY);
  } catch {
    // ignore
  }
}

/** 删除旧版编辑器草稿库（若存在） */
function purgeLegacyEditorDraftDatabase(): Promise<void> {
  if (typeof indexedDB === 'undefined' || typeof indexedDB.deleteDatabase !== 'function') {
    return Promise.resolve();
  }
  return new Promise((resolve) => {
    try {
      const req = indexedDB.deleteDatabase(LEGACY_EDITOR_DRAFT_DB_NAME);
      req.onsuccess = () => resolve();
      req.onerror = () => resolve();
      req.onblocked = () => resolve();
    } catch {
      resolve();
    }
  });
}

/** 进入病历模板页时调用：清理全部已废弃的前端持久化缓存 */
export function purgeLegacyEmrTemplateCaches(): void {
  purgeLegacyTemplateListStorage();
  purgeLegacyEditorDraftDatabase().catch(() => {});
}
