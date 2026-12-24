<script setup lang="ts">
import type { IEditorData, IElement } from '@hufe921/canvas-editor';

import type { FormItemOption } from '@zxplat-core/table-layout-ui';

import type { TemplateContentDto, TemplateDto } from '#/api/emr/template';
import type { EmrMetadataField } from '#/emr-canvas/constants/emr-metadata';

import { computed, markRaw, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue';

import { useUserStore } from '@zxplat/stores';

import { Close, Minus } from '@element-plus/icons-vue';
import {
  ElButton,
  ElDialog,
  ElIcon,
  ElInput,
  ElMessage,
  ElMessageBox,
  ElOption,
  ElSelect,
  ElSwitch,
} from 'element-plus';

import { getPractitionerProfileApi } from '#/api/basic/practitioner';
import { getOrganizationApiByLoginUser } from '#/api/core/auth';
import {
  createTemplateApi,
  getTemplateContentApi,
  updateTemplateApi,
} from '#/api/emr/template';
import CanvasEmrEditor from '#/emr-canvas/components/CanvasEmrEditor.vue';
import MetadataSidebar from '#/emr-canvas/components/MetadataSidebar.vue';
import { useEmrMetadataCatalog } from '#/emr-canvas/composables/use-emr-metadata-catalog';
import { DEMO_PATIENT_METADATA } from '#/emr-canvas/constants/emr-metadata';
import { snapshotPlainObject } from '#/emr-canvas/draft/emr-dirty-check';
import {
  defaultCanvasTemplateData,
  isBlankCanvasData,
  toCanvasEditorData,
  wrapCanvasPayload,
} from '#/emr-canvas/utils/emr-content';
import { useAuthStore } from '#/store';
import { unwrapApiList } from '#/utils/api/unwrap-api-list';
import { stripAllFillableValuesFromContentJson } from '#/utils/emr/patient-metadata';
import {
  preserveApiIdForRequest,
  resolveLoginOrganizationIdForRequest,
  resolveLoginPractitionerIdForRequest,
} from '#/utils/format/preserve-api-id';

import {
  EMR_TEMPLATE_ENCOUNTER_CLASS,
  EMR_TEMPLATE_ENCOUNTER_CLASS_OPTIONS,
  EMR_TEMPLATE_SCOPE_LEVEL,
  EMR_TEMPLATE_SCOPE_LEVEL_OPTIONS,
} from '#/views/basic/emr-template/emr-template-scope.constants';

/** 外挂布局：生产包 scoped 可能丢失 */
import './emr-canvas-template-edit-dialog.css';

defineOptions({
  name: 'EmrCanvasTemplateEditDialog',
});

interface TabFormState {
  code: string;
  documentTypeCode: string;
  enabled: boolean;
  name: string;
  scopeLevel: string;
  encounterClassCode: string;
  organizationId: string;
  ownerPractitionerId: string;
}

interface EditorTab {
  sessionKey: string;
  mode: 'create' | 'edit' | 'view';
  templateId: null | string;
  codeLocked: boolean;
  dirty: boolean;
  loadLoading: boolean;
  pendingCopyAfterLoad: boolean;
  ownerDisplayName: string;
  form: TabFormState;
  editorData: IEditorData | null;
  /** 打开/保存后的表单快照，离开提示用来判断是否真改过 */
  savedFormJson: string;
  /** 打开/保存后的纸面快照 */
  savedPaperJson: string;
  /** 正文从服务端写入后递增，迫使 CanvasEmrEditor 按新 data 重挂 */
  contentMountKey: number;
  /** 页签内拉正文世代：只认最后一次，过期响应不得清掉新一次的 loadLoading */
  loadGen: number;
}

/** 刷新后可恢复的工作台快照（localStorage） */
interface PersistedWorkbench {
  v: 1;
  activeKey: string;
  tabs: Array<{
    sessionKey: string;
    mode: 'create' | 'edit' | 'view';
    templateId: null | string;
    codeLocked: boolean;
    dirty: boolean;
    pendingCopyAfterLoad: boolean;
    ownerDisplayName: string;
    form: TabFormState;
    editorData: IEditorData | null;
  }>;
}

/** 模板工作台草稿键：刷新不丢；显式关闭才清。v3：假 dirty/深代理卡死转圈后作废旧稿。 */
const WORKBENCH_STORAGE_KEY = 'zxplat-emr-canvas-tpl-workbench-v3';
/** 作废旧版脏草稿 */
const WORKBENCH_STORAGE_KEY_LEGACY = 'zxplat-emr-canvas-tpl-workbench-v2';
const WORKBENCH_STORAGE_KEY_LEGACY_V1 = 'zxplat-emr-canvas-tpl-workbench-v1';

const userStore = useUserStore();
const authStore = useAuthStore();

const organizationOptions = ref<Array<{ label: string; value: string }>>([]);
const documentTypeOptions = ref<FormItemOption[]>([]);

const loginPractitionerId = computed(() =>
  resolveLoginPractitionerIdForRequest(userStore.userInfo as Record<string, unknown> | undefined),
);

const loginOrganizationId = computed(() =>
  resolveLoginOrganizationIdForRequest(
    userStore.userInfo as Record<string, unknown> | undefined,
    authStore.getSelectedOrganization(),
  ),
);

const loginUserDisplayName = computed(() =>
  String(userStore.userInfo?.realName ?? userStore.userInfo?.name ?? '').trim(),
);

/** 底栏最小化条状态（由列表页渲染，避免 Teleport 丢节点） */
type EmrTplDockState = {
  show: boolean;
  title: string;
  dirtyCount: number;
};

/** 保存成功后通知列表页刷新；最小化条状态同步给底栏 */
const emit = defineEmits<{
  success: [];
  'dock-change': [state: EmrTplDockState];
}>();

const visible = ref(false);
/** ElDialog 关窗动画走完、内容已销毁 */
let dialogFullyClosed = true;
const dialogClosedWaiters: Array<() => void> = [];
/** 工作台已收起但页签仍在内存，可从右下角浮条恢复 */
const minimized = ref(false);
const tabs = ref<EditorTab[]>([]);
const activeKey = ref('');
const saveLoadingRef = ref(false);
const editorRef = ref<InstanceType<typeof CanvasEmrEditor> | null>(null);
let sessionSeq = 0;
/** 切签时短暂抑制脏标记，避免回填表单误标 dirty */
let suppressDirty = false;
/** 业务侧已确认关闭时，跳过 before-close 二次确认 */
let closingConfirmed = false;
/** 最小化主动关窗时，before-close 只隐藏不清会话 */
let minimizePending = false;
/** 草稿落盘防抖 */
let persistTimer: null | ReturnType<typeof setTimeout> = null;
/** 跳过 hydrate 后的首轮无意义落盘 */
let skipPersist = false;

/** 预填效果：仅看版式，不写进模板 */
const previewApplied = ref(false);
const previewFillLoading = ref(false);
const { catalog, loadCatalog } = useEmrMetadataCatalog();

const activeTab = computed(() => tabs.value.find((t) => t.sessionKey === activeKey.value) ?? null);

/** 浮条是否展示：已最小化且仍有页签 */
const showDock = computed(() => minimized.value && tabs.value.length > 0);

/** 浮条标题：当前签名 + 页签数摘要 */
const dockTitle = computed(() => {
  const current = activeTab.value ? tabLabel(activeTab.value) : '模板编辑';
  const n = tabs.value.length;
  return n > 1 ? `${current} 等 ${n} 个` : current;
});

/** 未保存页签数（不含只读查看） */
const dockDirtyCount = computed(
  () => tabs.value.filter((t) => computeTabDirty(t)).length,
);

const showOrganizationField = computed(
  () => activeTab.value?.form.scopeLevel === EMR_TEMPLATE_SCOPE_LEVEL.DEPARTMENT,
);

const showOwnerField = computed(
  () => activeTab.value?.form.scopeLevel === EMR_TEMPLATE_SCOPE_LEVEL.PERSONAL,
);

const showCopyInDialog = computed(
  () =>
    activeTab.value != null &&
    activeTab.value.templateId !== null &&
    activeTab.value.mode !== 'create',
);

const readOnly = computed(() => activeTab.value?.mode === 'view');

/**
 * 按使用范围清掉无关字段。用户改范围时走这里；装载时也先规范化再拍快照，
 * 避免 watch 晚一拍改 owner/科室把刚打开的模板标脏。
 */
function applyScopeFieldDefaults(tab: EditorTab, scope: string) {
  if (scope === EMR_TEMPLATE_SCOPE_LEVEL.HOSPITAL) {
    tab.form.organizationId = '';
    tab.form.ownerPractitionerId = '';
    tab.ownerDisplayName = '';
    return;
  }
  if (scope === EMR_TEMPLATE_SCOPE_LEVEL.DEPARTMENT) {
    tab.form.ownerPractitionerId = '';
    tab.ownerDisplayName = '';
    if (!tab.form.organizationId) {
      tab.form.organizationId =
        loginOrganizationId.value || organizationOptions.value[0]?.value || '';
    }
    return;
  }
  if (scope === EMR_TEMPLATE_SCOPE_LEVEL.PERSONAL) {
    tab.form.organizationId = '';
    // 已有所有者（库里带回）不要覆盖成当前登录人，否则打开即表单脏
    if (!tab.form.ownerPractitionerId) {
      tab.form.ownerPractitionerId = loginPractitionerId.value ?? '';
      void refreshOwnerDisplayName(tab);
    }
  }
}

watch(
  () => activeTab.value?.form.scopeLevel,
  (scope) => {
    if (suppressDirty) return;
    const tab = activeTab.value;
    if (!tab || !scope) return;
    applyScopeFieldDefaults(tab, scope);
  },
);

watch(
  () => activeTab.value?.form,
  () => {
    if (suppressDirty || !activeTab.value || activeTab.value.mode === 'view') return;
    refreshTabDirtyFlag(activeTab.value);
  },
  { deep: true },
);

/** 页签展示名：优先模板名称，否则按模式兜底 */
function tabLabel(tab: EditorTab) {
  const name = tab.form.name.trim();
  if (name) return name;
  if (tab.mode === 'create') return '新建模板';
  if (tab.mode === 'view') return '查看模板';
  return '编辑模板';
}

/** 清除本地草稿（含旧版键） */
function clearWorkbenchStorage() {
  try {
    localStorage.removeItem(WORKBENCH_STORAGE_KEY);
    localStorage.removeItem(WORKBENCH_STORAGE_KEY_LEGACY);
    localStorage.removeItem(WORKBENCH_STORAGE_KEY_LEGACY_V1);
  } catch {
    /* ignore */
  }
}

/**
 * 纸面深拷贝：走 JSON，可进 localStorage。
 * 禁止 structuredClone——若曾被做成 Proxy，会 DataCloneError。
 */
function cloneEditorData(data: IEditorData): IEditorData {
  return JSON.parse(JSON.stringify(data)) as IEditorData;
}

/**
 * 写入页签纸面：深拷贝后 markRaw。
 * 入院记录等大 JSON 若挂进 reactive tabs 会被 Vue 深代理，主线程卡住。
 */
function storeEditorData(data: IEditorData): IEditorData {
  return markRaw(cloneEditorData(data));
}

/** 纸面快照字符串 */
function fingerprintPaper(data: IEditorData | null | undefined): string {
  return snapshotPlainObject(data ?? null);
}

/** 记下打开/保存后的表单+纸面，供离开时对比 */
function captureTabSaved(tab: EditorTab) {
  tab.savedFormJson = snapshotPlainObject(tab.form);
  tab.savedPaperJson = fingerprintPaper(tab.editorData);
}

/** 弹窗内容已销毁（destroy-on-close 的 closed） */
function onDialogClosed() {
  // 关窗过程中又点开了：这是上一只弹窗的 closed，不能清掉新实例
  if (visible.value) return;
  dialogFullyClosed = true;
  editorRef.value = null;
  while (dialogClosedWaiters.length > 0) {
    const done = dialogClosedWaiters.shift();
    done?.();
  }
}

/** 等关窗动画结束，避免上一只编辑器还没拆完又 new 下一只 */
function waitDialogFullyClosed(): Promise<void> {
  if (!visible.value && dialogFullyClosed) return Promise.resolve();
  if (visible.value) return Promise.resolve();
  return new Promise((resolve) => {
    let settled = false;
    const finish = () => {
      if (settled) return;
      settled = true;
      resolve();
    };
    const timer = window.setTimeout(finish, 800);
    dialogClosedWaiters.push(() => {
      window.clearTimeout(timer);
      finish();
    });
  });
}

/** 打开全屏弹窗；记下尚未 closed，供下一次关窗等待 */
function showWorkbenchDialog() {
  dialogFullyClosed = false;
  visible.value = true;
}

/** 等 Vue 卸掉画布、库 destroy 跑完（两帧，避免拆/建抢主线程） */
function waitEditorTornDown(): Promise<void> {
  return new Promise((resolve) => {
    void nextTick(() => {
      requestAnimationFrame(() => {
        requestAnimationFrame(() => resolve());
      });
    });
  });
}

/** 等新挂上的画布首帧绘制结束 */
function waitEditorSettle(): Promise<void> {
  return waitEditorTornDown();
}

/** 用直播纸面重拍干净快照，避免引擎补点把刚打开的模板标脏 */
async function recaptureActiveTabSaved(tab: EditorTab) {
  if (tab.mode === 'view') return;
  // 用户已经改过纸就不要把改动吸进基线
  if (editorRef.value?.hasUserEdited?.() === true) return;
  await waitEditorSettle();
  if (activeKey.value !== tab.sessionKey) return;
  if (editorRef.value?.hasUserEdited?.() === true) return;
  const live = editorRef.value?.getData?.();
  if (live) tab.editorData = storeEditorData(live);
  captureTabSaved(tab);
  tab.dirty = computeTabDirty(tab);
}

/** 当前签尽量用直播纸面，其它签用页签缓存 */
function livePaperOf(tab: EditorTab): IEditorData | null {
  if (tab.sessionKey === activeKey.value) {
    const live = editorRef.value?.getData?.();
    if (live) return live;
  }
  return tab.editorData;
}

/**
 * 是否真有未保存：空纸且表单没改过不算。
 * 纸面只认用户动手（打字/粘贴/插入）；引擎打开后补点不算。
 * 刷新恢复的脏签可能没有快照，此时沿用 tab.dirty。
 */
function computeTabDirty(tab: EditorTab): boolean {
  if (tab.mode === 'view') return false;
  if (!tab.savedFormJson) return tab.dirty;
  const formChanged = snapshotPlainObject(tab.form) !== tab.savedFormJson;
  const isActive = tab.sessionKey === activeKey.value;
  const userEditedPaper = isActive
    ? editorRef.value?.hasUserEdited?.() === true
    : tab.dirty;
  if (!userEditedPaper) return formChanged;
  const paper = livePaperOf(tab);
  if (!formChanged && isBlankCanvasData(paper)) return false;
  return formChanged || fingerprintPaper(paper) !== tab.savedPaperJson;
}

/** 把计算结果写回 dirty 闩，供落盘/页签红点 */
function refreshTabDirtyFlag(tab: EditorTab) {
  tab.dirty = computeTabDirty(tab);
}

/** 将当前页签写入 localStorage（刷新可恢复） */
function persistWorkbenchNow() {
  if (skipPersist) return;
  if (tabs.value.length === 0) {
    clearWorkbenchStorage();
    return;
  }
  const payload: PersistedWorkbench = {
    v: 1,
    activeKey: activeKey.value,
    tabs: tabs.value.map((t) => ({
      sessionKey: t.sessionKey,
      mode: t.mode,
      templateId: t.templateId,
      codeLocked: t.codeLocked,
      dirty: t.dirty,
      pendingCopyAfterLoad: false,
      ownerDisplayName: t.ownerDisplayName,
      form: { ...t.form },
      // 无未保存改动的编辑签不落纸面：刷新后按库重拉，避免空白纸被当成「有草稿」
      editorData:
        t.dirty && t.editorData
          ? cloneEditorData(t.editorData)
          : t.mode === 'create' && t.editorData
            ? cloneEditorData(t.editorData)
            : null,
    })),
  };
  try {
    localStorage.setItem(WORKBENCH_STORAGE_KEY, JSON.stringify(payload));
  } catch {
    ElMessage.warning('本地草稿过大，刷新后可能无法完整恢复');
  }
}

/** 防抖落盘，避免每次按键都写 storage */
function schedulePersistWorkbench() {
  if (persistTimer) clearTimeout(persistTimer);
  persistTimer = setTimeout(() => {
    persistTimer = null;
    if (visible.value) flushActiveEditor();
    persistWorkbenchNow();
  }, 400);
}

/** 从 localStorage 恢复工作台；刷新后以浮条形式出现 */
function hydrateWorkbenchFromStorage() {
  let raw: null | string = null;
  try {
    raw = localStorage.getItem(WORKBENCH_STORAGE_KEY);
  } catch {
    return;
  }
  if (!raw) return;
  try {
    const parsed = JSON.parse(raw) as PersistedWorkbench;
    if (parsed?.v !== 1 || !Array.isArray(parsed.tabs) || parsed.tabs.length === 0) {
      clearWorkbenchStorage();
      return;
    }
    skipPersist = true;
    tabs.value = parsed.tabs.map((t) => ({
      sessionKey: t.sessionKey,
      mode: t.mode,
      templateId: t.templateId,
      codeLocked: !!t.codeLocked,
      dirty: !!t.dirty,
      loadLoading: false,
      pendingCopyAfterLoad: false,
      ownerDisplayName: String(t.ownerDisplayName ?? ''),
      form: createEmptyForm(t.form),
      // 仅脏签/新建恢复纸面；干净编辑签等 restore/open 时按库拉
      editorData: t.editorData
        ? storeEditorData(t.editorData)
        : storeEditorData(cloneDefaultDoc()),
      savedFormJson: '',
      savedPaperJson: '',
      contentMountKey: 0,
      loadGen: 0,
    }));
    const keys = tabs.value.map((t) => t.sessionKey);
    activeKey.value = keys.includes(parsed.activeKey) ? parsed.activeKey : (keys[0] ?? '');
    sessionSeq = Math.max(sessionSeq, tabs.value.length);
    visible.value = false;
    minimized.value = true;
    nextTick(() => {
      skipPersist = false;
    });
  } catch {
    clearWorkbenchStorage();
  }
}

/** 刷新/关页前尽量落盘 */
function handlePageHidePersist() {
  if (tabs.value.length === 0) return;
  if (visible.value) flushActiveEditor();
  persistWorkbenchNow();
}

/** 生成页签会话键 */
function nextSessionKey() {
  sessionSeq += 1;
  return `emr-tpl-${Date.now()}-${sessionSeq}`;
}

/** 空白表单默认值 */
function createEmptyForm(partial?: Partial<TabFormState>): TabFormState {
  return {
    code: '',
    documentTypeCode: '',
    enabled: true,
    name: '',
    scopeLevel: EMR_TEMPLATE_SCOPE_LEVEL.HOSPITAL,
    encounterClassCode: EMR_TEMPLATE_ENCOUNTER_CLASS.IMP,
    organizationId: '',
    ownerPractitionerId: '',
    ...partial,
  };
}

/** 从列表行预填表单（含适用/范围；缺省时用住院，避免打开瞬间默认成门诊） */
function formFromTemplateRow(row?: TemplateDto): TabFormState {
  return createEmptyForm({
    name: row?.name ?? '',
    code: row?.code ?? '',
    documentTypeCode: row?.documentTypeCode ?? '',
    enabled: row?.isEnabled !== false && row?.enabled !== false,
    scopeLevel: row?.scopeLevel?.trim() || EMR_TEMPLATE_SCOPE_LEVEL.HOSPITAL,
    encounterClassCode: row?.encounterClassCode?.trim() || EMR_TEMPLATE_ENCOUNTER_CLASS.IMP,
    organizationId: preserveApiIdForRequest(row?.organizationId) ?? '',
    ownerPractitionerId: preserveApiIdForRequest(row?.ownerPractitionerId) ?? '',
  });
}

/** 新建默认纸面：空白，不预填页眉「医院名称 / 病历」 */
function cloneDefaultDoc(_tab?: EditorTab): IEditorData {
  return defaultCanvasTemplateData();
}

/** 解析所有者姓名：本人用登录名，其它查医务人员主档 */
async function refreshOwnerDisplayName(tab: EditorTab) {
  const id = tab.form.ownerPractitionerId.trim();
  if (!id) {
    tab.ownerDisplayName = '';
    return;
  }
  if (loginPractitionerId.value && id === loginPractitionerId.value && loginUserDisplayName.value) {
    tab.ownerDisplayName = loginUserDisplayName.value;
    return;
  }
  try {
    const res = (await getPractitionerProfileApi(id)) as {
      data?: { name?: string };
      name?: string;
    };
    tab.ownerDisplayName = String(res?.name ?? res?.data?.name ?? '').trim() || id;
  } catch {
    tab.ownerDisplayName = id;
  }
}

/** 切签前把当前编辑器正文写回页签，避免丢改 */
function flushActiveEditor() {
  const tab = activeTab.value;
  if (!tab || tab.loadLoading || suppressDirty) return;
  const data = editorRef.value?.getData?.();
  if (!data) return;
  // 首挂 contentChange 时常先吐空白纸；有库内容时禁止被空稿盖掉
  if (isBlankCanvasData(data) && !isBlankCanvasData(tab.editorData)) return;
  tab.editorData = storeEditorData(data);
  // 引擎补点：吸入基线，关掉时不要当成已修改
  if (editorRef.value?.hasUserEdited?.() !== true) {
    tab.savedPaperJson = fingerprintPaper(data);
  }
}

/** 画布内容变更时标记当前签未保存（装载/回填期间抑制，避免误脏 + 跳过拉库） */
function markActiveDirtyFromEditor() {
  if (suppressDirty) return;
  const tab = activeTab.value;
  if (!tab || tab.mode === 'view' || tab.loadLoading) return;
  const data = editorRef.value?.getData?.();
  // 编辑器刚挂载的空 contentChange 不算脏；否则会跳过下次 getContent，刷新后再开就是空白
  if (isBlankCanvasData(data) && !isBlankCanvasData(tab.editorData)) return;
  if (editorRef.value?.hasUserEdited?.() !== true) {
    if (data) {
      tab.editorData = storeEditorData(data);
      tab.savedPaperJson = fingerprintPaper(data);
    }
    refreshTabDirtyFlag(tab);
    return;
  }
  flushActiveEditor();
  refreshTabDirtyFlag(tab);
}

/** 左侧元数据栏点选：插入当前页签编辑器 */
function handleMetaInsert(
  field: EmrMetadataField,
  choiceDisplay?: 'select' | 'checkbox',
) {
  editorRef.value?.insertMetaField?.(field, choiceDisplay);
}

/** 预填操作期间不把纸面标脏（预填不写入模板） */
async function runWithoutDirty(task: () => void | Promise<void>) {
  suppressDirty = true;
  try {
    await task();
    await nextTick();
    await new Promise<void>((resolve) => {
      requestAnimationFrame(() => requestAnimationFrame(() => resolve()));
    });
  } finally {
    suppressDirty = false;
  }
}

/** 收集纸面 header/main/footer（含表格格）上的元数据 conceptId */
function collectPaperConceptIds(data: IEditorData | null | undefined): string[] {
  const keys = new Set<string>();
  const visit = (els: IElement[] | undefined) => {
    if (!els?.length) return;
    for (const el of els) {
      const key = String(el.control?.conceptId ?? '').trim();
      if (key) keys.add(key);
      const rows = el.trList;
      if (!rows?.length) continue;
      for (const row of rows) {
        for (const cell of row.tdList ?? []) {
          visit(cell.value);
        }
      }
    }
  };
  visit(data?.header);
  visit(data?.main);
  visit(data?.footer);
  return [...keys];
}

/** 给单个槽拼示例值：演示患者优先，否则选项/日期/字段名 */
function samplePreviewMetaValue(
  fieldKey: string,
  field: EmrMetadataField | undefined,
): string {
  const demo = String(DEMO_PATIENT_METADATA[fieldKey] ?? '').trim();
  if (demo) return demo;
  const firstOpt = field?.options?.find((opt) =>
    String(opt.label ?? opt.code ?? '').trim(),
  );
  if (firstOpt) return String(firstOpt.label ?? firstOpt.code ?? '').trim();
  const kind = `${field?.dataType ?? ''} ${field?.controlType ?? ''}`.toLowerCase();
  if (kind.includes('datetime')) return '2026-10-05 09:30';
  if (kind.includes('date')) return '2026-10-05';
  if (kind.includes('number') || kind.includes('integer')) return '1';
  return (field?.label || fieldKey).trim();
}

/** 按纸面已有槽填示例内容，只看版式 */
async function handlePreviewFill() {
  if (!editorRef.value) {
    ElMessage.warning('请先打开模板纸面');
    return;
  }
  previewFillLoading.value = true;
  try {
    await loadCatalog();
    const paperKeys = collectPaperConceptIds(editorRef.value.getData?.() ?? null);
    if (!paperKeys.length) {
      ElMessage.warning('当前模板没有可预填的元数据槽');
      return;
    }
    const byKey = new Map(catalog.value.map((item) => [item.fieldKey, item]));
    const values: Record<string, string> = {};
    // 只填纸面上出现的槽，避免把目录里其它字段硬塞进去
    for (const key of paperKeys) {
      const sample = samplePreviewMetaValue(key, byKey.get(key));
      if (sample) values[key] = sample;
    }
    if (!Object.keys(values).length) {
      ElMessage.warning('当前模板没有可预填的元数据槽');
      return;
    }
    await runWithoutDirty(() => {
      editorRef.value?.applyHostMetadata?.(values, true);
    });
    previewApplied.value = true;
    ElMessage.success('已填入示例内容，保存时不会写入模板');
  } finally {
    previewFillLoading.value = false;
  }
}

/** 清掉预填值，槽位回到空 */
async function handlePreviewClear() {
  const data = editorRef.value?.getData?.();
  if (!data) return;
  const stripped = stripAllFillableValuesFromContentJson(wrapCanvasPayload(data));
  const next = toCanvasEditorData(stripped);
  await runWithoutDirty(() => {
    editorRef.value?.setData?.(next);
    const tab = activeTab.value;
    if (tab) tab.editorData = storeEditorData(next);
  });
  previewApplied.value = false;
  ElMessage.success('已清除预填');
}

/** 预填 / 清除共用一个按钮 */
function handlePreviewToggle() {
  if (previewApplied.value) {
    void handlePreviewClear();
    return;
  }
  void handlePreviewFill();
}

/** 激活指定页签；拉正文中不拍快照，避免对着正在销毁的实例 getData */
async function activateTab(sessionKey: string) {
  if (!sessionKey || sessionKey === activeKey.value) return;
  flushActiveEditor();
  suppressDirty = true;
  activeKey.value = sessionKey;
  previewApplied.value = false;
  await nextTick();
  const tab = activeTab.value;
  if (tab && !tab.dirty && !tab.loadLoading) await recaptureActiveTabSaved(tab);
  suppressDirty = false;
}

/** 清空页签状态（不改 visible，由调用方控制） */
function resetWorkbenchState() {
  suppressDirty = false;
  for (const t of tabs.value) {
    t.loadGen += 1;
  }
  tabs.value = [];
  activeKey.value = '';
  editorRef.value = null;
  previewApplied.value = false;
  minimized.value = false;
  clearWorkbenchStorage();
}

/** 关闭整个工作台并清空页签 */
function closeWorkbench() {
  minimized.value = false;
  if (visible.value) {
    closingConfirmed = true;
    visible.value = false;
  }
  resetWorkbenchState();
}

/**
 * 最小化：隐藏弹窗但保留页签与未保存内容。
 * 仅标题栏右上角「最小化」走此路径；Esc /「关闭」仍是真正关掉。
 */
function handleMinimize() {
  if (!visible.value || tabs.value.length === 0) return;
  flushActiveEditor();
  minimizePending = true;
  minimized.value = true;
  visible.value = false;
  persistWorkbenchNow();
  ElMessage.info('已最小化，可从底栏左侧恢复');
}

/** 从浮条或再次打开入口恢复全屏工作台 */
async function restoreWorkbench() {
  if (tabs.value.length === 0) return;
  minimized.value = false;
  const tab = activeTab.value;
  const needReload =
    !!tab?.templateId &&
    (tab.mode === 'edit' || tab.mode === 'view') &&
    (!tab.dirty || isBlankCanvasData(tab.editorData));
  // 要重拉就先别挂编辑器，避免空白实例和灌纸抢主线程
  if (needReload && tab) tab.loadLoading = true;
  showWorkbenchDialog();
  await nextTick();
  if (needReload && tab?.templateId) {
    await loadContentById(tab, tab.templateId);
  } else if (tab && !tab.editorData) {
    ensureEditorData(tab);
    tab.contentMountKey += 1;
  }
}

/** 关闭工作台前：有未保存页签则确认（明确丢稿） */
async function handleCloseWorkbench() {
  flushActiveEditor();
  const dirtyTabs = tabs.value.filter((t) => computeTabDirty(t));
  if (dirtyTabs.length > 0) {
    try {
      await ElMessageBox.confirm(
        `有 ${dirtyTabs.length} 个模板未保存，关闭后将丢失未保存修改，是否继续？`,
        '关闭工作台',
        { type: 'warning', confirmButtonText: '仍要关闭', cancelButtonText: '取消' },
      );
    } catch {
      return;
    }
  }
  closeWorkbench();
}

/**
 * 弹窗 before-close：
 * - 业务已确认关闭 → 清空会话
 * - 主动最小化 → 只隐藏保活
 * - Esc → 与「关闭」相同：脏签确认后真正关掉（要保活用「最小化」）
 */
function handleDialogClose(done: () => void) {
  if (closingConfirmed) {
    closingConfirmed = false;
    resetWorkbenchState();
    done();
    return;
  }
  if (minimizePending) {
    minimizePending = false;
    done();
    return;
  }
  void (async () => {
    flushActiveEditor();
    const dirtyTabs = tabs.value.filter((t) => computeTabDirty(t));
    if (dirtyTabs.length > 0) {
      try {
        await ElMessageBox.confirm(
          `有 ${dirtyTabs.length} 个模板未保存，关闭后将丢失未保存修改，是否继续？`,
          '关闭工作台',
          { type: 'warning', confirmButtonText: '仍要关闭', cancelButtonText: '取消' },
        );
      } catch {
        return;
      }
    }
    resetWorkbenchState();
    done();
  })();
}

/** 打开前：已展开或已最小化则保留会话；否则清空（关窗必须拆掉上一只编辑器） */
function prepareOpenSession() {
  if (visible.value) {
    flushActiveEditor();
    minimized.value = false;
    return;
  }
  if (minimized.value && tabs.value.length > 0) {
    minimized.value = false;
    return;
  }
  resetWorkbenchState();
}

/** 关闭单个页签；脏签需确认；最后一个签关闭时收起工作台 */
async function handleCloseTab(sessionKey: string, event?: Event) {
  event?.stopPropagation();
  const tab = tabs.value.find((t) => t.sessionKey === sessionKey);
  if (!tab) return;
  if (sessionKey === activeKey.value) {
    flushActiveEditor();
  }
  if (computeTabDirty(tab)) {
    try {
      await ElMessageBox.confirm(`「${tabLabel(tab)}」尚未保存，确定关闭？`, '关闭页签', {
        type: 'warning',
        confirmButtonText: '关闭',
        cancelButtonText: '取消',
      });
    } catch {
      return;
    }
  }
  const idx = tabs.value.findIndex((t) => t.sessionKey === sessionKey);
  tabs.value = tabs.value.filter((t) => t.sessionKey !== sessionKey);
  if (tabs.value.length === 0) {
    closeWorkbench();
    return;
  }
  if (activeKey.value === sessionKey) {
    const next = tabs.value[Math.min(idx, tabs.value.length - 1)];
    if (next) await activateTab(next.sessionKey);
  }
}

/** 复制建议名称：空则用默认；已含「(副本)」则不再重复追加 */
function suggestCopyName(name: string) {
  const t = name.trim();
  if (!t) return '未命名 (副本)';
  if (t.includes('(副本)')) return t;
  return `${t} (副本)`;
}

/** getContent 成功后：清空 ID、切新建态；编码留空，保存时由后端分配 */
function applyCopyPrefillFromDto(tab: EditorTab) {
  tab.templateId = null;
  tab.mode = 'create';
  tab.codeLocked = false;
  tab.form.name = suggestCopyName(tab.form.name);
  tab.form.code = '';
  tab.dirty = true;
}

/** 将接口 content 转成画布 data */
function contentToEditorData(raw: unknown): IEditorData {
  return toCanvasEditorData(raw);
}

/** 详情 DTO → 左侧表单（不含正文） */
function applyFormFromDto(tab: EditorTab, dto: TemplateContentDto) {
  tab.form.name = dto.name ?? tab.form.name;
  tab.form.code = dto.code ?? tab.form.code;
  tab.form.documentTypeCode = dto.documentTypeCode ?? tab.form.documentTypeCode;
  tab.form.enabled = dto.isEnabled !== false && dto.enabled !== false;
  tab.form.scopeLevel =
    dto.scopeLevel?.trim() || tab.form.scopeLevel || EMR_TEMPLATE_SCOPE_LEVEL.HOSPITAL;
  tab.form.encounterClassCode =
    dto.encounterClassCode?.trim() ||
    tab.form.encounterClassCode ||
    EMR_TEMPLATE_ENCOUNTER_CLASS.IMP;
  tab.form.organizationId =
    preserveApiIdForRequest(dto.organizationId) ?? tab.form.organizationId ?? '';
  const ownerFromDto = preserveApiIdForRequest(dto.ownerPractitionerId);
  tab.form.ownerPractitionerId =
    ownerFromDto ?? (tab.form.ownerPractitionerId || loginPractitionerId.value || '');
  tab.ownerDisplayName = String(dto.ownerPractitionerName ?? '').trim();
  applyScopeFieldDefaults(tab, tab.form.scopeLevel);
  void refreshOwnerDisplayName(tab);
}

/** 将详情 DTO 写入页签表单并挂载画布 */
function applyContentDto(tab: EditorTab, dto: TemplateContentDto) {
  applyFormFromDto(tab, dto);
  tab.editorData = storeEditorData(contentToEditorData(dto.content));
}

async function loadOrganizationOptions() {
  try {
    const response = await getOrganizationApiByLoginUser();
    const list = unwrapApiList<{ id?: number | string; name?: string; displayName?: string }>(
      response,
    );
    organizationOptions.value = list
      .map((item) => {
        const value = preserveApiIdForRequest(item.id);
        if (!value) return null;
        const label = (item.name ?? item.displayName ?? value).trim() || value;
        return { label, value };
      })
      .filter((x): x is { label: string; value: string } => x != null);
  } catch {
    organizationOptions.value = [];
  }
}

/** 供父组件在文书类型字典就绪后注入下拉选项 */
function setDocumentTypeOptions(options: FormItemOption[]) {
  documentTypeOptions.value = options;
}

/** 保证页签始终有可挂载的纸面，避免加载失败后正文区整片空白 */
function ensureEditorData(tab: EditorTab) {
  if (!tab.editorData) {
    tab.editorData = storeEditorData(cloneDefaultDoc(tab));
  }
}

/** 页签推进 reactive 数组后，必须拿数组里那份再改，否则转圈清不掉 */
function liveTabOf(tab: EditorTab): EditorTab {
  return tabs.value.find((item) => item.sessionKey === tab.sessionKey) ?? tab;
}

/**
 * 拉模板正文。遮罩只盖接口；纸面就绪后再挂新编辑器。
 * 禁止对旧实例 setData；关窗必须拆掉编辑器再挂新的。
 */
async function loadContentById(input: EditorTab, id: string) {
  let tab = liveTabOf(input);
  const gen = ++tab.loadGen;
  tab.loadLoading = true;
  tab.editorData = null;
  suppressDirty = true;
  try {
    const res = await getTemplateContentApi({ templateId: id });
    tab = liveTabOf(tab);
    if (gen !== tab.loadGen) return;
    if (!res) {
      ElMessage.error('模板不存在或已被删除');
      tab.pendingCopyAfterLoad = false;
      return;
    }
    applyFormFromDto(tab, res);
    // 先关遮罩并等一拍：v-loading 卸 mask 走动画帧，立刻灌大模板会把转圈冻住
    tab.loadLoading = false;
    await new Promise<void>((resolve) => {
      window.setTimeout(resolve, 50);
    });
    tab = liveTabOf(tab);
    if (gen !== tab.loadGen) return;
    tab.editorData = markRaw(contentToEditorData(res.content));
    tab.contentMountKey += 1;
    if (tab.pendingCopyAfterLoad) {
      tab.pendingCopyAfterLoad = false;
      applyCopyPrefillFromDto(tab);
    } else {
      tab.dirty = false;
      tab.savedFormJson = snapshotPlainObject(tab.form);
      tab.savedPaperJson = '';
    }
  } catch (error) {
    tab = liveTabOf(tab);
    if (gen !== tab.loadGen) return;
    console.error(error);
    tab.pendingCopyAfterLoad = false;
    ElMessage.error('加载模板失败');
  } finally {
    tab = liveTabOf(tab);
    if (gen === tab.loadGen) {
      ensureEditorData(tab);
      tab.loadLoading = false;
      suppressDirty = false;
      if (!tab.pendingCopyAfterLoad && tab.mode !== 'view') {
        void recaptureActiveTabSaved(tab);
      }
    }
  }
}

/** 创建空白新建页签（不自动打开弹窗） */
function createBlankTab(defaultDocumentTypeCode?: string): EditorTab {
  const tab: EditorTab = {
    sessionKey: nextSessionKey(),
    mode: 'create',
    templateId: null,
    codeLocked: false,
    dirty: false,
    loadLoading: false,
    pendingCopyAfterLoad: false,
    ownerDisplayName: '',
    form: createEmptyForm({
      documentTypeCode: defaultDocumentTypeCode?.trim() || '',
    }),
    editorData: null,
    savedFormJson: '',
    savedPaperJson: '',
    contentMountKey: 0,
    loadGen: 0,
  };
  tab.editorData = storeEditorData(cloneDefaultDoc(tab));
  captureTabSaved(tab);
  return tab;
}

/** 会话轨「新建」：再开一个空白新建签 */
async function handleAddTab() {
  flushActiveEditor();
  const tab = createBlankTab(activeTab.value?.form.documentTypeCode);
  tabs.value.push(tab);
  await activateTab(tab.sessionKey);
}

/**
 * 弹窗内「复制为新模板」：不调后端 copy 接口，基于当前表单与文档深拷贝后新开签。
 */
async function handleCopyAsNew() {
  const source = activeTab.value;
  if (!source || source.templateId === null) return;
  flushActiveEditor();
  const tab: EditorTab = {
    sessionKey: nextSessionKey(),
    mode: 'create',
    templateId: null,
    codeLocked: false,
    dirty: true,
    loadLoading: false,
    pendingCopyAfterLoad: false,
    ownerDisplayName: source.ownerDisplayName,
    form: {
      ...source.form,
      name: suggestCopyName(source.form.name),
      code: '',
    },
    editorData: source.editorData
      ? storeEditorData(source.editorData)
      : storeEditorData(cloneDefaultDoc(source)),
    savedFormJson: '',
    savedPaperJson: '',
    contentMountKey: 0,
    loadGen: 0,
  };
  tabs.value.push(tab);
  await activateTab(tab.sessionKey);
  ElMessage.success('已新开复制页签，修改名称后保存即可（编码由后端生成）');
}

/** 若同模板已在编辑/查看签中打开，直接切过去 */
function findExistingTab(templateId: string, mode: 'edit' | 'view') {
  return tabs.value.find((t) => t.templateId === templateId && t.mode === mode) ?? null;
}

/** 打开入口串行，避免双击把 loadGen 打乱、转圈清不掉 */
let openChain: Promise<void> = Promise.resolve();

/**
 * 打开工作台页签。
 * - 工作台已开时追加页签，支持多开
 * - 同 ID 的 edit/view 复用已有签
 */
async function open(options: {
  defaultDocumentTypeCode?: string;
  documentTypeOptions?: FormItemOption[];
  mode: 'copy' | 'create' | 'edit' | 'view';
  row?: TemplateDto;
}) {
  const run = openChain.then(() => openNow(options));
  openChain = run.then(
    () => undefined,
    () => undefined,
  );
  await run;
}

/** 真正开签：关窗后再开会先等上一只弹窗拆完 */
async function openNow(options: {
  defaultDocumentTypeCode?: string;
  documentTypeOptions?: FormItemOption[];
  mode: 'copy' | 'create' | 'edit' | 'view';
  row?: TemplateDto;
}) {
  if (options.documentTypeOptions) {
    setDocumentTypeOptions(options.documentTypeOptions);
  }
  await loadOrganizationOptions();

  const reopenFromClosed = !visible.value && !minimized.value;
  prepareOpenSession();
  if (reopenFromClosed && !dialogFullyClosed) {
    await waitDialogFullyClosed();
  }

  if (options.mode === 'create') {
    const tab = createBlankTab(options.defaultDocumentTypeCode);
    tabs.value.push(tab);
    showWorkbenchDialog();
    await activateTab(tab.sessionKey);
    return;
  }

  const id = options.row?.id;
  if (id === undefined || id === null || id === '') {
    ElMessage.error('缺少模板 ID');
    return;
  }
  const strId = String(id).trim();
  if (!strId) {
    ElMessage.error('模板 ID 无效');
    return;
  }

  if (options.mode === 'edit' || options.mode === 'view') {
    const existed = findExistingTab(strId, options.mode);
    if (existed) {
      const keepDraft = existed.dirty && !isBlankCanvasData(existed.editorData);
      // 要重拉就先卸编辑器，避免旧实例还在时再灌一份
      if (!keepDraft) existed.loadLoading = true;
      showWorkbenchDialog();
      await activateTab(existed.sessionKey);
      if (keepDraft) {
        ensureEditorData(existed);
        existed.loadLoading = false;
        return;
      }
      await loadContentById(existed, strId);
      return;
    }
  }

  if (options.mode === 'copy') {
    const tab: EditorTab = {
      sessionKey: nextSessionKey(),
      mode: 'create',
      templateId: null,
      codeLocked: false,
      dirty: true,
      loadLoading: true,
      pendingCopyAfterLoad: true,
      ownerDisplayName: String(options.row?.ownerPractitionerName ?? '').trim(),
      form: formFromTemplateRow(options.row),
      editorData: storeEditorData(cloneDefaultDoc()),
      savedFormJson: '',
      savedPaperJson: '',
      contentMountKey: 0,
      loadGen: 0,
    };
    tabs.value.push(tab);
    showWorkbenchDialog();
    await activateTab(tab.sessionKey);
    await loadContentById(tab, strId);
    return;
  }

  const tab: EditorTab = {
    sessionKey: nextSessionKey(),
    mode: options.mode,
    templateId: strId,
    codeLocked: options.mode === 'edit',
    dirty: false,
    // 先 loading：正文回来之前不挂编辑器
    loadLoading: true,
    pendingCopyAfterLoad: false,
    ownerDisplayName: String(options.row?.ownerPractitionerName ?? '').trim(),
    form: formFromTemplateRow(options.row),
    editorData: storeEditorData(cloneDefaultDoc()),
    savedFormJson: '',
    savedPaperJson: '',
    contentMountKey: 0,
    loadGen: 0,
  };
  tabs.value.push(tab);
  showWorkbenchDialog();
  await activateTab(tab.sessionKey);
  await loadContentById(tab, strId);
}

/** 提交当前页签到模板服务；成功后关签并刷新列表 */
async function handleSave() {
  const tab = activeTab.value;
  if (!tab || tab.mode === 'view') return;
  await nextTick();
  flushActiveEditor();
  const name = tab.form.name.trim();
  if (!name) {
    ElMessage.warning('请填写模板名称');
    return;
  }
  const data = tab.editorData ?? cloneDefaultDoc(tab);
  // 只组信封对象；stringify / 清空患者元数据值由 create/update API 内 serializeEmrTemplateContent 做一次
  const contentPayload = wrapCanvasPayload(data);
  const documentTypeCode = tab.form.documentTypeCode.trim() || undefined;
  const scopeLevel = tab.form.scopeLevel.trim();
  const encounterClassCode = tab.form.encounterClassCode.trim();
  if (!encounterClassCode) {
    ElMessage.warning('请选择适用就诊类别');
    return;
  }
  if (!scopeLevel) {
    ElMessage.warning('请选择使用范围');
    return;
  }
  if (scopeLevel === EMR_TEMPLATE_SCOPE_LEVEL.DEPARTMENT && !tab.form.organizationId.trim()) {
    ElMessage.warning('科室模板请选择适用科室');
    return;
  }
  if (scopeLevel === EMR_TEMPLATE_SCOPE_LEVEL.PERSONAL && !tab.form.ownerPractitionerId.trim()) {
    ElMessage.warning('个人模板缺少医务人员 ID，请确认账号已关联 practitioner');
    return;
  }

  const scopePayload = {
    scopeLevel,
    encounterClassCode,
    organizationId:
      scopeLevel === EMR_TEMPLATE_SCOPE_LEVEL.DEPARTMENT ? tab.form.organizationId : undefined,
    ownerPractitionerId:
      scopeLevel === EMR_TEMPLATE_SCOPE_LEVEL.PERSONAL ? tab.form.ownerPractitionerId : undefined,
  };

  const isCreate = tab.mode === 'create';
  saveLoadingRef.value = true;
  try {
    if (isCreate) {
      // 编码由后端分配，前端不传 code
      const created = await createTemplateApi({
        content: contentPayload,
        documentTypeCode,
        enabled: tab.form.enabled,
        name,
        ...scopePayload,
      });
      const newId = preserveApiIdForRequest(created?.id);
      if (newId) {
        tab.templateId = newId;
        tab.mode = 'edit';
        tab.codeLocked = true;
        tab.form.code = String(created?.code ?? '').trim();
        // 保存响应回填适用/范围，避免后续再开或 HMR 后丢值
        if (created?.scopeLevel?.trim()) {
          tab.form.scopeLevel = created.scopeLevel.trim();
        }
        if (created?.encounterClassCode?.trim()) {
          tab.form.encounterClassCode = created.encounterClassCode.trim();
        }
      }
    } else {
      if (tab.templateId === null) return;
      const updated = await updateTemplateApi({
        content: contentPayload,
        documentTypeCode,
        enabled: tab.form.enabled,
        id: tab.templateId,
        name,
        ...scopePayload,
      });
      if (updated?.scopeLevel?.trim()) {
        tab.form.scopeLevel = updated.scopeLevel.trim();
      }
      if (updated?.encounterClassCode?.trim()) {
        tab.form.encounterClassCode = updated.encounterClassCode.trim();
      }
    }
    tab.dirty = false;
    captureTabSaved(tab);
    ElMessage.success(isCreate ? '新建成功' : '保存成功');
    emit('success');
  } catch (error) {
    const msg = error instanceof Error ? error.message : '保存失败';
    ElMessage.error(msg);
  } finally {
    saveLoadingRef.value = false;
  }
}

/** 把最小化条状态推给列表底栏 */
function emitDockChange() {
  emit('dock-change', {
    show: showDock.value,
    title: dockTitle.value,
    dirtyCount: dockDirtyCount.value,
  });
}

watch(
  [tabs, activeKey, minimized],
  () => {
    // 拉正文期间不要深遍历 tabs 落盘，大 JSON + deep watch 会卡主线程
    if (tabs.value.some((t) => t.loadLoading)) return;
    schedulePersistWorkbench();
  },
  { deep: true },
);

watch([showDock, dockTitle, dockDirtyCount], emitDockChange, { immediate: true });

onMounted(() => {
  try {
    localStorage.removeItem(WORKBENCH_STORAGE_KEY_LEGACY);
    localStorage.removeItem(WORKBENCH_STORAGE_KEY_LEGACY_V1);
  } catch {
    /* ignore */
  }
  hydrateWorkbenchFromStorage();
  emitDockChange();
  window.addEventListener('pagehide', handlePageHidePersist);
  window.addEventListener('beforeunload', handlePageHidePersist);
});

onBeforeUnmount(() => {
  if (persistTimer) clearTimeout(persistTimer);
  window.removeEventListener('pagehide', handlePageHidePersist);
  window.removeEventListener('beforeunload', handlePageHidePersist);
  if (tabs.value.length > 0) {
    if (visible.value) flushActiveEditor();
    persistWorkbenchNow();
  }
  emit('dock-change', { show: false, title: '', dirtyCount: 0 });
});

defineExpose({
  open,
  setDocumentTypeOptions,
  restore: restoreWorkbench,
  minimize: handleMinimize,
  close: handleCloseWorkbench,
});
</script>

<template>
  <ElDialog
    v-model="visible"
    title="病历模板"
    fullscreen
    append-to-body
    destroy-on-close
    :close-on-click-modal="false"
    :before-close="handleDialogClose"
    class="emr-canvas-template-editor-dialog"
    :show-close="false"
    @closed="onDialogClosed"
  >
    <div class="emr-tpl-ws">
      <aside class="emr-tpl-ws__rail" aria-label="属性与元数据">
        <div class="emr-tpl-ws__rail-top">
          <span class="emr-tpl-ws__rail-title">模板工作台</span>
        </div>
        <template v-if="activeTab">
          <section class="emr-tpl-ws__props" aria-label="模板属性">
            <div class="emr-tpl-ws__props-head">
              <span>模板属性</span>
              <em>必填</em>
            </div>
            <label class="emr-tpl-ws__field is-name">
              <span>名称</span>
              <ElInput
                v-model="activeTab.form.name"
                class="emr-tpl-ws__name-input"
                placeholder="模板名称"
                :disabled="readOnly"
                maxlength="128"
              />
            </label>
            <label v-if="activeTab.mode !== 'create'" class="emr-tpl-ws__field is-code">
              <span>编码</span>
              <ElInput v-model="activeTab.form.code" disabled maxlength="64" />
            </label>
            <label class="emr-tpl-ws__field is-doc">
              <span>文书</span>
              <ElSelect
                v-model="activeTab.form.documentTypeCode"
                placeholder="可选"
                clearable
                filterable
                :disabled="readOnly"
              >
                <ElOption
                  v-for="opt in documentTypeOptions"
                  :key="String(opt.value)"
                  :label="opt.label"
                  :value="opt.value as string"
                />
              </ElSelect>
            </label>
            <label class="emr-tpl-ws__field is-enc">
              <span>适用</span>
              <ElSelect
                v-model="activeTab.form.encounterClassCode"
                placeholder="就诊"
                :disabled="readOnly"
              >
                <ElOption
                  v-for="opt in EMR_TEMPLATE_ENCOUNTER_CLASS_OPTIONS"
                  :key="opt.value"
                  :label="opt.label"
                  :value="opt.value"
                />
              </ElSelect>
            </label>
            <label class="emr-tpl-ws__field is-scope">
              <span>范围</span>
              <ElSelect
                v-model="activeTab.form.scopeLevel"
                placeholder="范围"
                :disabled="readOnly"
              >
                <ElOption
                  v-for="opt in EMR_TEMPLATE_SCOPE_LEVEL_OPTIONS"
                  :key="opt.value"
                  :label="opt.label"
                  :value="opt.value"
                />
              </ElSelect>
            </label>
            <label v-if="showOrganizationField" class="emr-tpl-ws__field is-org">
              <span>科室</span>
              <ElSelect
                v-model="activeTab.form.organizationId"
                placeholder="科室"
                filterable
                :disabled="readOnly"
              >
                <ElOption
                  v-for="opt in organizationOptions"
                  :key="opt.value"
                  :label="opt.label"
                  :value="opt.value"
                />
              </ElSelect>
            </label>
            <label v-if="showOwnerField" class="emr-tpl-ws__field is-owner">
              <span>所有者</span>
              <ElInput
                :model-value="activeTab.ownerDisplayName || activeTab.form.ownerPractitionerId"
                disabled
                placeholder="当前医务人员"
              />
            </label>
            <label class="emr-tpl-ws__field is-switch">
              <span>启用</span>
              <ElSwitch v-model="activeTab.form.enabled" :disabled="readOnly" />
            </label>
          </section>
          <section class="emr-tpl-ws__preview" aria-label="预填效果">
            <div class="emr-tpl-ws__props-head">
              <span>预填效果</span>
            </div>
            <p class="emr-tpl-ws__preview-hint">
              把纸面元数据槽填上示例内容看版式，保存不会写入模板
            </p>
            <div class="emr-tpl-ws__preview-actions">
              <ElButton
                :type="previewApplied ? 'default' : 'primary'"
                :loading="previewFillLoading"
                @click="handlePreviewToggle"
              >
                {{ previewApplied ? '清除预填' : '预填效果' }}
              </ElButton>
            </div>
          </section>
          <div class="emr-tpl-ws__meta-host">
            <MetadataSidebar
              :can-apply="false"
              :show-apply="false"
              @insert="handleMetaInsert"
            />
          </div>
        </template>
      </aside>

      <div
        class="emr-tpl-ws__stage"
        :class="{ 'is-loading': activeTab?.loadLoading }"
        v-loading="!!activeTab?.loadLoading"
      >
        <header class="emr-tpl-ws__chrome" aria-label="文档页签">
          <div class="emr-tpl-ws__tabs" role="tablist" aria-label="已打开的模板">
            <button
              v-for="tab in tabs"
              :key="tab.sessionKey"
              type="button"
              class="emr-tpl-ws__tab"
              :class="{
                'is-active': tab.sessionKey === activeKey,
                'is-dirty': tab.dirty && tab.mode !== 'view',
              }"
              role="tab"
              :aria-selected="tab.sessionKey === activeKey"
              @click="activateTab(tab.sessionKey)"
            >
              <span class="emr-tpl-ws__tab-dot" aria-hidden="true" />
              <span class="emr-tpl-ws__tab-text">{{ tabLabel(tab) }}</span>
              <span
                class="emr-tpl-ws__tab-close"
                title="关闭页签"
                @click="handleCloseTab(tab.sessionKey, $event)"
              >
                ×
              </span>
            </button>
            <button
              type="button"
              class="emr-tpl-ws__tab-add"
              title="再开一个新建"
              aria-label="再开一个新建"
              @click="handleAddTab"
            >
              +
            </button>
          </div>
          <div class="emr-tpl-ws__win-ctrls" role="group" aria-label="窗口">
            <button
              type="button"
              class="emr-tpl-ws__win-btn"
              title="最小化"
              aria-label="最小化"
              @click="handleMinimize"
            >
              <ElIcon><Minus /></ElIcon>
            </button>
            <button
              type="button"
              class="emr-tpl-ws__win-btn is-close"
              title="关闭"
              aria-label="关闭"
              @click="handleCloseWorkbench"
            >
              <ElIcon><Close /></ElIcon>
            </button>
          </div>
        </header>

        <div v-if="activeTab" class="emr-tpl-ws__editor">
          <!-- 拉正文/关窗期间不挂编辑器；纸面就绪后用当前 data 新建实例 -->
          <CanvasEmrEditor
            v-if="!activeTab.loadLoading && activeTab.editorData"
            :key="`${activeTab.sessionKey}-${activeTab.contentMountKey}`"
            ref="editorRef"
            :model-value="activeTab.editorData"
            :auto-apply-metadata="false"
            :show-metadata-sidebar="false"
            :enable-metadata-quick-insert="!readOnly"
            :show-apply-patient="false"
            :read-only="readOnly"
            @change="markActiveDirtyFromEditor"
          >
            <template #status-actions>
              <button
                v-if="showCopyInDialog"
                type="button"
                class="emr-tpl-ws__copy"
                @click="handleCopyAsNew"
              >
                复制为新模板
              </button>
              <ElButton
                v-if="!readOnly"
                type="primary"
                :loading="saveLoadingRef"
                @click="handleSave"
              >
                保存
              </ElButton>
            </template>
          </CanvasEmrEditor>
        </div>
      </div>
    </div>
  </ElDialog>
</template>
