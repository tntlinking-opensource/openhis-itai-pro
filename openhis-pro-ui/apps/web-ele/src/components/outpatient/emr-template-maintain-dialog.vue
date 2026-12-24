<script setup lang="ts">
import type { IEditorData } from '@hufe921/canvas-editor';

import type { TemplateContentDto, TemplateDto } from '#/api/emr/template';
import type { EmrTemplateStationKind } from '#/views/basic/emr-template/emr-template-scope.constants';

import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue';

import { useUserStore } from '@zxplat/stores';

import { Folder, FolderOpened, Search, Tickets } from '@element-plus/icons-vue';
import {
  ElButton,
  ElCheckbox,
  ElCheckboxGroup,
  ElDialog,
  ElIcon,
  ElInput,
  ElMessage,
  ElMessageBox,
  ElOption,
  ElSelect,
  ElTag,
  ElTree,
} from 'element-plus';

import { getOrganizationApiByLoginUser } from '#/api/core/auth';
import {
  createTemplateApi,
  deleteTemplateApi,
  getTemplateContentApi,
  isEmrTemplateFolder,
  listTemplatesForStationApi,
  serializeEmrTemplateContent,
  updateTemplateApi,
} from '#/api/emr/template';
import CanvasEmrEditor from '#/emr-canvas/components/CanvasEmrEditor.vue';
import { snapshotPlainObject } from '#/emr-canvas/draft/emr-dirty-check';
import {
  defaultCanvasTemplateData,
  isBlankCanvasData,
  toCanvasEditorData,
  wrapCanvasPayload,
} from '#/emr-canvas/utils/emr-content';
import { useAuthStore } from '#/store';
import { unwrapApiList } from '#/utils/api/unwrap-api-list';
import {
  preserveApiIdForRequest,
  resolveLoginPractitionerIdForRequest,
} from '#/utils/format/preserve-api-id';
import { isPresetProgressTemplateCode } from '#/views/basic/emr-template/emr-progress-note.constants';
import {
  EMR_TEMPLATE_ENCOUNTER_CLASS,
  EMR_TEMPLATE_SCOPE_LEVEL,
  EMR_TEMPLATE_STATION_KIND,
} from '#/views/basic/emr-template/emr-template-scope.constants';

defineOptions({ name: 'EmrTemplateMaintainDialog' });

interface Props {
  modelValue: boolean;
  /** 门诊 OUTPATIENT / 住院 INPATIENT */
  stationKind?: EmrTemplateStationKind;
}

const props = withDefaults(defineProps<Props>(), {
  stationKind: EMR_TEMPLATE_STATION_KIND.OUTPATIENT,
});

const emit = defineEmits<{
  changed: [];
  'update:modelValue': [value: boolean];
}>();

interface MaintainTreeNode {
  id: string;
  label: string;
  isGroup?: boolean;
  /** 同表文件夹节点（emr_template.is_folder） */
  isFolder?: boolean;
  /** 文件夹主键（改名/删除用） */
  folderId?: string;
  scope?: 'department' | 'personal';
  template?: TemplateDto;
  children?: MaintainTreeNode[];
}

const userStore = useUserStore();
const authStore = useAuthStore();

const visible = computed({
  get: () => props.modelValue,
  set: (v: boolean) => emit('update:modelValue', v),
});

const treeRef = ref<InstanceType<typeof ElTree>>();
const filterText = ref('');
const treeLoading = ref(false);
const contentLoading = ref(false);
const saveLoading = ref(false);
const allRows = ref<TemplateDto[]>([]);
/** 关闭时是否需要通知父级刷新侧栏模板树 */
const dirtyList = ref(false);
/** 当前编辑区相对已加载快照是否有未保存改动 */
const editorDirty = ref(false);
/** 加载/切换时抑制 dirty 标记 */
const suppressDirty = ref(false);
const savedFormJson = ref('');
const savedPaperJson = ref('');

const selectedId = ref('');
const selectedTpl = ref<null | TemplateDto>(null);
/** 新建草稿（尚未入库） */
const isCreating = ref(false);
/** 表单：适用范围 */
const editScope = ref<'department' | 'personal'>('personal');
/** 表单：挂载文件夹 id（空=未分组） */
const editParentId = ref('');
const editName = ref('');
const editorData = ref<IEditorData | null>(null);
const editorRef = ref<InstanceType<typeof CanvasEmrEditor> | null>(null);
const editorKey = ref(0);
/** 登录科室 id → 名称（分组标题） */
const orgNameMap = ref<Record<string, string>>({});

/** 树右键菜单 */
const ctxMenu = ref<{
  visible: boolean;
  x: number;
  y: number;
  node: MaintainTreeNode | null;
}>({ visible: false, x: 0, y: 0, node: null });

/** 移入文件夹弹窗（单条） */
const moveDialogVisible = ref(false);
const moveSaving = ref(false);
const moveTemplateId = ref('');
const moveScope = ref<'department' | 'personal'>('personal');
const moveTargetFolderId = ref('');

/** 批量添加模板到文件夹 */
const batchDialogVisible = ref(false);
const batchSaving = ref(false);
const batchFolderId = ref('');
const batchFolderName = ref('');
const batchScope = ref<'department' | 'personal'>('personal');
const batchSelectedIds = ref<string[]>([]);
const batchFilter = ref('');

/** 右侧是否处于可编辑会话（已有模板或新建草稿） */
const hasActiveEditor = computed(() => isCreating.value || Boolean(selectedId.value));

/** 当前选中是否为平台预制病程模板（禁止删除） */
const selectedTemplateIsPreset = computed(() =>
  isPresetProgressTemplateCode(selectedTpl.value?.code),
);

/** 同 scope 下的文件夹选项 */
function listFolderOptions(scope: 'department' | 'personal') {
  const list = scope === 'personal' ? personalList.value : departmentList.value;
  return list
    .filter((r) => isEmrTemplateFolder(r))
    .map((r) => ({
      id: preserveApiIdForRequest(r.id) ?? '',
      name: (r.name ?? '').trim() || '未命名文件夹',
    }))
    .filter((r) => r.id);
}

/** 当前移入弹窗可选文件夹（同 scope） */
const moveFolderOptions = computed(() => listFolderOptions(moveScope.value));

/** 右侧表单可选文件夹（随适用范围变化） */
const formFolderOptions = computed(() => listFolderOptions(editScope.value));

/** 批量弹窗：同范围非文件夹模板（可按名称/编码筛） */
const batchCandidates = computed(() => {
  const list = batchScope.value === 'personal' ? personalList.value : departmentList.value;
  const q = batchFilter.value.trim().toLowerCase();
  return list
    .filter((r) => !isEmrTemplateFolder(r))
    .map((r) => {
      const id = preserveApiIdForRequest(r.id) ?? '';
      const name = (r.name ?? '').trim() || (r.code ?? '').trim() || '未命名模板';
      const code = (r.code ?? '').trim();
      const parentId = preserveApiIdForRequest(r.parentId) ?? '';
      return { id, name, code, parentId };
    })
    .filter((r) => r.id)
    .filter((r) => {
      if (!q) return true;
      return r.name.toLowerCase().includes(q) || r.code.toLowerCase().includes(q);
    });
});

type CtxMenuAction = {
  key: string;
  label: string;
  danger?: boolean;
  divided?: boolean;
};

