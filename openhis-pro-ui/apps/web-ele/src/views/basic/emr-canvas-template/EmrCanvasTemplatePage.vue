<script setup lang="ts">
import type { DocumentTypeDto } from '#/api/emr/document-type';
import type { QueryTemplateParams, TemplateDto } from '#/api/emr/template';

import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue';

import { Page } from '@zxplat/common-ui';
import { useUserStore } from '@zxplat/stores';

import {
  ElInput,
  ElMessage,
  ElMessageBox,
  ElOption,
  ElPagination,
  ElSelect,
  ElTag,
} from 'element-plus';

import { getPractitionerProfileApi } from '#/api/basic/practitioner';
import { getOrganizationApiByLoginUser } from '#/api/core/auth';
import { deleteDocumentTypeApi, getDocumentTypeListApi } from '#/api/emr/document-type';
import { deleteTemplateApi, getTemplateListApi } from '#/api/emr/template';
import { useRequest } from '#/hooks/use-request';
import { useAuthStore } from '#/store';
import { unwrapApiList } from '#/utils/api/unwrap-api-list';
import {
  preserveApiIdForRequest,
  resolveLoginOrganizationIdForRequest,
  resolveLoginPractitionerIdForRequest,
} from '#/utils/format/preserve-api-id';

import DocumentTypeEditDialog from '#/views/basic/emr-template/document-type-edit-dialog.vue';
import { isPresetProgressTemplateCode } from '#/views/basic/emr-template/emr-progress-note.constants';
import {
  EMR_TEMPLATE_ENCOUNTER_CLASS_OPTIONS,
  EMR_TEMPLATE_SCOPE_LEVEL,
  EMR_TEMPLATE_SCOPE_LEVEL_OPTIONS,
  formatEncounterClassLabel,
  formatTemplateScopeTag,
} from '#/views/basic/emr-template/emr-template-scope.constants';
import MetadataFieldTab from '#/views/basic/emr-template/metadata-field-tab.vue';
import { purgeLegacyEmrTemplateCaches } from '#/views/basic/emr-template/purge-legacy-emr-template-cache';
import EditDialog from '#/views/basic/emr-canvas-template/edit-dialog.vue';

/** 外挂布局：生产包 scoped 可能丢失，资源管理器壳靠此外挂 css */
import './emr-canvas-template-page.css';

defineOptions({
  name: 'EmrCanvasTemplatePage',
});

/** 与编辑弹窗 dock-change 载荷一致 */
type EmrTplDockState = {
  show: boolean;
  title: string;
  dirtyCount: number;
};

type ExplorerPlace = 'folder' | 'meta' | 'root';
type ViewMode = 'grid' | 'list';

interface SelectedDetail {
  kind: 'doc' | 'folder' | 'meta';
  name: string;
  scope?: string;
  encounter?: string;
  status?: string;
  owner?: string;
  updatedAt?: string;
  typeItem?: DocumentTypeDto;
  template?: TemplateDto;
}

const userStore = useUserStore();
const authStore = useAuthStore();

/** 当前所在位置：根目录 / 文书文件夹 / 元数据 */
const place = ref<ExplorerPlace>('root');
/** 网格或列表 */
const viewMode = ref<ViewMode>('grid');
/** 路径搜索框（当前视图过滤） */
const searchKeyword = ref('');
/** 当前选中详情 */
const selectedDetail = ref<SelectedDetail | null>(null);

/** 当前页模板列表（enrich 后带 ownerPractitionerName / organizationName） */
const templateList = ref<TemplateDto[]>([]);
/** 分页总条数 */
const total = ref(0);
/** organizationId → 科室名 */
const orgNameMap = ref<Record<string, string>>({});
/** ownerPractitionerId → 姓名（跨页缓存） */
const ownerNameCache = ref<Record<string, string>>({});

/** 文书类型全量，供树、根目录文件夹与弹窗下拉 */
const documentTypeList = ref<DocumentTypeDto[]>([]);
/** 当前打开的文书类型编码（进入文件夹后才有） */
const selectedTypeCode = ref<string | undefined>(undefined);
/** 各文书类型下模板条数（全院范围快照） */
const typeCountMap = ref<Record<string, number>>({});
const sideLoading = ref(false);

/** 新建 / 编辑文书类型 */
const documentTypeEditRef = ref<InstanceType<typeof DocumentTypeEditDialog> | null>(null);
/** 新建 / 编辑 / 查看 / 复制 模板弹窗 */
const editDialogRef = ref<InstanceType<typeof EditDialog> | null>(null);
/** 模板工作台最小化条（底栏左侧） */
const templateDock = ref<EmrTplDockState>({
  show: false,
  title: '',
  dirtyCount: 0,
});