/** 按节点类型生成右键菜单项 */
const ctxMenuActions = computed<CtxMenuAction[]>(() => {
  const node = ctxMenu.value.node;
  if (!node) return [];
  if (node.isFolder) {
    return [
      { key: 'new-tpl', label: '新建模板' },
      { key: 'batch-add', label: '批量添加模板…' },
      { key: 'rename-folder', label: '改名', divided: true },
      { key: 'delete-folder', label: '删除文件夹', danger: true },
    ];
  }
  if (node.isGroup && node.scope) {
    return [
      { key: 'new-folder', label: '新建文件夹' },
      { key: 'new-tpl', label: '新建模板' },
    ];
  }
  if (node.template && !isEmrTemplateFolder(node.template)) {
    const actions: CtxMenuAction[] = [{ key: 'move-in', label: '移入文件夹…' }];
    if (preserveApiIdForRequest(node.template.parentId)) {
      actions.push({ key: 'move-out', label: '移出文件夹', divided: true });
    }
    return actions;
  }
  return [];
});

const personalList = computed(() => {
  const me = resolveLoginPractitionerIdForRequest(
    userStore.userInfo as Record<string, unknown> | undefined,
  );
  // 仅本人个人模板
  return allRows.value.filter((row) => {
    if (
      String(row.scopeLevel ?? '')
        .trim()
        .toUpperCase() !== EMR_TEMPLATE_SCOPE_LEVEL.PERSONAL
    ) {
      return false;
    }
    const owner = preserveApiIdForRequest(row.ownerPractitionerId) ?? '';
    return Boolean(me && owner && owner === me);
  });
});

const departmentList = computed(() => {
  const loginOrg = preserveApiIdForRequest(authStore.getSelectedOrganization()) ?? '';
  // 仅当前登录科室的科室模板
  return allRows.value.filter((row) => {
    if (
      String(row.scopeLevel ?? '')
        .trim()
        .toUpperCase() !== EMR_TEMPLATE_SCOPE_LEVEL.DEPARTMENT
    ) {
      return false;
    }
    const org = preserveApiIdForRequest(row.organizationId) ?? '';
    return Boolean(loginOrg && org && org === loginOrg);
  });
});

/** 个人分组标题用登录人姓名 */
const personalOwnerLabel = computed(() => {
  const u = userStore.userInfo;
  if (!u) return '';
  return String(u.realName || u.name || u.userName || u.username || '').trim();
});

/** 科室分组标题用登录科室名 */
const departmentOwnerLabel = computed(() => {
  const loginOrg = preserveApiIdForRequest(authStore.getSelectedOrganization()) ?? '';
  if (!loginOrg) return '';
  return orgNameMap.value[loginOrg] || '';
});

/** 范围标题：个人/科室 · 主体（数量） */
function formatGroupLabel(kind: 'department' | 'personal', count: number, subject: string) {
  const base = kind === 'personal' ? '个人模板' : '科室模板';
  const who = subject.trim();
  if (who) return `${base} · ${who}（${count}）`;
  return `${base}（${count}）`;
}

/** 按 parentId 分一层；文件夹行为同表 isFolder 行 */
function buildScopeChildren(
  scope: 'department' | 'personal',
  templates: TemplateDto[],
): MaintainTreeNode[] {
  const toLeaf = (row: TemplateDto): MaintainTreeNode => {
    const id = preserveApiIdForRequest(row.id) ?? '';
    const name = (row.name ?? '').trim() || (row.code ?? '').trim() || '未命名模板';
    return {
      id: id || `tmp-${scope}-${name}`,
      label: name,
      scope,
      template: row,
    };
  };
  const folders = templates.filter((r) => isEmrTemplateFolder(r));
  const leaves = templates.filter((r) => !isEmrTemplateFolder(r));
  const folderIds = new Set(
    folders
      .map((f) => preserveApiIdForRequest(f.id) ?? '')
      .filter(Boolean),
  );
  const buckets = new Map<string, TemplateDto[]>();
  const ungrouped: TemplateDto[] = [];
  for (const row of leaves) {
    const parentId = preserveApiIdForRequest(row.parentId) ?? '';
    if (!parentId || !folderIds.has(parentId)) {
      ungrouped.push(row);
      continue;
    }
    const list = buckets.get(parentId) ?? [];
    list.push(row);
    buckets.set(parentId, list);
  }
  const children: MaintainTreeNode[] = folders.map((folder) => {
    const folderId = preserveApiIdForRequest(folder.id) ?? '';
    const name = (folder.name ?? '').trim() || '未命名文件夹';
    return {
      id: folderId || `folder-${scope}-${name}`,
      label: name,
      isGroup: true,
      isFolder: true,
      folderId,
      scope,
      template: folder,
      children: (buckets.get(folderId) ?? []).map((r) => toLeaf(r)),
    };
  });
  children.push(...ungrouped.map((r) => toLeaf(r)));
  return children;
}

function countNonFolder(list: TemplateDto[]) {
  return list.filter((r) => !isEmrTemplateFolder(r)).length;
}

const treeData = computed<MaintainTreeNode[]>(() => [
  {
    id: 'group-personal',
    label: formatGroupLabel(
      'personal',
      countNonFolder(personalList.value),
      personalOwnerLabel.value,
    ),
    isGroup: true,
    scope: 'personal',
    children: buildScopeChildren('personal', personalList.value),
  },
  {
    id: 'group-department',
    label: formatGroupLabel(
      'department',
      countNonFolder(departmentList.value),
      departmentOwnerLabel.value,
    ),
    isGroup: true,
    scope: 'department',
    children: buildScopeChildren('department', departmentList.value),
  },
]);

/** 从 scopeLevel 归一化表单适用范围 */
function resolveEditScope(scopeLevel?: string | null): 'department' | 'personal' {
  const scope = String(scopeLevel ?? '')
    .trim()
    .toUpperCase();
  if (scope === EMR_TEMPLATE_SCOPE_LEVEL.DEPARTMENT) return 'department';
  return 'personal';
}

/** 医生站新建模板默认文书类型 */
function resolveDefaultDocumentTypeCode(): string {
  if (props.stationKind === EMR_TEMPLATE_STATION_KIND.INPATIENT) {
    return '';
  }
  return 'OUTPATIENT_RECORD';
}

/** 医生站场景对应就诊类别 */
function resolveEncounterClassForStation(): string {
  if (props.stationKind === EMR_TEMPLATE_STATION_KIND.INPATIENT) {
    return EMR_TEMPLATE_ENCOUNTER_CLASS.IMP;
  }
  return EMR_TEMPLATE_ENCOUNTER_CLASS.AMB;
}

/** 登录可选科室 → 名称映射 */
async function loadOrgNameMap() {
  try {
    const response = await getOrganizationApiByLoginUser();
    const list = unwrapApiList<{ id?: number | string; name?: string; displayName?: string }>(
      response,
    );
    const next: Record<string, string> = {};
    for (const item of list) {
      const id = preserveApiIdForRequest(item.id);
      if (!id) continue;
      const name = String(item.name ?? item.displayName ?? '').trim();
      if (name) next[id] = name;
    }
    orgNameMap.value = next;
  } catch {
    orgNameMap.value = {};
  }
}

/** 拉取医生站可见模板，供个人/科室树并列展示 */
async function loadTemplates() {
  treeLoading.value = true;
  try {
    const list = await listTemplatesForStationApi({
      stationKind: props.stationKind,
      enabled: true,
    });
    allRows.value = unwrapApiList<TemplateDto>(list);
  } catch {
    allRows.value = [];
  } finally {
    treeLoading.value = false;
  }
}

/** 将接口 content 转成画布 data；非 Canvas 信封给默认模板纸 */
function contentToEditorData(raw: unknown, documentTitle: string): IEditorData {
  const data = toCanvasEditorData(raw);
  if (!data.main?.length && !data.header?.length) {
    return defaultCanvasTemplateData(documentTitle || '病历');
  }
  return data;
}

/** 清空右侧编辑区 */
function clearEditor() {
  suppressDirty.value = true;
  isCreating.value = false;
  editScope.value = 'personal';
  editParentId.value = '';
  selectedId.value = '';
  selectedTpl.value = null;
  editName.value = '';
  editorData.value = null;
  editorDirty.value = false;
  captureMaintainSaved();
  void nextTick(() => {
    suppressDirty.value = false;
  });
}

/** 记下打开/保存后的名称范围与纸面 */
function captureMaintainSaved() {
  savedFormJson.value = snapshotPlainObject({
    name: editName.value,
    scope: editScope.value,
    parentId: editParentId.value,
  });
  savedPaperJson.value = snapshotPlainObject(editorData.value);
  editorDirty.value = false;
}

/** 等画布挂上后再拍直播纸面 */
function waitMaintainEditorSettle(): Promise<void> {
  return new Promise((resolve) => {
    void nextTick(() => {
      requestAnimationFrame(() => {
        requestAnimationFrame(() => resolve());
      });
    });
  });
}

/** 打开/新建后用直播纸面重拍干净快照，避免引擎补点误脏 */
async function recaptureMaintainSaved() {
  await waitMaintainEditorSettle();
  const live = editorRef.value?.getData?.();
  if (live) editorData.value = live;
  captureMaintainSaved();
}

/** 空纸且表单没改过不算脏；引擎打开后补点不算用户改稿 */
function computeMaintainDirty(): boolean {
  if (suppressDirty.value || !hasActiveEditor.value) return false;
  const formJson = snapshotPlainObject({
    name: editName.value,
    scope: editScope.value,
    parentId: editParentId.value,
  });
  const formChanged = formJson !== savedFormJson.value;
  if (editorRef.value?.hasUserEdited?.() !== true) return formChanged;
  const paper = editorRef.value?.getData?.() ?? editorData.value;
  if (!formChanged && isBlankCanvasData(paper)) return false;
  return formChanged || snapshotPlainObject(paper) !== savedPaperJson.value;
}

/** 未保存时询问是否丢弃 */
async function confirmDiscardIfDirty(): Promise<boolean> {
  if (!computeMaintainDirty()) return true;
  try {
    await ElMessageBox.confirm('当前模板有未保存的修改，是否丢弃？', '提示', {
      type: 'warning',
      confirmButtonText: '丢弃',
      cancelButtonText: '继续编辑',
    });
    return true;
  } catch {
    return false;
  }
}

/** 将详情写入右侧编辑器 */
function applyContentDto(dto: TemplateContentDto, tpl: TemplateDto) {
  suppressDirty.value = true;
  selectedTpl.value = { ...tpl, ...dto };
  editName.value = (dto.name ?? tpl.name ?? '').trim();
  editScope.value = resolveEditScope(dto.scopeLevel ?? tpl.scopeLevel);
  editParentId.value = preserveApiIdForRequest(dto.parentId ?? tpl.parentId) ?? '';
  editorData.value = contentToEditorData(dto.content, editName.value);
  editorKey.value += 1;
  editorDirty.value = false;
  captureMaintainSaved();
  void recaptureMaintainSaved().finally(() => {
    suppressDirty.value = false;
  });
}

/** 选中左侧叶子模板并加载正文 */
async function selectTemplate(tpl: TemplateDto) {
  const id = preserveApiIdForRequest(tpl.id) ?? '';
  if (!id) {
    ElMessage.warning('该模板缺少有效 ID');
    return;
  }
  if (id === selectedId.value && !isCreating.value) return;
  if (!(await confirmDiscardIfDirty())) return;

  isCreating.value = false;
  selectedId.value = id;
  contentLoading.value = true;
  try {
    const res = await getTemplateContentApi({ templateId: id });
    if (!res) {
      ElMessage.error('模板不存在或已被删除');
      clearEditor();
      return;
    }
    applyContentDto(res, tpl);
    await nextTick();
    treeRef.value?.setCurrentKey?.(id);
  } catch {
    clearEditor();
  } finally {
    contentLoading.value = false;
  }
}

/** 进入新建草稿；名称/范围/文件夹在上方表单填写 */
async function startCreate(scope: 'department' | 'personal', parentId?: string) {
  if (!(await confirmDiscardIfDirty())) return;

  if (scope === 'personal') {
    const me = resolveLoginPractitionerIdForRequest(
      userStore.userInfo as Record<string, unknown> | undefined,
    );
    if (!me) {
      ElMessage.warning('当前账号未关联医务人员，无法新建个人模板');
      return;
    }
  } else {
    const orgId = preserveApiIdForRequest(authStore.getSelectedOrganization()) ?? '';
    if (!orgId) {
      ElMessage.warning('请先选择登录科室后再新建科室模板');
      return;
    }
  }

  const name = scope === 'personal' ? '新建个人模板' : '新建科室模板';
  suppressDirty.value = true;
  isCreating.value = true;
  editScope.value = scope;
  editParentId.value = (parentId ?? '').trim();
  selectedId.value = '';
  selectedTpl.value = null;
  editName.value = name;
  editorData.value = defaultCanvasTemplateData(name);
  editorKey.value += 1;
  editorDirty.value = false;
  await recaptureMaintainSaved();
  treeRef.value?.setCurrentKey?.(null as unknown as string);
  suppressDirty.value = false;
}

/** 仅新建同表文件夹（不强制接着建模板）；成功返回 folderId */
async function createFolderOnly(scope: 'department' | 'personal'): Promise<string> {
  if (scope === 'personal') {
    const me = resolveLoginPractitionerIdForRequest(
      userStore.userInfo as Record<string, unknown> | undefined,
    );
    if (!me) {
      ElMessage.warning('当前账号未关联医务人员，无法新建个人文件夹');
      return '';
    }
  } else {
    const orgId = preserveApiIdForRequest(authStore.getSelectedOrganization()) ?? '';
    if (!orgId) {
      ElMessage.warning('请先选择登录科室后再新建科室文件夹');
      return '';
    }
  }

  let folderName = '';
  try {
    const { value } = await ElMessageBox.prompt('请输入文件夹名称', '新建文件夹', {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      inputValue: '新建文件夹',
      inputPattern: /\S+/,
      inputErrorMessage: '文件夹名称不能为空',
    });
    folderName = String(value ?? '').trim();
  } catch {
    return '';
  }
  if (!folderName) return '';

  try {
    const created = await createTemplateApi({
      name: folderName,
      scopeLevel:
        scope === 'personal'
          ? EMR_TEMPLATE_SCOPE_LEVEL.PERSONAL
          : EMR_TEMPLATE_SCOPE_LEVEL.DEPARTMENT,
      encounterClassCode: resolveEncounterClassForStation(),
      organizationId:
        scope === 'department'
          ? (preserveApiIdForRequest(authStore.getSelectedOrganization()) ?? undefined)
          : undefined,
      ownerPractitionerId:
        scope === 'personal'
          ? resolveLoginPractitionerIdForRequest(
              userStore.userInfo as Record<string, unknown> | undefined,
            ) || undefined
          : undefined,
      fromDoctorStation: true,
      folder: true,
      enabled: true,
    });
    dirtyList.value = true;
    await loadTemplates();
    const folderId = preserveApiIdForRequest(created?.id) ?? '';
    if (folderId) {
      ElMessage.success('已新建文件夹');
    }
    return folderId;
  } catch {
    return '';
  }
}