function handleTemplateDockChange(state: EmrTplDockState) {
  templateDock.value = state;
}

function handleRestoreTemplateDock() {
  editDialogRef.value?.restore();
}

function handleCloseTemplateDock() {
  void editDialogRef.value?.close();
}

/** 列表 / 删除加载态 */
const tableLoading = computed(() => listLoading.value || deleteLoading.value);

const { run: runList, loading: listLoading } = useRequest(getTemplateListApi, {
  manual: true,
});
const { run: runDelete, loading: deleteLoading } = useRequest(deleteTemplateApi, {
  manual: true,
  onSuccess: () => {
    ElMessage.success('删除成功');
    selectedDetail.value = null;
    getList();
    refreshTypeCounts();
  },
});

/** 文件夹内筛选；文书类型由当前文件夹带入 */
const queryParams = reactive<{
  documentTypeCode?: string;
  scopeLevel?: string;
  encounterClassCode?: string;
  enabled?: boolean;
  pageNo: number;
  pageSize: number;
  keyword?: string;
}>({
  pageNo: 1,
  pageSize: 40,
  scopeLevel: EMR_TEMPLATE_SCOPE_LEVEL.HOSPITAL,
  enabled: true,
});

/** 按排序号、名称排出的目录树与根目录文件夹 */
const sortedDocumentTypes = computed(() => {
  return [...documentTypeList.value].sort((a, b) => {
    const sa = a.sortOrder ?? 0;
    const sb = b.sortOrder ?? 0;
    if (sa !== sb) return sa - sb;
    return String(a.name ?? '').localeCompare(String(b.name ?? ''), 'zh');
  });
});

/** 弹窗内文书类型下拉 */
const docTypeSelectOptions = computed(() =>
  documentTypeList.value
    .filter((d) => d.code)
    .map((d) => ({
      label: d.name ?? String(d.code),
      value: String(d.code),
    })),
);

/** 当前文件夹标题 */
const currentFolderTitle = computed(() => {
  const code = selectedTypeCode.value;
  if (!code) return '';
  const hit = documentTypeList.value.find((item) => String(item.code) === code);
  return hit?.name?.trim() || code;
});

/** 页头主标题（根目录 / 文件夹 / 元数据） */
const pageHeroTitle = computed(() => {
  if (place.value === 'folder') return currentFolderTitle.value || '病历模板';
  if (place.value === 'meta') return '元数据字段';
  return '病历模板';
});

/** 根目录文件夹（按搜索过滤） */
const rootFolders = computed(() => {
  const kw = searchKeyword.value.trim().toLowerCase();
  const list = sortedDocumentTypes.value.filter((item) => item.code);
  if (!kw) return list;
  return list.filter((item) => {
    const name = String(item.name ?? item.code ?? '').toLowerCase();
    return name.includes(kw);
  });
});

/** 是否显示根目录的「元数据字段」入口 */
const showMetaFolder = computed(() => {
  const kw = searchKeyword.value.trim().toLowerCase();
  if (!kw) return true;
  return '元数据字段'.includes(kw) || '元数据'.includes(kw);
});

/** 文件夹内模板（服务端已筛；本地再按搜索框收窄） */
const visibleTemplates = computed(() => {
  const kw = searchKeyword.value.trim().toLowerCase();
  if (!kw) return templateList.value;
  return templateList.value.filter((row) => {
    const name = String(row.name ?? '').toLowerCase();
    const code = String(row.code ?? '').toLowerCase();
    return name.includes(kw) || code.includes(kw);
  });
});

/** 标题行短元信息 */
const heroMetaText = computed(() => {
  if (place.value === 'meta') return '插入纸面用';
  if (place.value === 'folder') {
    const n = searchKeyword.value.trim() ? visibleTemplates.value.length : total.value;
    return `${n} 个模板`;
  }
  const n = rootFolders.value.length + (showMetaFolder.value ? 1 : 0);
  return `${n} 个项目`;
});

/** 侧栏「全部」：各文书类型全院模板数合计 */
const totalTypeTemplateCount = computed(() => {
  let sum = 0;
  for (const n of Object.values(typeCountMap.value)) {
    sum += n;
  }
  return sum;
});

/** 范围下拉：全院 → 科室 → 个人 */
const scopeSelectOptions = [
  ...EMR_TEMPLATE_SCOPE_LEVEL_OPTIONS,
].sort((a, b) => {
  const order = [
    EMR_TEMPLATE_SCOPE_LEVEL.HOSPITAL,
    EMR_TEMPLATE_SCOPE_LEVEL.DEPARTMENT,
    EMR_TEMPLATE_SCOPE_LEVEL.PERSONAL,
  ];
  return order.indexOf(a.value) - order.indexOf(b.value);
});