/** 关闭树右键菜单 */
function closeCtxMenu() {
  ctxMenu.value.visible = false;
  ctxMenu.value.node = null;
}

/** 树节点右键：按类型弹出菜单 */
function handleNodeContextmenu(event: Event, data: MaintainTreeNode) {
  const e = event as MouseEvent;
  e.preventDefault();
  e.stopPropagation();
  ctxMenu.value = {
    visible: true,
    x: e.clientX,
    y: e.clientY,
    node: data,
  };
  // 无可用项则立即收起（下一 tick 等 computed 算出）
  void nextTick(() => {
    if (ctxMenuActions.value.length === 0) closeCtxMenu();
  });
}

/** 执行右键菜单项 */
async function handleCtxMenuAction(key: string) {
  const node = ctxMenu.value.node;
  closeCtxMenu();
  if (!node) return;

  if (key === 'new-folder') {
    if (!node.scope) return;
    await createFolderOnly(node.scope);
    return;
  }
  if (key === 'new-tpl') {
    const scope = node.scope || 'personal';
    const parentId = node.isFolder ? node.folderId : undefined;
    await startCreate(scope, parentId);
    return;
  }
  if (key === 'batch-add') {
    openBatchAddDialog(node);
    return;
  }
  if (key === 'rename-folder') {
    await handleRenameFolder(node);
    return;
  }
  if (key === 'delete-folder') {
    await handleDeleteFolder(node);
    return;
  }
  if (key === 'move-in') {
    openMoveDialog(node);
    return;
  }
  if (key === 'move-out') {
    await moveTemplateOut(node);
  }
}

/** 打开「批量添加模板到文件夹」：勾选即归属本夹 */
function openBatchAddDialog(node: MaintainTreeNode) {
  const folderId = (node.folderId ?? '').trim();
  const scope = node.scope;
  if (!folderId || !scope) return;
  batchFolderId.value = folderId;
  batchFolderName.value = (node.label ?? '').trim() || '未命名文件夹';
  batchScope.value = scope;
  batchFilter.value = '';
  const list = scope === 'personal' ? personalList.value : departmentList.value;
  batchSelectedIds.value = list
    .filter((r) => !isEmrTemplateFolder(r))
    .filter((r) => (preserveApiIdForRequest(r.parentId) ?? '') === folderId)
    .map((r) => preserveApiIdForRequest(r.id) ?? '')
    .filter(Boolean);
  batchDialogVisible.value = true;
}

/** 全选当前筛选结果 */
function batchSelectFiltered() {
  const ids = new Set(batchSelectedIds.value);
  for (const row of batchCandidates.value) {
    ids.add(row.id);
  }
  batchSelectedIds.value = [...ids];
}

/** 取消勾选当前筛选结果 */
function batchClearFiltered() {
  const drop = new Set(batchCandidates.value.map((r) => r.id));
  batchSelectedIds.value = batchSelectedIds.value.filter((id) => !drop.has(id));
}

/** 确认批量归属：勾选→本夹；取消勾选且原在本夹→未分组 */
async function confirmBatchAdd() {
  const folderId = batchFolderId.value.trim();
  if (!folderId) return;
  const selected = new Set(batchSelectedIds.value);
  const list = batchScope.value === 'personal' ? personalList.value : departmentList.value;
  const tasks: { id: string; parentId: string }[] = [];
  for (const row of list) {
    if (isEmrTemplateFolder(row)) continue;
    const id = preserveApiIdForRequest(row.id) ?? '';
    if (!id) continue;
    const currentParent = preserveApiIdForRequest(row.parentId) ?? '';
    const wantIn = selected.has(id);
    if (wantIn && currentParent !== folderId) {
      tasks.push({ id, parentId: folderId });
      continue;
    }
    if (!wantIn && currentParent === folderId) {
      tasks.push({ id, parentId: '' });
    }
  }
  if (tasks.length === 0) {
    ElMessage.info('没有需要变更的模板');
    batchDialogVisible.value = false;
    return;
  }
  batchSaving.value = true;
  try {
    for (const task of tasks) {
      await updateTemplateApi({
        id: task.id,
        parentId: task.parentId,
        parentIdSpecified: true,
      });
    }
    ElMessage.success(`已更新 ${tasks.length} 个模板`);
    dirtyList.value = true;
    batchDialogVisible.value = false;
    await loadTemplates();
    if (selectedId.value) {
      const hit = allRows.value.find(
        (r) => (preserveApiIdForRequest(r.id) ?? '') === selectedId.value,
      );
      if (hit) {
        selectedTpl.value = hit;
        editParentId.value = preserveApiIdForRequest(hit.parentId) ?? '';
      }
    }
  } catch {
    // 拦截器已提示
  } finally {
    batchSaving.value = false;
  }
}

/** 打开「移入文件夹」弹窗 */
function openMoveDialog(node: MaintainTreeNode) {
  const tpl = node.template;
  const id = preserveApiIdForRequest(tpl?.id) ?? '';
  const scope = node.scope;
  if (!tpl || !id || !scope || isEmrTemplateFolder(tpl)) return;
  moveTemplateId.value = id;
  moveScope.value = scope;
  moveTargetFolderId.value = preserveApiIdForRequest(tpl.parentId) ?? '';
  moveDialogVisible.value = true;
}

/** 确认移入（空=未分组） */
async function confirmMoveTemplate() {
  const id = moveTemplateId.value.trim();
  if (!id) return;
  moveSaving.value = true;
  try {
    const folderId = String(moveTargetFolderId.value ?? '').trim();
    await updateTemplateApi({
      id,
      parentId: folderId || '',
      parentIdSpecified: true,
    });
    ElMessage.success(folderId ? '已移入文件夹' : '已移出到未分组');
    dirtyList.value = true;
    moveDialogVisible.value = false;
    await loadTemplates();
    if (selectedId.value === id) {
      const hit = allRows.value.find((r) => (preserveApiIdForRequest(r.id) ?? '') === id);
      if (hit) selectedTpl.value = hit;
    }
  } catch {
    // 拦截器已提示
  } finally {
    moveSaving.value = false;
  }
}

/** 快捷：移出文件夹 */
async function moveTemplateOut(node: MaintainTreeNode) {
  const id = preserveApiIdForRequest(node.template?.id) ?? '';
  if (!id) return;
  try {
    await updateTemplateApi({ id, parentId: '', parentIdSpecified: true });
    ElMessage.success('已移出文件夹');
    dirtyList.value = true;
    await loadTemplates();
    if (selectedId.value === id) {
      const hit = allRows.value.find((r) => (preserveApiIdForRequest(r.id) ?? '') === id);
      if (hit) selectedTpl.value = hit;
    }
  } catch {
    // 拦截器已提示
  }
}

/** 重命名同表文件夹行 */
async function handleRenameFolder(node: MaintainTreeNode) {
  const folderId = (node.folderId ?? '').trim();
  const oldName = (node.label ?? '').trim();
  if (!folderId) return;
  let next = '';
  try {
    const { value } = await ElMessageBox.prompt('请输入新的文件夹名称', '重命名文件夹', {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      inputValue: oldName,
      inputPattern: /\S+/,
      inputErrorMessage: '文件夹名称不能为空',
    });
    next = String(value ?? '').trim();
  } catch {
    return;
  }
  if (!next || next === oldName) return;
  try {
    await updateTemplateApi({ id: folderId, name: next });
    ElMessage.success('已重命名');
    dirtyList.value = true;
    await loadTemplates();
  } catch {
    // 拦截器已提示
  }
}

/** 删除同表文件夹：子模板 parent_id 由后端清空 */
async function handleDeleteFolder(node: MaintainTreeNode) {
  const folderId = (node.folderId ?? '').trim();
  const oldName = (node.label ?? '').trim() || '未命名文件夹';
  if (!folderId) return;
  try {
    await ElMessageBox.confirm(
      `确定删除文件夹「${oldName}」吗？其中的模板不会删除，将变为未分组。`,
      '提示',
      { type: 'warning', confirmButtonText: '确定', cancelButtonText: '取消' },
    );
  } catch {
    return;
  }
  try {
    await deleteTemplateApi({ id: folderId });
    ElMessage.success('已删除文件夹');
    dirtyList.value = true;
    await loadTemplates();
  } catch {
    // 拦截器已提示
  }
}

/** 树节点点击：范围/文件夹忽略，叶子加载 */
async function handleNodeClick(data: MaintainTreeNode) {
  if (data.isGroup || data.isFolder || !data.template) return;
  await selectTemplate(data.template);
}

/** 树过滤：按模板名称/编码 */
function filterTreeNode(value: string, data: MaintainTreeNode) {
  if (!value) return true;
  if (data.isGroup) return true;
  const q = value.trim().toLowerCase();
  if (!q) return true;
  const name = (data.label ?? '').toLowerCase();
  const code = String(data.template?.code ?? '').toLowerCase();
  const typeName = String(data.template?.documentTypeName ?? '').toLowerCase();
  return name.includes(q) || code.includes(q) || typeName.includes(q);
}

/** 从画布取当前正文并打成 Canvas 信封 */
function readCanvasContentJson(): string | null {
  const data = editorRef.value?.getData?.() ?? editorData.value;
  if (!data) return null;
  return serializeEmrTemplateContent(wrapCanvasPayload(data));
}

/** 保存：新建走 create，已有走 update */
async function handleSave() {
  const name = editName.value.trim();
  if (!name) {
    ElMessage.warning('模板名称不能为空');
    return;
  }
  await nextTick();
  const contentJson = readCanvasContentJson();
  if (!contentJson) {
    ElMessage.warning('模板正文为空');
    return;
  }

  if (editScope.value === 'personal') {
    const practitionerId = resolveLoginPractitionerIdForRequest(
      userStore.userInfo as Record<string, unknown> | undefined,
    );
    if (!practitionerId) {
      ElMessage.warning('当前账号未关联医务人员，无法保存个人模板');
      return;
    }
  } else {
    const orgId = preserveApiIdForRequest(authStore.getSelectedOrganization()) ?? '';
    if (!orgId) {
      ElMessage.warning('请先选择登录科室后再保存科室模板');
      return;
    }
  }

  const scopeLevel =
    editScope.value === 'personal'
      ? EMR_TEMPLATE_SCOPE_LEVEL.PERSONAL
      : EMR_TEMPLATE_SCOPE_LEVEL.DEPARTMENT;
  const organizationId =
    editScope.value === 'department'
      ? (preserveApiIdForRequest(authStore.getSelectedOrganization()) ?? undefined)
      : undefined;
  const ownerPractitionerId =
    editScope.value === 'personal'
      ? resolveLoginPractitionerIdForRequest(
          userStore.userInfo as Record<string, unknown> | undefined,
        ) || undefined
      : undefined;
  const parentId = String(editParentId.value ?? '').trim();

  if (isCreating.value) {
    saveLoading.value = true;
    try {
      const created = await createTemplateApi({
        name,
        documentTypeCode: resolveDefaultDocumentTypeCode() || undefined,
        scopeLevel,
        encounterClassCode: resolveEncounterClassForStation(),
        organizationId,
        ownerPractitionerId,
        fromDoctorStation: true,
        parentId: parentId || undefined,
        content: contentJson,
        enabled: true,
      });
      ElMessage.success(editScope.value === 'personal' ? '已新建个人模板' : '已新建科室模板');
      editorDirty.value = false;
      dirtyList.value = true;
      isCreating.value = false;
      await loadTemplates();
      const newId = preserveApiIdForRequest(created?.id) ?? '';
      if (newId) {
        const hit = allRows.value.find((r) => (preserveApiIdForRequest(r.id) ?? '') === newId);
        if (hit) {
          await selectTemplate(hit);
          return;
        }
      }
      clearEditor();
    } catch {
      // 拦截器已提示
    } finally {
      saveLoading.value = false;
    }
    return;
  }

  const tpl = selectedTpl.value;
  const id = preserveApiIdForRequest(tpl?.id) ?? selectedId.value;
  if (!id) {
    ElMessage.warning('请先选择模板');
    return;
  }
  saveLoading.value = true;
  try {
    await updateTemplateApi({
      id,
      name,
      content: contentJson,
      scopeLevel,
      encounterClassCode: resolveEncounterClassForStation(),
      organizationId: organizationId ?? '',
      ownerPractitionerId: ownerPractitionerId ?? '',
      parentId,
      parentIdSpecified: true,
    });
    ElMessage.success('已保存');
    captureMaintainSaved();
    dirtyList.value = true;
    if (selectedTpl.value) {
      selectedTpl.value = { ...selectedTpl.value, name };
    }
    await loadTemplates();
  } catch {
    // 拦截器已提示
  } finally {
    saveLoading.value = false;
  }
}

/** 删除当前选中模板（新建草稿仅清空） */
async function handleDelete() {
  if (isCreating.value) {
    if (!(await confirmDiscardIfDirty())) return;
    clearEditor();
    return;
  }
  const tpl = selectedTpl.value;
  const id = preserveApiIdForRequest(tpl?.id) ?? selectedId.value;
  if (!id) {
    ElMessage.warning('请先选择模板');
    return;
  }
  if (isPresetProgressTemplateCode(tpl?.code)) {
    ElMessage.warning('平台预制病程模板不允许删除，仅可编辑内容和名称');
    return;
  }
  const title = editName.value.trim() || (tpl?.name ?? '').trim() || '模板';
  try {
    await ElMessageBox.confirm(`确定删除模板「${title}」吗？删除后不可恢复。`, '提示', {
      type: 'warning',
      confirmButtonText: '确定',
      cancelButtonText: '取消',
    });
  } catch {
    return;
  }
  try {
    await deleteTemplateApi({ id });
    ElMessage.success('已删除');
    dirtyList.value = true;
    clearEditor();
    await loadTemplates();
  } catch {
    // 拦截器已提示
  }
}

/** 关闭前若有未保存改动则确认 */
async function handleBeforeClose(done: () => void) {
  if (!(await confirmDiscardIfDirty())) return;
  done();
}

watch(filterText, (val) => {
  treeRef.value?.filter(val);
});

watch(editName, () => {
  if (!suppressDirty.value && hasActiveEditor.value) {
    editorDirty.value = computeMaintainDirty();
  }
});