/** 就诊下拉（含全部） */
const encounterSelectOptions = [
  { label: '全部就诊', value: '' },
  ...EMR_TEMPLATE_ENCOUNTER_CLASS_OPTIONS.map((o) => ({
    label: o.label,
    value: String(o.value),
  })),
];

/** 状态下拉 */
const enabledSelectOptions = [
  { label: '启用', value: true },
  { label: '停用', value: false },
];

/** 右键菜单（代替工具条「更多」） */
const ctxMenu = ref<{
  visible: boolean;
  x: number;
  y: number;
  kind: 'doc' | 'folder';
}>({
  visible: false,
  x: 0,
  y: 0,
  kind: 'doc',
});

/** 拉取文书类型；默认停在根目录，不强制进文件夹 */
async function loadDocumentTypes() {
  sideLoading.value = true;
  try {
    const list = await getDocumentTypeListApi({});
    documentTypeList.value = Array.isArray(list) ? list : [];
    editDialogRef.value?.setDocumentTypeOptions(docTypeSelectOptions.value);
    if (place.value === 'folder' && selectedTypeCode.value) {
      const still = documentTypeList.value.some(
        (item) => String(item.code) === selectedTypeCode.value,
      );
      if (!still) {
        goRoot();
      } else {
        await getList();
      }
    }
    await refreshTypeCounts();
  } catch (error) {
    console.error(error);
    documentTypeList.value = [];
    ElMessage.error('加载文书类型失败');
  } finally {
    sideLoading.value = false;
  }
}

/** 按全院范围统计各文书类型条数，给文件夹角标 */
async function refreshTypeCounts() {
  const types = documentTypeList.value.filter((item) => item.code);
  const entries = await Promise.all(
    types.map(async (item) => {
      const code = String(item.code);
      try {
        const res = await getTemplateListApi({
          pageNo: 1,
          pageSize: 1,
          documentTypeCode: code,
          scopeLevel: EMR_TEMPLATE_SCOPE_LEVEL.HOSPITAL,
        });
        return [code, Number(res?.totalCount ?? 0)] as const;
      } catch {
        return [code, 0] as const;
      }
    }),
  );
  const next: Record<string, number> = {};
  for (const [code, count] of entries) {
    next[code] = count;
  }
  typeCountMap.value = next;
}

/**
 * 查询当前文件夹模板列表。
 * 空串字段不传，避免后端当成有效条件。
 */