watch(editScope, (scope) => {
  if (suppressDirty.value) return;
  const ids = new Set(listFolderOptions(scope).map((f) => f.id));
  if (editParentId.value && !ids.has(editParentId.value)) {
    editParentId.value = '';
  }
  if (hasActiveEditor.value) editorDirty.value = computeMaintainDirty();
});

watch(editParentId, () => {
  if (!suppressDirty.value && hasActiveEditor.value) {
    editorDirty.value = computeMaintainDirty();
  }
});

/** 画布 change：用户没动手则吸入基线，避免打开即未保存 */
function markEditorDirty() {
  if (suppressDirty.value || !hasActiveEditor.value) return;
  if (editorRef.value?.hasUserEdited?.() !== true) {
    const live = editorRef.value?.getData?.();
    if (live) editorData.value = live;
    savedPaperJson.value = snapshotPlainObject(live ?? editorData.value);
  }
  editorDirty.value = computeMaintainDirty();
}

watch(visible, (open) => {
  if (open) {
    dirtyList.value = false;
    filterText.value = '';
    closeCtxMenu();
    clearEditor();
    void Promise.all([loadOrgNameMap(), loadTemplates()]);
    return;
  }
  closeCtxMenu();
  moveDialogVisible.value = false;
  batchDialogVisible.value = false;
  if (dirtyList.value) {
    emit('changed');
  }
});

function onDocPointerDown(ev: Event) {
  if (!ctxMenu.value.visible) return;
  const el = ev.target as HTMLElement | null;
  if (el?.closest?.('.emr-tpl-maintain-ws__ctx')) return;
  closeCtxMenu();
}

onMounted(() => {
  document.addEventListener('pointerdown', onDocPointerDown, true);
});
onBeforeUnmount(() => {
  document.removeEventListener('pointerdown', onDocPointerDown, true);
});
</script>

<template>
  <ElDialog
    v-model="visible"
    title="病历模板维护"
    fullscreen
    append-to-body
    destroy-on-close
    :close-on-click-modal="false"
    :before-close="handleBeforeClose"
    class="emr-tpl-maintain-ws"
  >
    <div class="emr-tpl-maintain-ws__body">
      <!-- 左侧：个人 / 科室并列模板树 -->
      <aside v-loading="treeLoading" class="emr-tpl-maintain-ws__aside">
        <div class="emr-tpl-maintain-ws__aside-toolbar">
          <ElInput
            v-model="filterText"
            clearable
            class="emr-tpl-maintain-ws__search"
            placeholder="搜索模板名称/编码"
          >
            <template #prefix>
              <ElIcon class="emr-tpl-maintain-ws__search-icon"><Search /></ElIcon>
            </template>
          </ElInput>
        </div>
        <ElTree
          ref="treeRef"
          class="emr-tpl-maintain-ws__tree"
          :data="treeData"
          :props="{ children: 'children', label: 'label' }"
          node-key="id"
          highlight-current
          default-expand-all
          :expand-on-click-node="true"
          :current-node-key="selectedId || undefined"
          :filter-node-method="filterTreeNode"
          @node-click="handleNodeClick"
          @node-contextmenu="handleNodeContextmenu"
        >
          <template #default="{ data, node }">
            <div
              class="emr-tpl-maintain-ws__tree-node"
              :class="{
                'emr-tpl-maintain-ws__tree-node--group': data.isGroup,
                'emr-tpl-maintain-ws__tree-node--tpl': !data.isGroup,
              }"
            >
              <ElIcon
                class="emr-tpl-maintain-ws__tree-icon"
                :class="
                  data.isGroup
                    ? 'emr-tpl-maintain-ws__tree-icon--group'
                    : 'emr-tpl-maintain-ws__tree-icon--tpl'
                "
              >
                <FolderOpened v-if="data.isGroup && node.expanded" />
                <Folder v-else-if="data.isGroup" />
                <Tickets v-else />
              </ElIcon>
              <span class="emr-tpl-maintain-ws__tree-label" :title="data.label">
                {{ data.label }}
              </span>
            </div>
          </template>
        </ElTree>
      </aside>

      <!-- 右侧：表单 + 编辑器 -->
      <section class="emr-tpl-maintain-ws__main">
        <div class="emr-tpl-maintain-ws__main-toolbar">
          <template v-if="hasActiveEditor">
            <div class="emr-tpl-maintain-ws__form">
              <div class="emr-tpl-maintain-ws__field">
                <span class="emr-tpl-maintain-ws__field-label">模板名称</span>
                <ElInput
                  v-model="editName"
                  class="emr-tpl-maintain-ws__name"
                  placeholder="请输入模板名称"
                  maxlength="128"
                  show-word-limit
                  clearable
                />
              </div>
              <div class="emr-tpl-maintain-ws__field">
                <span class="emr-tpl-maintain-ws__field-label">适用范围</span>
                <ElSelect v-model="editScope" class="emr-tpl-maintain-ws__scope" placeholder="请选择">
                  <ElOption label="个人" value="personal" />
                  <ElOption label="科室" value="department" />
                </ElSelect>
              </div>
              <div class="emr-tpl-maintain-ws__field">
                <span class="emr-tpl-maintain-ws__field-label">文件夹</span>
                <ElSelect
                  v-model="editParentId"
                  class="emr-tpl-maintain-ws__folder"
                  clearable
                  filterable
                  placeholder="未分组"
                >
                  <ElOption
                    v-for="opt in formFolderOptions"
                    :key="opt.id"
                    :label="opt.name"
                    :value="opt.id"
                  />
                </ElSelect>
              </div>
              <ElTag v-if="isCreating" size="small" type="primary" effect="plain">新建</ElTag>
              <ElTag v-if="editorDirty" size="small" type="danger" effect="plain">未保存</ElTag>
            </div>
          </template>
          <span v-else class="emr-tpl-maintain-ws__empty-title">请从左侧选择模板</span>
        </div>

        <div v-loading="contentLoading" class="emr-tpl-maintain-ws__editor">
          <CanvasEmrEditor
            v-if="hasActiveEditor && editorData"
            :key="editorKey"
            ref="editorRef"
            :model-value="editorData"
            :auto-apply-metadata="false"
            :show-metadata-sidebar="false"
            :show-apply-patient="false"
            @change="markEditorDirty"
          />
          <div v-else class="emr-tpl-maintain-ws__placeholder">
            个人与科室模板并列列出；可新增空白模板，或点选已有模板修改后保存。
          </div>
        </div>
      </section>
    </div>

    <template #footer>
      <div class="emr-tpl-maintain-ws__footer">
        <ElButton @click="visible = false">关闭</ElButton>
        <ElButton
          v-if="hasActiveEditor && (isCreating || !selectedTemplateIsPreset)"
          type="danger"
          plain
          :disabled="contentLoading"
          @click="handleDelete"
        >
          {{ isCreating ? '取消新建' : '删除' }}
        </ElButton>
        <ElButton
          type="primary"
          :loading="saveLoading"
          :disabled="!hasActiveEditor || contentLoading"
          @click="handleSave"
        >
          保存
        </ElButton>
      </div>
    </template>
  </ElDialog>

  <!-- 树右键菜单 -->
  <Teleport to="body">
    <ul
      v-show="ctxMenu.visible && ctxMenuActions.length > 0"
      class="emr-tpl-maintain-ws__ctx"
      :style="{ left: `${ctxMenu.x}px`, top: `${ctxMenu.y}px` }"
      @contextmenu.prevent
    >
      <li
        v-for="act in ctxMenuActions"
        :key="act.key"
        class="emr-tpl-maintain-ws__ctx-item"
        :class="{
          'emr-tpl-maintain-ws__ctx-item--danger': act.danger,
          'emr-tpl-maintain-ws__ctx-item--divided': act.divided,
        }"
        @click="void handleCtxMenuAction(act.key)"
      >
        {{ act.label }}
      </li>
    </ul>
  </Teleport>

  <!-- 已保存模板：移入文件夹 -->
  <ElDialog
    v-model="moveDialogVisible"
    title="移入文件夹"
    width="420px"
    append-to-body
    destroy-on-close
    :close-on-click-modal="false"
  >
    <ElSelect
      v-model="moveTargetFolderId"
      clearable
      filterable
      placeholder="未分组（不放进文件夹）"
      style="width: 100%"
    >
      <ElOption
        v-for="opt in moveFolderOptions"
        :key="opt.id"
        :label="opt.name"
        :value="opt.id"
      />
    </ElSelect>
    <template #footer>
      <ElButton @click="moveDialogVisible = false">取消</ElButton>
      <ElButton type="primary" :loading="moveSaving" @click="void confirmMoveTemplate()">
        确定
      </ElButton>
    </template>
  </ElDialog>

  <!-- 批量添加模板到文件夹 -->
  <ElDialog
    v-model="batchDialogVisible"
    :title="`批量添加到「${batchFolderName}」`"
    width="760px"
    append-to-body
    destroy-on-close
    align-center
    :close-on-click-modal="false"
    class="emr-tpl-maintain-ws__batch-dlg"
  >
    <div class="emr-tpl-maintain-ws__batch-body">
      <div class="emr-tpl-maintain-ws__batch-toolbar">
        <ElInput
          v-model="batchFilter"
          clearable
          placeholder="筛选模板名称 / 编码"
          class="emr-tpl-maintain-ws__batch-filter"
        >
          <template #prefix>
            <ElIcon class="emr-tpl-maintain-ws__search-icon"><Search /></ElIcon>
          </template>
        </ElInput>
        <div class="emr-tpl-maintain-ws__batch-actions">
          <ElButton text type="primary" @click="batchSelectFiltered">全选</ElButton>
          <ElButton text @click="batchClearFiltered">清空</ElButton>
        </div>
      </div>

      <div class="emr-tpl-maintain-ws__batch-meta">
        <span class="emr-tpl-maintain-ws__batch-count">
          已选 <em>{{ batchSelectedIds.length }}</em> / {{ batchCandidates.length }}
        </span>
      </div>

      <div class="emr-tpl-maintain-ws__batch-list">
        <ElCheckboxGroup v-model="batchSelectedIds" class="emr-tpl-maintain-ws__batch-group">
          <div
            v-for="row in batchCandidates"
            :key="row.id"
            class="emr-tpl-maintain-ws__batch-item"
            :class="{
              'emr-tpl-maintain-ws__batch-item--on': batchSelectedIds.includes(row.id),
            }"
          >
            <ElCheckbox :label="row.id" class="emr-tpl-maintain-ws__batch-check">
              <span class="emr-tpl-maintain-ws__batch-name" :title="row.name">{{ row.name }}</span>
              <span
                v-if="row.parentId && row.parentId !== batchFolderId"
                class="emr-tpl-maintain-ws__batch-tag"
              >
                其他夹
              </span>
              <span
                v-else-if="!row.parentId"
                class="emr-tpl-maintain-ws__batch-tag emr-tpl-maintain-ws__batch-tag--muted"
              >
                未分组
              </span>
              <span v-else class="emr-tpl-maintain-ws__batch-tag emr-tpl-maintain-ws__batch-tag--in">
                已在本夹
              </span>
            </ElCheckbox>
          </div>
        </ElCheckboxGroup>
        <p v-if="batchCandidates.length === 0" class="emr-tpl-maintain-ws__batch-empty">
          {{ batchFilter.trim() ? '没有匹配的模板' : '没有可添加的模板' }}
        </p>
      </div>
    </div>
    <template #footer>
      <ElButton @click="batchDialogVisible = false">取消</ElButton>
      <ElButton type="primary" :loading="batchSaving" @click="void confirmBatchAdd()">
        确定
      </ElButton>
    </template>
  </ElDialog>
</template>

<style scoped>
.emr-tpl-maintain-ws__body {
  display: flex;
  min-height: 0;
  flex: 1;
  gap: 0;
  overflow: hidden;
}

.emr-tpl-maintain-ws__aside {
  display: flex;
  width: 280px;
  flex-shrink: 0;
  flex-direction: column;
  overflow: hidden;
  padding-right: 12px;
  border-right: 1px solid var(--el-border-color-lighter);
}

.emr-tpl-maintain-ws__aside-toolbar {
  display: flex;
  flex-shrink: 0;
  margin-bottom: 8px;
}

.emr-tpl-maintain-ws__search {
  --ds-control-border: #b0b5bf;
  width: 100%;
}

.emr-tpl-maintain-ws__search :deep(.el-input__wrapper) {
  box-shadow: 0 0 0 1px var(--ds-control-border) inset !important;
}

.emr-tpl-maintain-ws__search :deep(.el-input__wrapper:hover) {
  box-shadow: 0 0 0 1px var(--el-color-primary-light-5) inset !important;
}

.emr-tpl-maintain-ws__search :deep(.el-input__wrapper.is-focus) {
  box-shadow: 0 0 0 1px var(--el-color-primary) inset !important;
}

.emr-tpl-maintain-ws__batch-filter {
  --ds-control-border: #b0b5bf;
  flex: 1;
  min-width: 0;
}

.emr-tpl-maintain-ws__batch-filter :deep(.el-input__wrapper) {
  box-shadow: 0 0 0 1px var(--ds-control-border) inset !important;
}

.emr-tpl-maintain-ws__batch-filter :deep(.el-input__wrapper:hover) {
  box-shadow: 0 0 0 1px var(--el-color-primary-light-5) inset !important;
}

.emr-tpl-maintain-ws__batch-filter :deep(.el-input__wrapper.is-focus) {
  box-shadow: 0 0 0 1px var(--el-color-primary) inset !important;
}

.emr-tpl-maintain-ws__search-icon {
  font-size: 14px;
  color: var(--el-text-color-placeholder);
}

.emr-tpl-maintain-ws__tree {
  flex: 1;
  overflow: auto;
  min-height: 0;
}

.emr-tpl-maintain-ws__tree :deep(.el-tree) {
  --el-tree-node-indent: 10px;
}

.emr-tpl-maintain-ws__tree :deep(.el-tree-node__content) {
  height: auto;
  min-height: 28px;
  align-items: center;
  padding-top: 2px;
  padding-bottom: 2px;
}

.emr-tpl-maintain-ws__tree-node {
  display: flex;
  flex: 1;
  min-width: 0;
  align-items: center;
  gap: 6px;
  min-height: 28px;
  padding-right: 4px;
}

.emr-tpl-maintain-ws__tree-icon {
  flex-shrink: 0;
  font-size: 14px;
  color: var(--el-text-color-secondary);
}

.emr-tpl-maintain-ws__tree-icon--group {
  color: var(--el-color-warning);
}