async function getList() {
  if (!queryParams.documentTypeCode) {
    templateList.value = [];
    total.value = 0;
    return;
  }
  try {
    const params: QueryTemplateParams = {
      documentTypeCode: queryParams.documentTypeCode || undefined,
      scopeLevel: queryParams.scopeLevel || undefined,
      encounterClassCode: queryParams.encounterClassCode || undefined,
      pageNo: queryParams.pageNo,
      pageSize: queryParams.pageSize,
      keyword: queryParams.keyword,
    };
    if (typeof queryParams.enabled === 'boolean') {
      params.enabled = queryParams.enabled;
    }
    Object.keys(params).forEach((key) => {
      const v = params[key as keyof QueryTemplateParams];
      if (v === undefined || v === '') {
        delete params[key as keyof QueryTemplateParams];
      }
    });

    const res = await runList(params);
    const rows = res?.content ?? [];
    total.value = Number(res?.totalCount ?? 0);
    templateList.value = await enrichListDisplay(rows);
  } catch (error) {
    console.error(error);
    templateList.value = [];
    total.value = 0;
  }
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

/**
 * 列表回显：把所有者姓名、适用科室名写进行数据（不改保存规则）。
 */
async function enrichListDisplay(rows: TemplateDto[]): Promise<TemplateDto[]> {
  const loginId = resolveLoginPractitionerIdForRequest(
    userStore.userInfo as Record<string, unknown> | undefined,
  );
  const loginName = String(userStore.userInfo?.realName ?? userStore.userInfo?.name ?? '').trim();
  const loginOrgId = resolveLoginOrganizationIdForRequest(
    userStore.userInfo as Record<string, unknown> | undefined,
    authStore.getSelectedOrganization(),
  );
  const loginOrgName = loginOrgId ? orgNameMap.value[loginOrgId] || '' : '';

  const ownerIdsNeedingName = new Set<string>();

  for (const row of rows) {
    const ownerId = preserveApiIdForRequest(row.ownerPractitionerId);
    if (!ownerId) continue;
    if (!String(row.ownerPractitionerName ?? '').trim() && !ownerNameCache.value[ownerId]) {
      if (loginId && ownerId === loginId && loginName) {
        ownerNameCache.value[ownerId] = loginName;
      } else {
        ownerIdsNeedingName.add(ownerId);
      }
    }
  }

  await Promise.all(
    [...ownerIdsNeedingName].map(async (id) => {
      if (ownerNameCache.value[id]) return;
      try {
        const res = (await getPractitionerProfileApi(id)) as {
          data?: { name?: string };
          name?: string;
        };
        const name = String(res?.name ?? res?.data?.name ?? '').trim();
        if (name) ownerNameCache.value = { ...ownerNameCache.value, [id]: name };
      } catch {
        /* 列表仍可显示 */
      }
    }),
  );

  return rows.map((row) => {
    const ownerId = preserveApiIdForRequest(row.ownerPractitionerId);
    const orgId = preserveApiIdForRequest(row.organizationId);
    const ownerName =
      String(row.ownerPractitionerName ?? '').trim() ||
      (ownerId ? ownerNameCache.value[ownerId] : '') ||
      '';
    let deptName = String(row.organizationName ?? '').trim();
    if (!deptName && orgId) {
      deptName = orgNameMap.value[orgId] || '';
    }
    if (
      !deptName &&
      row.scopeLevel === EMR_TEMPLATE_SCOPE_LEVEL.PERSONAL &&
      ownerId &&
      loginId &&
      ownerId === loginId
    ) {
      deptName = loginOrgName;
    }
    if (!deptName && row.scopeLevel === EMR_TEMPLATE_SCOPE_LEVEL.HOSPITAL) {
      deptName = '全院';
    }
    return {
      ...row,
      ownerPractitionerName: ownerName || (ownerId ? ownerId : undefined),
      organizationName: deptName || undefined,
    };
  });
}

/** 回到根目录 */
function goRoot() {
  place.value = 'root';
  selectedTypeCode.value = undefined;
  queryParams.documentTypeCode = undefined;
  selectedDetail.value = null;
  searchKeyword.value = '';
  templateList.value = [];
  total.value = 0;
}

/** 进入文书类型文件夹并拉模板 */
function openFolder(item: DocumentTypeDto) {
  const code = item.code?.trim();
  if (!code) return;
  place.value = 'folder';
  selectedTypeCode.value = code;
  queryParams.documentTypeCode = code;
  queryParams.pageNo = 1;
  searchKeyword.value = '';
  selectedDetail.value = {
    kind: 'folder',
    name: item.name?.trim() || code,
    typeItem: item,
  };
  void getList();
}

/** 进入元数据字段目录 */
function openMeta() {
  place.value = 'meta';
  selectedTypeCode.value = undefined;
  queryParams.documentTypeCode = undefined;
  searchKeyword.value = '';
  selectedDetail.value = {
    kind: 'meta',
    name: '元数据字段',
  };
}

/** 目录树点击 */
function handleTreeNav(target: 'meta' | 'root' | DocumentTypeDto) {
  if (target === 'root') {
    goRoot();
    return;
  }
  if (target === 'meta') {
    openMeta();
    return;
  }
  openFolder(target);
}

/** 选中根目录文件夹块 */
function selectFolderTile(item: DocumentTypeDto) {
  selectedDetail.value = {
    kind: 'folder',
    name: item.name?.trim() || String(item.code ?? ''),
    typeItem: item,
  };
}

/** 选中元数据块 */
function selectMetaTile() {
  selectedDetail.value = {
    kind: 'meta',
    name: '元数据字段',
  };
}

/** 选中模板文件 */
function selectTemplateTile(row: TemplateDto) {
  selectedDetail.value = {
    kind: 'doc',
    name: String(row.name ?? '未命名模板'),
    scope: row.scopeLevelName || formatTemplateScopeTag(row.scopeLevel) || '—',
    encounter: formatEncounterClass(row),
    status: isRowEnabled(row) ? '启用' : '停用',
    owner: formatOwner(row),
    updatedAt: String(row.updatedAt ?? '—'),
    template: row,
  };
}

/** 工具条：新建文件夹（文书类型） */
function handleNewFolder() {
  documentTypeEditRef.value?.openCreate();
}

/** 空白新建模板；优先带当前文件夹类型 */
function openCreate() {
  editDialogRef.value?.open({
    defaultDocumentTypeCode: selectedTypeCode.value,
    documentTypeOptions: docTypeSelectOptions.value,
    mode: 'create',
  });
}

/** 编辑属性：优先当前选中模板 */
function openEditSelected() {
  const row = selectedDetail.value?.template;
  if (!row) return;
  openEdit(row);
}

/** 编辑：拉详情并允许保存更新 */
function openEdit(row: TemplateDto) {
  editDialogRef.value?.open({
    documentTypeOptions: docTypeSelectOptions.value,
    mode: 'edit',
    row,
  });
}

/** 修改正文：进编辑弹窗（与编辑属性同一入口，正文在弹窗内） */
function openEditBodySelected() {
  openEditSelected();
}

/** 列表复制：子组件拉取正文后切新建并预填 */
function handleCopySelected() {
  const row = selectedDetail.value?.template;
  if (!row) return;
  editDialogRef.value?.open({
    documentTypeOptions: docTypeSelectOptions.value,
    mode: 'copy',
    row,
  });
}

/** 当前选中是否为平台预制病程模板（禁止删除，可改名称和正文） */
const selectedTemplateIsPreset = computed(() =>
  isPresetProgressTemplateCode(selectedDetail.value?.template?.code),
);

/** 二次确认后删除当前选中模板 */
function handleDeleteSelected() {
  const row = selectedDetail.value?.template;
  if (!row) return;
  if (isPresetProgressTemplateCode(row.code)) {
    ElMessage.warning('平台预制病程模板不允许删除，仅可编辑内容和名称');
    return;
  }
  const id = row.id;
  if (id === undefined || id === null) return;
  ElMessageBox.confirm('确定删除该病历模板吗？', '提示', {
    cancelButtonText: '取消',
    confirmButtonText: '确定',
    type: 'warning',
  }).then(() => {
    runDelete({ id: String(id) });
  });
}

/** 关闭右键菜单 */
function hideCtxMenu() {
  ctxMenu.value.visible = false;
}

/** 模板卡片右键 */
function openDocCtxMenu(e: MouseEvent, row: TemplateDto) {
  e.preventDefault();
  selectTemplateTile(row);
  ctxMenu.value = {
    visible: true,
    x: e.clientX,
    y: e.clientY,
    kind: 'doc',
  };
}

/** 文件夹卡片右键 */
function openFolderCtxMenu(e: MouseEvent, item: DocumentTypeDto) {
  e.preventDefault();
  selectFolderTile(item);
  ctxMenu.value = {
    visible: true,
    x: e.clientX,
    y: e.clientY,
    kind: 'folder',
  };
}

/** 右键菜单命令 */
function handleCtxCommand(command: string) {
  const kind = ctxMenu.value.kind;
  hideCtxMenu();
  if (kind === 'folder') {
    const item = selectedDetail.value?.typeItem;
    if (!item) return;
    if (command === 'edit') {
      documentTypeEditRef.value?.openEdit(item);
      return;
    }
    if (command === 'delete') {
      void handleDeleteDocumentType(item);
    }
    return;
  }
  if (command === 'edit') {
    openEditSelected();
    return;
  }
  if (command === 'body') {
    openEditBodySelected();
    return;
  }
  if (command === 'copy') {
    handleCopySelected();
    return;
  }
  if (command === 'delete') {
    handleDeleteSelected();
  }
}

/** 二次确认后删除文书类型 */
async function handleDeleteDocumentType(row: DocumentTypeDto) {
  const id = row.id;
  if (id === undefined || id === null) return;
  try {
    await ElMessageBox.confirm(`确定删除文书类型「${row.name ?? row.code}」吗？`, '提示', {
      cancelButtonText: '取消',
      confirmButtonText: '确定',
      type: 'warning',
    });
    await deleteDocumentTypeApi({ id: String(id) });
    ElMessage.success('删除成功');
    if (selectedTypeCode.value && selectedTypeCode.value === row.code) {
      goRoot();
    }
    await loadDocumentTypes();
  } catch (error: unknown) {
    if (error === 'cancel') return;
    console.error(error);
    const err = error as { message?: string; msg?: string };
    ElMessage.error(err.msg || err.message || '删除失败');
  }
}

/** 文件夹内筛选变化后重查 */
function handleFolderFilterSearch() {
  queryParams.pageNo = 1;
  void getList();
}

/** 就诊下拉：空串表示全部 */
function handleEncounterSelect(code: string) {
  queryParams.encounterClassCode = code || undefined;
  handleFolderFilterSearch();
}

/** 启用状态下拉 */
function handleEnabledSelect(value: boolean) {
  queryParams.enabled = value;
  handleFolderFilterSearch();
}

function onGlobalPointerDown(e: Event) {
  if (!ctxMenu.value.visible) return;
  const target = e.target as HTMLElement | null;
  if (target?.closest?.('.emr-canvas-template-page__ctx')) return;
  hideCtxMenu();
}

function onGlobalKeydown(e: KeyboardEvent) {
  if (e.key === 'Escape') hideCtxMenu();
}

onMounted(() => {
  document.addEventListener('pointerdown', onGlobalPointerDown, true);
  document.addEventListener('keydown', onGlobalKeydown);
});

onBeforeUnmount(() => {
  document.removeEventListener('pointerdown', onGlobalPointerDown, true);
  document.removeEventListener('keydown', onGlobalKeydown);
});

/** 翻页 */
function handlePageChange(page: number) {
  queryParams.pageNo = page;
  void getList();
}

/** 改每页条数 */
function handlePageSizeChange(size: number) {
  queryParams.pageSize = size;
  queryParams.pageNo = 1;
  void getList();
}

/** 模板是否启用 */
function isRowEnabled(row: TemplateDto) {
  return row.isEnabled !== false && row.enabled !== false;
}

/** 适用就诊展示 */
function formatEncounterClass(row: TemplateDto) {
  return row.encounterClassName || formatEncounterClassLabel(row.encounterClassCode) || '—';
}

/** 模板卡片副标：范围 · 就诊（对齐预览） */
function formatTemplateTileSub(row: TemplateDto) {
  const scope = formatTemplateScopeTag(row.scopeLevel) || '—';
  const encounter = formatEncounterClass(row);
  return `${scope} · ${encounter}`;
}

/** 所有者展示 */
function formatOwner(row: TemplateDto) {
  const name = String(row.ownerPractitionerName ?? '').trim();
  if (name) return name;
  const id = preserveApiIdForRequest(row.ownerPractitionerId);
  return id || '—';
}

/** 文件夹角标 */
function typeCount(item: DocumentTypeDto) {
  const code = String(item.code ?? '');
  return typeCountMap.value[code] ?? 0;
}

/** 模板保存成功后刷新 */
function handleTemplateSaved() {
  if (place.value === 'folder') {
    void getList();
  }
  void refreshTypeCounts();
}

purgeLegacyEmrTemplateCaches();
void (async () => {
  await loadOrgNameMap();
  await loadDocumentTypes();
})();
</script>

<template>
  <Page auto-content-height>
    <div class="emr-canvas-template-page" v-loading="sideLoading">
      <div class="emr-canvas-template-page__body">
        <nav class="emr-canvas-template-page__tree" aria-label="目录">
          <div class="emr-canvas-template-page__tree-cap">目录</div>
          <button
            type="button"
            class="emr-canvas-template-page__tree-item"
            :class="{ 'is-active': place === 'root' }"
            :aria-label="`全部，${totalTypeTemplateCount} 个模板`"
            @click="handleTreeNav('root')"
          >
            <span class="emr-canvas-template-page__dot-folder" aria-hidden="true" />
            <span class="emr-canvas-template-page__tree-label">全部</span>
            <span class="emr-canvas-template-page__tree-count">{{ totalTypeTemplateCount }}</span>
          </button>
          <button
            v-for="item in sortedDocumentTypes"
            :key="String(item.code ?? item.id)"
            type="button"
            class="emr-canvas-template-page__tree-item is-child"
            :class="{
              'is-active': place === 'folder' && String(item.code) === selectedTypeCode,
            }"
            :aria-label="`${item.name ?? item.code}，${typeCount(item)} 个模板`"
            @click="handleTreeNav(item)"
          >
            <span class="emr-canvas-template-page__dot-folder" aria-hidden="true" />
            <span class="emr-canvas-template-page__tree-label">{{ item.name ?? item.code }}</span>
            <span class="emr-canvas-template-page__tree-count">{{ typeCount(item) }}</span>
          </button>
          <button
            type="button"
            class="emr-canvas-template-page__tree-item is-child"
            :class="{ 'is-active': place === 'meta' }"
            @click="handleTreeNav('meta')"
          >
            <span class="emr-canvas-template-page__dot-folder" aria-hidden="true" />
            <span class="emr-canvas-template-page__tree-label">元数据字段</span>
          </button>
        </nav>

        <div class="emr-canvas-template-page__stage">
          <div class="emr-canvas-template-page__chrome">
            <div class="emr-canvas-template-page__title-line" aria-label="路径">
              <button
                type="button"
                class="emr-canvas-template-page__crumb-link"
                @click="goRoot"
              >
                病历模板
              </button>
              <template v-if="place !== 'root'">
                <span class="emr-canvas-template-page__title-sep" aria-hidden="true">/</span>
                <strong class="emr-canvas-template-page__title-now">{{ pageHeroTitle }}</strong>
              </template>
              <span class="emr-canvas-template-page__title-meta">{{ heroMetaText }}</span>
            </div>

            <div class="emr-canvas-template-page__query-line" aria-label="查询与新建">
              <div class="emr-canvas-template-page__acts">
                <button
                  type="button"
                  class="emr-canvas-template-page__cta emr-canvas-template-page__cta--ghost"
                  @click="handleNewFolder"
                >
                  <span class="emr-canvas-template-page__cta-mark" aria-hidden="true">+</span>
                  新建文件夹
                </button>
                <button
                  type="button"
                  class="emr-canvas-template-page__cta emr-canvas-template-page__cta--solid"
                  @click="openCreate"
                >
                  <span class="emr-canvas-template-page__cta-mark" aria-hidden="true">+</span>
                  新建模板
                </button>
              </div>

              <template v-if="place === 'folder'">
                <span class="emr-canvas-template-page__query-sep" aria-hidden="true" />
                <ElSelect
                  v-model="queryParams.scopeLevel"
                  class="emr-canvas-template-page__select"
                  aria-label="使用范围"
                  @change="handleFolderFilterSearch"
                >
                  <ElOption
                    v-for="opt in scopeSelectOptions"
                    :key="String(opt.value)"
                    :label="opt.label"
                    :value="opt.value"
                  />
                </ElSelect>
                <ElSelect
                  :model-value="queryParams.encounterClassCode ?? ''"
                  class="emr-canvas-template-page__select"
                  aria-label="适用就诊"
                  @change="handleEncounterSelect"
                >
                  <ElOption
                    v-for="opt in encounterSelectOptions"
                    :key="opt.value || 'all'"
                    :label="opt.label"
                    :value="opt.value"
                  />
                </ElSelect>
                <ElSelect
                  :model-value="queryParams.enabled !== false"
                  class="emr-canvas-template-page__select emr-canvas-template-page__select--sm"
                  aria-label="状态"
                  @change="handleEnabledSelect"
                >
                  <ElOption
                    v-for="opt in enabledSelectOptions"
                    :key="String(opt.value)"
                    :label="opt.label"
                    :value="opt.value"
                  />
                </ElSelect>
              </template>

              <ElInput
                v-model="searchKeyword"
                class="emr-canvas-template-page__search"
                clearable
                placeholder="搜索模板"
              />
            </div>
          </div>

          <section class="emr-canvas-template-page__files" v-loading="tableLoading">
            <template v-if="place === 'root'">
              <div
                v-if="rootFolders.length || showMetaFolder"
                class="emr-canvas-template-page__grid"
                :class="{ 'is-list': viewMode === 'list' }"
              >
                <button
                  v-for="item in rootFolders"
                  :key="String(item.code ?? item.id)"
                  type="button"
                  class="emr-canvas-template-page__tile"
                  :class="{
                    'is-selected':
                      selectedDetail?.kind === 'folder' &&
                      selectedDetail.typeItem?.code === item.code,
                  }"
                  @click="selectFolderTile(item)"
                  @dblclick="openFolder(item)"
                  @contextmenu="openFolderCtxMenu($event, item)"
                >
                  <span class="emr-canvas-template-page__glyph is-folder" aria-hidden="true" />
                  <span class="emr-canvas-template-page__tile-text">
                    <span class="emr-canvas-template-page__tile-name">
                      {{ item.name ?? item.code }}
                      <span v-if="item.isEnabled === false">（停）</span>
                    </span>
                    <div class="emr-canvas-template-page__tile-sub">
                      {{ typeCount(item) }} 个模板
                    </div>
                  </span>
                </button>
                <button
                  v-if="showMetaFolder"
                  type="button"
                  class="emr-canvas-template-page__tile"
                  :class="{ 'is-selected': selectedDetail?.kind === 'meta' }"
                  @click="selectMetaTile"
                  @dblclick="openMeta"
                >
                  <span class="emr-canvas-template-page__glyph is-meta" aria-hidden="true">元</span>
                  <span class="emr-canvas-template-page__tile-text">
                    <span class="emr-canvas-template-page__tile-name">元数据字段</span>
                    <div class="emr-canvas-template-page__tile-sub">插入纸面用</div>
                  </span>
                </button>
              </div>
              <div v-else class="emr-canvas-template-page__empty">
                暂无文书类型，请先「新建文件夹」
              </div>
            </template>

            <template v-else-if="place === 'folder'">
              <div
                v-if="visibleTemplates.length"
                class="emr-canvas-template-page__grid"
                :class="{ 'is-list': viewMode === 'list' }"
              >
                <button
                  v-for="row in visibleTemplates"
                  :key="String(row.id)"
                  type="button"
                  class="emr-canvas-template-page__tile"
                  :class="{
                    'is-selected':
                      selectedDetail?.kind === 'doc' &&
                      selectedDetail.template?.id === row.id,
                  }"
                  @click="selectTemplateTile(row)"
                  @dblclick="openEdit(row)"
                  @contextmenu="openDocCtxMenu($event, row)"
                >
                  <span class="emr-canvas-template-page__glyph is-doc" aria-hidden="true" />
                  <span class="emr-canvas-template-page__tile-text">
                    <span class="emr-canvas-template-page__tile-name">
                      {{ row.name || '未命名模板' }}
                    </span>
                    <div class="emr-canvas-template-page__tile-sub">
                      {{ formatTemplateTileSub(row) }}
                    </div>
                  </span>
                </button>
              </div>
              <div v-else class="emr-canvas-template-page__empty">
                此文件夹暂无模板，可点「新建模板」
              </div>
            </template>

            <div v-else class="emr-canvas-template-page__meta-pane">
              <MetadataFieldTab />
            </div>

            <div
              v-if="templateDock.show || (place === 'folder' && total > 0)"
              class="emr-canvas-template-page__statusbar"
            >
              <div
                v-if="templateDock.show"
                class="emr-canvas-template-page__dock"
                role="status"
                aria-live="polite"
              >
                <button
                  type="button"
                  class="emr-canvas-template-page__dock-main"
                  title="恢复模板工作台"
                  @click="handleRestoreTemplateDock"
                >
                  <span class="emr-canvas-template-page__dock-label">模板编辑中</span>
                  <span
                    class="emr-canvas-template-page__dock-title"
                    :title="templateDock.title"
                  >
                    {{ templateDock.title }}
                  </span>
                  <ElTag
                    v-if="templateDock.dirtyCount > 0"
                    type="warning"
                    effect="plain"
                  >
                    未保存 {{ templateDock.dirtyCount }}
                  </ElTag>
                </button>
                <button
                  type="button"
                  class="emr-canvas-template-page__dock-restore"
                  title="恢复"
                  @click="handleRestoreTemplateDock"
                >
                  恢复
                </button>
                <button
                  type="button"
                  class="emr-canvas-template-page__dock-close"
                  title="关闭工作台"
                  aria-label="关闭工作台"
                  @click="handleCloseTemplateDock"
                >
                  ×
                </button>
              </div>
              <ElPagination
                v-if="place === 'folder' && total > 0"
                background
                layout="total, sizes, prev, pager, next"
                :total="total"
                :page-size="queryParams.pageSize"
                :current-page="queryParams.pageNo"
                :page-sizes="[20, 40, 80]"
                @current-change="handlePageChange"
                @size-change="handlePageSizeChange"
              />
            </div>
          </section>
        </div>
      </div>
    </div>

    <div
      v-show="ctxMenu.visible"
      class="emr-canvas-template-page__ctx"
      role="menu"
      aria-label="操作"
      :style="{ left: `${ctxMenu.x}px`, top: `${ctxMenu.y}px` }"
      @click.stop
    >
      <template v-if="ctxMenu.kind === 'doc'">
        <button
          type="button"
          class="emr-canvas-template-page__ctx-item"
          role="menuitem"
          @click="handleCtxCommand('edit')"
        >
          编辑属性
        </button>
        <button
          type="button"
          class="emr-canvas-template-page__ctx-item"
          role="menuitem"
          @click="handleCtxCommand('body')"
        >
          修改正文
        </button>
        <button
          type="button"
          class="emr-canvas-template-page__ctx-item"
          role="menuitem"
          @click="handleCtxCommand('copy')"
        >
          复制
        </button>
        <template v-if="!selectedTemplateIsPreset">
          <div class="emr-canvas-template-page__ctx-sep" role="separator" />
          <button
            type="button"
            class="emr-canvas-template-page__ctx-item is-danger"
            role="menuitem"
            @click="handleCtxCommand('delete')"
          >
            删除
          </button>
        </template>
      </template>
      <template v-else>
        <button
          type="button"
          class="emr-canvas-template-page__ctx-item"
          role="menuitem"
          @click="handleCtxCommand('edit')"
        >
          编辑文件夹
        </button>
        <button
          type="button"
          class="emr-canvas-template-page__ctx-item is-danger"
          role="menuitem"
          @click="handleCtxCommand('delete')"
        >
          删除文件夹
        </button>
      </template>
    </div>

    <EditDialog
      ref="editDialogRef"
      @success="handleTemplateSaved"
      @dock-change="handleTemplateDockChange"
    />
    <DocumentTypeEditDialog ref="documentTypeEditRef" @success="loadDocumentTypes" />
  </Page>
</template>