.emr-tpl-maintain-ws__tree-icon--tpl {
  color: var(--el-color-primary);
}

.emr-tpl-maintain-ws__tree-label {
  display: block;
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 13px;
  line-height: 1.4;
  color: var(--el-text-color-primary);
}

.emr-tpl-maintain-ws__tree-node--group .emr-tpl-maintain-ws__tree-label {
  font-weight: 500;
}


.emr-tpl-maintain-ws__batch-body {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.emr-tpl-maintain-ws__batch-toolbar {
  display: flex;
  align-items: center;
  gap: 4px 8px;
}

.emr-tpl-maintain-ws__batch-filter {
  flex: 1;
  min-width: 0;
}

.emr-tpl-maintain-ws__batch-actions {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  gap: 2px;
}

.emr-tpl-maintain-ws__batch-actions :deep(.el-button) {
  padding: 4px 8px;
  margin: 0;
}

.emr-tpl-maintain-ws__batch-meta {
  display: flex;
  align-items: baseline;
  padding: 0 2px;
}

.emr-tpl-maintain-ws__batch-count {
  font-size: 13px;
  color: var(--el-text-color-regular);
}

.emr-tpl-maintain-ws__batch-count em {
  margin: 0 2px;
  font-style: normal;
  font-weight: 600;
  color: var(--el-color-primary);
}

.emr-tpl-maintain-ws__batch-list {
  max-height: 480px;
  min-height: 280px;
  overflow: auto;
  padding: 8px;
  background: var(--el-fill-color-blank);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
}

.emr-tpl-maintain-ws__batch-group {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 6px 8px;
  width: 100%;
}

.emr-tpl-maintain-ws__batch-item {
  min-width: 0;
  margin: 0;
  padding: 0;
  border-radius: 6px;
  transition: background-color 0.15s ease;
}

.emr-tpl-maintain-ws__batch-item:hover {
  background: var(--el-fill-color-light);
}

.emr-tpl-maintain-ws__batch-item--on {
  background: var(--el-color-primary-light-9);
}

.emr-tpl-maintain-ws__batch-item--on:hover {
  background: var(--el-color-primary-light-8);
}

.emr-tpl-maintain-ws__batch-check {
  display: flex !important;
  width: 100%;
  height: auto !important;
  margin-right: 0 !important;
  padding: 10px 12px;
  align-items: center;
}

.emr-tpl-maintain-ws__batch-check :deep(.el-checkbox__label) {
  display: flex;
  flex: 1;
  min-width: 0;
  align-items: center;
  gap: 8px;
  color: var(--el-text-color-primary) !important;
  font-weight: 400;
  line-height: 1.4;
  white-space: normal;
}

.emr-tpl-maintain-ws__batch-name {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  font-size: 14px;
  color: var(--el-text-color-primary);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.emr-tpl-maintain-ws__batch-tag {
  flex-shrink: 0;
  padding: 0 6px;
  font-size: 12px;
  line-height: 20px;
  color: var(--el-color-warning);
  background: var(--el-color-warning-light-9);
  border-radius: 4px;
}

.emr-tpl-maintain-ws__batch-tag--muted {
  color: var(--el-text-color-secondary);
  background: var(--el-fill-color);
}

.emr-tpl-maintain-ws__batch-tag--in {
  color: var(--el-color-success);
  background: var(--el-color-success-light-9);
}

.emr-tpl-maintain-ws__batch-empty {
  margin: 36px 0;
  font-size: 13px;
  color: var(--el-text-color-secondary);
  text-align: center;
}

.emr-tpl-maintain-ws__main {
  display: flex;
  min-width: 0;
  min-height: 0;
  flex: 1;
  flex-direction: column;
  overflow: hidden;
  padding-left: 12px;
}

.emr-tpl-maintain-ws__main-toolbar {
  display: flex;
  flex-shrink: 0;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-bottom: 10px;
  min-height: 36px;
}

.emr-tpl-maintain-ws__form {
  display: flex;
  flex: 1;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px 20px;
  min-width: 0;
}

.emr-tpl-maintain-ws__field {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.emr-tpl-maintain-ws__field-label {
  flex-shrink: 0;
  font-size: 13px;
  line-height: 1.2;
  color: var(--el-text-color-primary);
  font-weight: 500;
}

.emr-tpl-maintain-ws__name {
  width: 240px;
  max-width: 32vw;
}

.emr-tpl-maintain-ws__scope {
  width: 110px;
}

.emr-tpl-maintain-ws__folder {
  width: 168px;
}

.emr-tpl-maintain-ws__empty-title {
  font-size: 14px;
  color: var(--el-text-color-secondary);
}

.emr-tpl-maintain-ws__editor {
  display: flex;
  min-width: 0;
  min-height: 0;
  flex: 1;
  flex-direction: column;
  overflow: hidden;
}

.emr-tpl-maintain-ws__editor :deep(.canvas-emr-editor) {
  height: 100%;
  min-height: 0;
  flex: 1;
}

.emr-tpl-maintain-ws__placeholder {
  display: flex;
  flex: 1;
  align-items: center;
  justify-content: center;
  padding: 24px;
  font-size: 14px;
  color: var(--el-text-color-secondary);
  text-align: center;
}

.emr-tpl-maintain-ws__footer {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: flex-end;
  gap: 8px;
}
</style>

<style>
/* 全屏：header / body / footer 纵向占满 */
.emr-tpl-maintain-ws.el-dialog.is-fullscreen {
  display: flex;
  flex-direction: column;
  margin: 0;
}

.emr-tpl-maintain-ws.is-fullscreen .el-dialog__header {
  flex-shrink: 0;
  margin-right: 0;
  padding: 6px 12px 4px;
}

.emr-tpl-maintain-ws.is-fullscreen .el-dialog__title {
  font-size: 15px;
  line-height: 1.25;
}

.emr-tpl-maintain-ws.is-fullscreen .el-dialog__headerbtn {
  top: 6px;
  width: 32px;
  height: 32px;
}

.emr-tpl-maintain-ws.is-fullscreen .el-dialog__body {
  display: flex;
  min-height: 0;
  flex: 1;
  flex-direction: column;
  overflow: hidden;
  padding: 4px 12px 6px;
}

.emr-tpl-maintain-ws.is-fullscreen .el-dialog__footer {
  flex-shrink: 0;
  padding: 0 16px 8px;
}

/* 右键菜单挂 body，不用 scoped */
.emr-tpl-maintain-ws__ctx {
  position: fixed;
  z-index: 5000;
  margin: 0;
  padding: 4px 0;
  list-style: none;
  min-width: 148px;
  background: var(--el-bg-color-overlay, #fff);
  border: 1px solid var(--el-border-color-light);
  border-radius: 6px;
  box-shadow: var(--el-box-shadow-light);
}

.emr-tpl-maintain-ws__ctx-item {
  padding: 7px 14px;
  font-size: 13px;
  line-height: 1.4;
  color: var(--el-text-color-primary);
  cursor: pointer;
  user-select: none;
}

.emr-tpl-maintain-ws__ctx-item:hover {
  background: var(--el-fill-color-light);
}

.emr-tpl-maintain-ws__ctx-item--divided {
  margin-top: 4px;
  border-top: 1px solid var(--el-border-color-lighter);
  padding-top: 8px;
}

.emr-tpl-maintain-ws__ctx-item--danger {
  color: var(--el-color-danger);
}
</style>
