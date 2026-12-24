<script setup lang="ts">
import type Node from 'element-plus/es/components/tree/src/model/node';
import type { TreeNodeData } from 'element-plus/es/components/tree/src/tree.type';

import type { EmrTemplateTreeNode } from './build-emr-template-tree';

import type { DocumentSummaryDto } from '#/api/emr/document';
import type { DocumentTypeDto } from '#/api/emr/document-type';
import type { TemplateDto } from '#/api/emr/template';
import type { EmrTemplateStationKind } from '#/views/basic/emr-template/emr-template-scope.constants';

import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue';

import { useUserStore } from '@zxplat/stores';

import { Folder, FolderOpened, Tickets } from '@element-plus/icons-vue';
import {
  ElButton,
  ElDatePicker,
  ElDialog,
  ElForm,
  ElFormItem,
  ElIcon,
  ElInput,
  ElMessage,
  ElMessageBox,
  ElOption,
  ElSelect,
  ElTag,
  ElTree,
} from 'element-plus';

import { getDocumentTypeListApi } from '#/api/emr/document-type';
import {
  createTemplateApi,
  deleteTemplateApi,
  getTemplateContentApi,
  getTemplateListApi,
  isEmrTemplateFolder,
  listTemplatesForStationApi,
  serializeEmrTemplateContent,
  updateTemplateApi,
} from '#/api/emr/template';
import { emptyStationRecordDoc } from '#/emr-canvas/station-bridge';
import { useAuthStore } from '#/store';
import { unwrapApiList } from '#/utils/api/unwrap-api-list';
import {
  preserveApiIdForRequest,
  resolveLoginPractitionerIdForRequest,
} from '#/utils/format/preserve-api-id';
import {
  EMR_DOCUMENT_TYPE_PROGRESS_NOTE,
  EMR_TEMPLATE_CODE_DAILY_PROGRESS,
  EMR_TEMPLATE_CODE_FIRST_PROGRESS,
  isPresetProgressTemplateCode,
  isProgressNoteDocument,
  isProgressNoteTypeCode,
  isProgressNoteTypeName,
} from '#/views/basic/emr-template/emr-progress-note.constants';
import {
  EMR_TEMPLATE_ENCOUNTER_CLASS,
  EMR_TEMPLATE_SCOPE_LEVEL,
  EMR_TEMPLATE_STATION_KIND,
} from '#/views/basic/emr-template/emr-template-scope.constants';

import {
  buildEmrTemplateTree,
  formatDocumentTreeTimeShort,
  looksLikeDocumentTypeCode,
  resolveDocumentTypeDisplayName,
  resolveEmrDirectoryCategory,
  type EmrDocumentGroupBy,
  type EmrDocumentSortMode,
  type EmrSidebarTreeMode,
} from './build-emr-template-tree';
import type { ProgressNoteOutlineMap } from '#/emr-canvas/utils/progress-note-outline';

defineOptions({
  name: 'EmrTemplateTree',
});

const props = withDefaults(
  defineProps<{
    /** 当前激活文书 ID */
    currentDocumentId?: string;
    /** 当前医生站就诊 ID；用于标记非本次就诊文书 */
    currentEncounterId?: string;
    /** 可选：挂到对应模板下的文书（医生站已改为全部走 historyDocuments） */
    documents?: DocumentSummaryDto[];
    /** 历史病历（本次 + 跨就诊，按就诊分组挂「历史病历」） */
    historyDocuments?: DocumentSummaryDto[];
    /** 「历史病历」根节点文案 */
    historyRootLabel?: string;
    /** 仅展示启用文书类型；默认 true */
    documentTypesEnabledOnly?: boolean;
    /** 与外侧搜索框联动，筛选节点展示 */
    filterText?: string;
    /** 已打开（含非激活）的文书 ID */
    openDocumentIds?: string[];
    /** 医生站场景：门诊 / 住院；传入时走 listForStation */
    stationKind?: EmrTemplateStationKind;
    /** 仅加载启用模板；默认 true */
    templatesEnabledOnly?: boolean;
    /** 只读调阅：不加载模板节点，禁止删除 */
    viewOnly?: boolean;
    /**
     * 仅护士站病历调阅：侧栏只展示住院病历目录分类。
     * 病案只读查阅勿开（同就诊下告知/手术等文书也要能看）。
     */
    restrictHistoryToInpatient?: boolean;
    /** 当前编辑器是否可用来覆盖更新模板正文 */
    canUpdateTemplateContent?: boolean;
    /**
     * 侧栏分页内容：整树 / 仅模板 / 仅已写文书。
     * documents 时不拉模板；templates 时不挂历史根。
     */
    sidebarMode?: EmrSidebarTreeMode;
    /** documentsOnly 时分组：本诊 type，历史 dept，扁平 none */
    documentGroupBy?: EmrDocumentGroupBy;
    /** 本诊病程文书 id → 文内标题目录 */
    progressOutlineByDocId?: ProgressNoteOutlineMap;
  }>(),
  {
    currentDocumentId: '',
    currentEncounterId: '',
    documents: () => [],
    historyDocuments: () => [],
    historyRootLabel: '历史病历',
    documentTypesEnabledOnly: true,
    filterText: '',
    openDocumentIds: () => [],
    templatesEnabledOnly: true,
    stationKind: undefined,
    viewOnly: false,
    restrictHistoryToInpatient: false,
    canUpdateTemplateContent: false,
    sidebarMode: 'all',
    documentGroupBy: 'dept',
    progressOutlineByDocId: () => ({}),
  },
);

const emit = defineEmits<{
  select: [node: EmrTemplateTreeNode];
  selectDocument: [row: DocumentSummaryDto];
  openDocumentInNewTab: [row: DocumentSummaryDto];
  deleteDocument: [row: DocumentSummaryDto];
  /** 已写文书：修改显示标题（非模板） */
  renameDocument: [row: DocumentSummaryDto];
  /** 历史/关联文书：复制正文到本次就诊新建草稿 */
  reuseDocument: [row: DocumentSummaryDto];
  /** 重命名个人/科室模板 */
  renameTemplate: [tpl: TemplateDto];
  /** 用当前病历正文覆盖模板 */
  updateTemplateContent: [tpl: TemplateDto];
  /** 删除个人/科室模板 */
  deleteTemplate: [tpl: TemplateDto];
  /** 本诊已写：存为个人/科室模板 */
  saveAsTemplate: [row: DocumentSummaryDto];
  /** 本诊病程：弹窗选定模板和时间后，无文书套模板，有则文末追加该模板整段 */
  continueProgressNote: [
    payload: {
      template?: TemplateDto;
      sourceDocument?: DocumentSummaryDto;
      entryTitle: string;
      recordedAt: string;
    },
  ];
  /** 点病程标题叶子：打开这份文书并定位 */
  locateProgressEntry: [payload: { document: DocumentSummaryDto; titleId: string }];
}>();

const userStore = useUserStore();
const authStore = useAuthStore();
const treeRef = ref<InstanceType<typeof ElTree>>();
const loading = ref(false);
const treeData = ref<EmrTemplateTreeNode[]>([]);
const cachedTypes = ref<DocumentTypeDto[]>([]);
const cachedTemplates = ref<TemplateDto[]>([]);

const PAGE_SIZE = 200;

/** 右键菜单项 */
interface CtxAction {
  command: string;
  label: string;
  divided?: boolean;
  disabled?: boolean;
  danger?: boolean;
}

/** 个人/科室夹上「新建模板」草稿 */
const newTplDialogOpen = ref(false);
const newTplSaving = ref(false);
const newTplName = ref('');
const newTplTypeCode = ref('');
const newTplScope = ref<'DEPARTMENT' | 'PERSONAL'>('PERSONAL');
const newTplParentId = ref('');

/** 右键新增病程：选书写时间和对应模板 */
const progressEntryDialogOpen = ref(false);
const progressEntryTitle = ref('');
const progressEntryTime = ref('');
const progressEntryTemplate = ref<TemplateDto | null>(null);
const progressEntryTemplateId = ref('');
const progressEntrySource = ref<DocumentSummaryDto | undefined>(undefined);

const DEFAULT_PROGRESS_TITLES = [
  '日常病程记录',
  '主治查房记录',
  '主治医师查房记录',
  '上级医师查房记录',
  '科主任查房记录',
  '首次病程记录',
];

/** 树右键菜单：挂 body，跟鼠标走，不用 Dropdown / title */
const ctxMenu = ref<{
  visible: boolean;
  x: number;
  y: number;
  node: EmrTemplateTreeNode | null;
}>({ visible: false, x: 0, y: 0, node: null });

/** 病历侧栏树展开状态 localStorage 前缀（刷新保留） */
const EXPAND_STORAGE_PREFIX = 'emr-template-tree-expanded-v2';

type TreeStoreNode = {
  expanded?: boolean;
  childNodes?: unknown[];
};

function resolveExpandStorageKey(): string {
  const userId = preserveApiIdForRequest(userStore.userInfo?.id) ?? 'anon';
  const station = props.stationKind ?? 'default';
  const mode = props.viewOnly ? 'view' : 'edit';
  const sidebar = props.sidebarMode ?? 'all';
  return `${EXPAND_STORAGE_PREFIX}:${userId}:${station}:${mode}:${sidebar}`;
}

function readCachedExpandedKeys(): string[] | null {
  try {
    const raw = localStorage.getItem(resolveExpandStorageKey());
    if (!raw) return null;
    const parsed = JSON.parse(raw) as unknown;
    if (!Array.isArray(parsed)) return null;
    return parsed.filter((k): k is string => typeof k === 'string' && k.length > 0);
  } catch {
    return null;
  }
}

function writeCachedExpandedKeys(keys: string[]) {
  try {
    localStorage.setItem(resolveExpandStorageKey(), JSON.stringify(keys));
  } catch {
    // quota / 隐私模式：忽略
  }
}

function getTreeNodesMap(): Record<string, TreeStoreNode> | undefined {
  const store = treeRef.value?.store as undefined | { nodesMap?: Record<string, TreeStoreNode> };
  return store?.nodesMap;
}

/** 收集当前已展开且有子节点的 nodeKey */
function collectExpandedKeys(): string[] {
  const nodesMap = getTreeNodesMap();
  if (!nodesMap) return [];
  const keys: string[] = [];
  for (const [key, node] of Object.entries(nodesMap)) {
    if (node.expanded && (node.childNodes?.length ?? 0) > 0) {
      keys.push(key);
    }
  }
  return keys;
}

/** 用户展开/收起后写入缓存 */
function persistExpandedState() {
  void nextTick(() => {
    writeCachedExpandedKeys(collectExpandedKeys());
  });
}

/**
 * 恢复展开状态：有缓存则按缓存；首次无缓存时：
 * - 本诊（按类型）：类型夹展开
 * - 仅模板：住院模板根/范围/类型夹展开，告知书等收起
 * - 历史：科室夹展开
 */
function restoreExpandedState() {
  void nextTick(() => {
    const nodesMap = getTreeNodesMap();
    if (!nodesMap) return;
    const cached = readCachedExpandedKeys();
    if (!cached) {
      if (props.sidebarMode === 'templatesOnly') {
        for (const [key, node] of Object.entries(nodesMap)) {
          if ((node.childNodes?.length ?? 0) === 0) continue;
          if (
            key === 'cat:NOTICE' ||
            key === 'cat:SURGERY' ||
            key === 'cat:OTHER' ||
            key === 'cat:HISTORY'
          ) {
            node.expanded = false;
            continue;
          }
          node.expanded = true;
        }
        return;
      }
      for (const node of Object.values(nodesMap)) {
        if ((node.childNodes?.length ?? 0) > 0) {
          node.expanded = true;
        }
      }
      return;
    }
    const expandedSet = new Set(cached);
    for (const [key, node] of Object.entries(nodesMap)) {
      if ((node.childNodes?.length ?? 0) === 0) continue;
      if (
        key === 'cat:CURRENT' ||
        key.startsWith('type:CURRENT:') ||
        (key.startsWith('doc:') && (node.childNodes?.length ?? 0) > 0) ||
        (key.startsWith('hist-doc:') && (node.childNodes?.length ?? 0) > 0)
      ) {
        node.expanded = true;
        continue;
      }
      node.expanded = expandedSet.has(key);
    }
  });
}

function resolveEncounterClassCode(kind: EmrTemplateStationKind | undefined): string | undefined {
  if (kind === EMR_TEMPLATE_STATION_KIND.OUTPATIENT) {
    return EMR_TEMPLATE_ENCOUNTER_CLASS.AMB;
  }
  if (kind === EMR_TEMPLATE_STATION_KIND.INPATIENT) {
    return EMR_TEMPLATE_ENCOUNTER_CLASS.IMP;
  }
  return undefined;
}

/** 文书类型：走 documentType/getList（维护页同源，含 sortOrder） */
async function fetchDocumentTypesForTree(): Promise<DocumentTypeDto[]> {
  const params = props.documentTypesEnabledOnly ? { enabled: true } : {};
  const list = await getDocumentTypeListApi(params);
  const rows = unwrapApiList<DocumentTypeDto>(list);
  if (rows.length > 0 || !props.documentTypesEnabledOnly) {
    return rows;
  }
  const fallback = await getDocumentTypeListApi({});
  return unwrapApiList<DocumentTypeDto>(fallback);
}

/** 模板分页拉全量（listForStation 不可用时的回退） */
async function fetchTemplatesByPagedList(encounterClassCode?: string): Promise<TemplateDto[]> {
  const all: TemplateDto[] = [];
  let pageNo = 1;
  while (true) {
    const res = await getTemplateListApi({
      pageNo,
      pageSize: PAGE_SIZE,
      enabled: props.templatesEnabledOnly ? true : undefined,
      encounterClassCode,
    });
    const batch = res?.content ?? [];
    all.push(...batch);
    if (batch.length === 0 || batch.length < PAGE_SIZE) break;
    pageNo += 1;
  }
  return all;
}

async function fetchTemplatesForTree(): Promise<TemplateDto[]> {
  const kind = props.stationKind;
  const encounterClassCode = resolveEncounterClassCode(kind);
  if (
    kind !== EMR_TEMPLATE_STATION_KIND.OUTPATIENT &&
    kind !== EMR_TEMPLATE_STATION_KIND.INPATIENT
  ) {
    return fetchTemplatesByPagedList(undefined);
  }

  try {
    // 医生站必须走可见性过滤（全院 + 当前登录科室 + 本人个人模板）；
    // 空列表也是合法结果，禁止回退到 getList（否则会漏科室过滤或串科室）。
    const list = await listTemplatesForStationApi({
      stationKind: kind,
      enabled: props.templatesEnabledOnly ? true : undefined,
    });
    return unwrapApiList<TemplateDto>(list);
  } catch (stationError) {
    console.warn('[EmrTemplateTree] listForStation failed, fallback to getList', stationError);
    return fetchTemplatesByPagedList(encounterClassCode);
  }
}

function resolveDocumentSortMode(): EmrDocumentSortMode {
  return props.stationKind === EMR_TEMPLATE_STATION_KIND.INPATIENT
    ? 'createdAtAsc'
    : 'updatedAtDesc';
}

/** 空类型夹覆盖的目录：住院入院/病程/出院/告知/手术；门诊病历/告知 */
function resolveTypeCatalogCategories(): string[] | undefined {
  if (
    props.restrictHistoryToInpatient &&
    props.stationKind === EMR_TEMPLATE_STATION_KIND.INPATIENT
  ) {
    return ['INPATIENT'];
  }
  if (props.stationKind === EMR_TEMPLATE_STATION_KIND.INPATIENT) {
    return ['INPATIENT', 'NOTICE', 'SURGERY'];
  }
  if (props.stationKind === EMR_TEMPLATE_STATION_KIND.OUTPATIENT) {
    return ['OUTPATIENT', 'NOTICE'];
  }
  return undefined;
}

function rebuildTree() {
  // 仅护士站「住院病历调阅」收窄目录；病案只读/医生站按就诊打开须展示本就诊全部文书
  const allowedCategories =
    props.restrictHistoryToInpatient && props.stationKind === EMR_TEMPLATE_STATION_KIND.INPATIENT
      ? ['INPATIENT']
      : undefined;
  const sidebarMode = props.sidebarMode ?? 'all';
  treeData.value = buildEmrTemplateTree(
    cachedTypes.value,
    sidebarMode === 'documentsOnly' ? [] : cachedTemplates.value,
    props.documents ?? [],
    sidebarMode === 'templatesOnly' ? [] : (props.historyDocuments ?? []),
    {
      allowedCategories,
      currentEncounterId: props.currentEncounterId,
      groupByDocumentType: props.stationKind === EMR_TEMPLATE_STATION_KIND.INPATIENT,
      historyRootLabel: props.historyRootLabel,
      sidebarMode,
      documentGroupBy: props.documentGroupBy,
      documentSort: resolveDocumentSortMode(),
      typeCatalogCategories: resolveTypeCatalogCategories(),
      progressOutlineByDocId: props.progressOutlineByDocId,
    },
  );
}

async function syncCurrentHighlight() {
  await nextTick();
  const id = preserveApiIdForRequest(props.currentDocumentId) ?? '';
  if (!id) {
    treeRef.value?.setCurrentKey?.(undefined);
    return;
  }
  // 本次文书用 doc:，历史节点用 hist-doc:
  const docKey = `doc:${id}`;
  const histKey = `hist-doc:${id}`;
  const store = treeRef.value?.store as undefined | { nodesMap?: Record<string, unknown> };
  const nodesMap = store?.nodesMap;
  if (nodesMap?.[docKey]) {
    treeRef.value?.setCurrentKey?.(docKey);
    return;
  }
  if (nodesMap?.[histKey]) {
    treeRef.value?.setCurrentKey?.(histKey);
    return;
  }
  treeRef.value?.setCurrentKey?.(docKey);
}

async function loadTree() {
  closeCtxMenu();
  loading.value = true;
  let partialFailure = false;
  const sidebarMode = props.sidebarMode ?? 'all';
  // 本诊页也要模板列表，供类型夹右键「新建」
  const skipTemplates = props.viewOnly;
  try {
    const [typesResult, templatesResult] = await Promise.allSettled([
      fetchDocumentTypesForTree(),
      // 只读调阅不拉模板；本诊页仍要拉，供类型夹右键新建
      skipTemplates ? Promise.resolve([] as TemplateDto[]) : fetchTemplatesForTree(),
    ]);

    const typeList =
      typesResult.status === 'fulfilled'
        ? typesResult.value
        : ((partialFailure = true), console.error(typesResult.reason), []);
    const templates =
      templatesResult.status === 'fulfilled'
        ? templatesResult.value
        : ((partialFailure = true), console.error(templatesResult.reason), []);

    if (
      typeList.length === 0 &&
      templates.length === 0 &&
      !skipTemplates &&
      sidebarMode !== 'documentsOnly'
    ) {
      const reason =
        typesResult.status === 'rejected'
          ? typesResult.reason
          : templatesResult.status === 'rejected'
            ? templatesResult.reason
            : undefined;
      if (reason) {
        throw reason;
      }
    }

    cachedTypes.value = typeList;
    cachedTemplates.value = templates;
    rebuildTree();
    if (partialFailure) {
      ElMessage.warning('部分模板数据加载失败，已展示可用内容');
    }
    await nextTick();
    treeRef.value?.filter((props.filterText ?? '').trim());
    restoreExpandedState();
    await syncCurrentHighlight();
  } catch (error) {
    console.error(error);
    cachedTypes.value = [];
    cachedTemplates.value = [];
    treeData.value = [];
    const detail =
      error instanceof Error && error.message.trim() ? `：${error.message.trim()}` : '';
    ElMessage.error(
      (sidebarMode === 'documentsOnly' ? '加载已写病历失败' : '加载病历模板树失败') + detail,
    );
  } finally {
    loading.value = false;
  }
}

function filterNode(value: string, data: TreeNodeData, _child: Node) {
  if (!value) return true;
  const node = data as EmrTemplateTreeNode;
  const kw = value.toLowerCase();
  const title = node.isDocument && node.document ? formatDocumentCardPrimary(node.document) : '';
  const haystack = [node.label, node.documentTypeName, title].filter(Boolean).join(' ').toLowerCase();
  return haystack.includes(kw);
}

function isDocumentActive(node: EmrTemplateTreeNode): boolean {
  if (!node.isDocument || !node.document) return false;
  const id = preserveApiIdForRequest(node.document.id) ?? '';
  const current = preserveApiIdForRequest(props.currentDocumentId) ?? '';
  return Boolean(id && current && id === current);
}

/** 文书归属就诊 ≠ 当前医生站就诊 */
function isOtherEncounterDocument(doc: DocumentSummaryDto | undefined): boolean {
  if (!doc) return false;
  const current = preserveApiIdForRequest(props.currentEncounterId) ?? '';
  if (!current) return false;
  const docEnc = preserveApiIdForRequest(doc.encounterId) ?? '';
  return Boolean(docEnc && docEnc !== current);
}

/** 当前登录用户是否为文书创建人 */
function isDocumentCreatedByCurrentUser(doc: DocumentSummaryDto | undefined): boolean {
  if (!doc) return false;
  const creatorId = preserveApiIdForRequest(doc.createdBy) ?? '';
  const me = preserveApiIdForRequest(userStore.userInfo?.id) ?? '';
  return Boolean(creatorId && me && creatorId === me);
}

/** 是否展示右键「删除病历」：本次就诊且本人创建 */
function canDeleteDocument(node: EmrTemplateTreeNode): boolean {
  if (props.viewOnly) return false;
  if (!node.isDocument || !node.document) return false;
  if (isOtherEncounterDocument(node.document)) return false;
  const current = preserveApiIdForRequest(props.currentEncounterId) ?? '';
  const docEnc = preserveApiIdForRequest(node.document.encounterId) ?? '';
  if (!current || !docEnc || docEnc !== current) return false;
  const id = preserveApiIdForRequest(node.document.id) ?? '';
  if (!id) return false;
  return isDocumentCreatedByCurrentUser(node.document);
}

/**
 * 是否展示右键「重命名」：本次就诊、未归档/待归档；
 * 住院站与保存正文同口径（可多人改），门诊仅创建者。
 */
function canRenameDocument(node: EmrTemplateTreeNode): boolean {
  if (props.viewOnly) return false;
  if (!node.isDocument || !node.document) return false;
  if (isOtherEncounterDocument(node.document)) return false;
  const current = preserveApiIdForRequest(props.currentEncounterId) ?? '';
  const docEnc = preserveApiIdForRequest(node.document.encounterId) ?? '';
  if (!current || !docEnc || docEnc !== current) return false;
  const id = preserveApiIdForRequest(node.document.id) ?? '';
  if (!id) return false;
  const status = (node.document.status ?? '').trim();
  // 待归档/已归档标题冻结，与后端 updateTitle 门禁一致
  if (status === 'ARCHIVED' || status === 'PENDING_ARCHIVE') return false;
  if (props.stationKind === EMR_TEMPLATE_STATION_KIND.INPATIENT) return true;
  return isDocumentCreatedByCurrentUser(node.document);
}

/** 是否可「复用到本次就诊」：非本次就诊文书（非只读调阅） */
function canReuseDocument(node: EmrTemplateTreeNode): boolean {
  if (props.viewOnly) return false;
  if (!node.isDocument || !node.document) return false;
  const id = preserveApiIdForRequest(node.document.id) ?? '';
  if (!id) return false;
  return isOtherEncounterDocument(node.document);
}

/**
 * 医生站可维护的模板：个人（本人）/ 科室（当前登录科室）；全院模板请走基础数据维护。
 */
function canManageTemplate(node: EmrTemplateTreeNode): boolean {
  if (props.viewOnly) return false;
  if (!node.isTemplate || !node.template) return false;
  const id = preserveApiIdForRequest(node.template.id) ?? '';
  if (!id) return false;
  const scope = String(node.template.scopeLevel ?? '')
    .trim()
    .toUpperCase();
  if (scope === EMR_TEMPLATE_SCOPE_LEVEL.PERSONAL) {
    const ownerId = preserveApiIdForRequest(node.template.ownerPractitionerId) ?? '';
    const me = resolveLoginPractitionerIdForRequest(
      userStore.userInfo as Record<string, unknown> | undefined,
    );
    return Boolean(ownerId && me && ownerId === me);
  }
  if (scope === EMR_TEMPLATE_SCOPE_LEVEL.DEPARTMENT) {
    const orgId = preserveApiIdForRequest(node.template.organizationId) ?? '';
    const loginOrg = preserveApiIdForRequest(authStore.getSelectedOrganization()) ?? '';
    return Boolean(orgId && loginOrg && orgId === loginOrg);
  }
  return false;
}

/** 当前登录科室是否可用于科室模板 */
function hasLoginOrganization(): boolean {
  return Boolean(preserveApiIdForRequest(authStore.getSelectedOrganization()));
}

/** 当前账号是否可维护该范围（个人=本人，科室=登录科室） */
function canManageScope(scope?: string): boolean {
  if (props.viewOnly) return false;
  const code = String(scope ?? '')
    .trim()
    .toUpperCase();
  if (code === EMR_TEMPLATE_SCOPE_LEVEL.PERSONAL) {
    return Boolean(
      resolveLoginPractitionerIdForRequest(
        userStore.userInfo as Record<string, unknown> | undefined,
      ),
    );
  }
  if (code === EMR_TEMPLATE_SCOPE_LEVEL.DEPARTMENT) {
    return hasLoginOrganization();
  }
  return false;
}

/** 医生站就诊类别：住院 IMP / 门诊 AMB */
function resolveEncounterClassForCreate(): string {
  if (props.stationKind === EMR_TEMPLATE_STATION_KIND.INPATIENT) {
    return EMR_TEMPLATE_ENCOUNTER_CLASS.IMP;
  }
  return EMR_TEMPLATE_ENCOUNTER_CLASS.AMB;
}

/** 模板范围展示名，供「新建：日常病程（全院）」区分个人/科室/全院 */
function formatScopeSuffix(tpl: TemplateDto): string {
  const scope = String(tpl.scopeLevel ?? '')
    .trim()
    .toUpperCase();
  if (scope === EMR_TEMPLATE_SCOPE_LEVEL.PERSONAL) return '个人';
  if (scope === EMR_TEMPLATE_SCOPE_LEVEL.DEPARTMENT) return '科室';
  if (scope === EMR_TEMPLATE_SCOPE_LEVEL.HOSPITAL) return '全院';
  return '';
}

/** 指定文书类型下可用来新建的模板（排除文件夹） */
function templatesForDocumentType(typeCode: string): TemplateDto[] {
  const code = typeCode.trim().toUpperCase();
  if (!code) return [];
  return cachedTemplates.value
    .filter((tpl) => !isEmrTemplateFolder(tpl))
    .filter((tpl) => String(tpl.documentTypeCode ?? '').trim().toUpperCase() === code)
    .toSorted((a, b) =>
      (a.name ?? '').localeCompare(b.name ?? '', 'zh-CN', { numeric: true }),
    );
}

/** 病程新增用的模板：平台码 + 节点自身类型码 + 类型名带「病程记录」 */
function listProgressTemplates(node?: EmrTemplateTreeNode): TemplateDto[] {
  const seen = new Set<string>();
  const rows: TemplateDto[] = [];
  const codes = new Set<string>([EMR_DOCUMENT_TYPE_PROGRESS_NOTE]);
  const nodeCode = String(node?.documentTypeCode ?? '').trim().toUpperCase();
  if (nodeCode) codes.add(nodeCode);
  for (const code of codes) {
    for (const tpl of templatesForDocumentType(code)) {
      const id = preserveApiIdForRequest(tpl.id) ?? '';
      if (!id || seen.has(id)) continue;
      seen.add(id);
      rows.push(tpl);
    }
  }
  for (const tpl of cachedTemplates.value) {
    if (isEmrTemplateFolder(tpl)) continue;
    const id = preserveApiIdForRequest(tpl.id) ?? '';
    if (!id || seen.has(id)) continue;
    if (
      isProgressNoteTypeCode(tpl.documentTypeCode) ||
      isProgressNoteTypeName(tpl.documentTypeName)
    ) {
      seen.add(id);
      rows.push(tpl);
    }
  }
  return rows.toSorted((a, b) =>
    (a.name ?? '').localeCompare(b.name ?? '', 'zh-CN', { numeric: true }),
  );
}

/** 本诊已写病程，按创建时间升序 */
function listCurrentProgressNotes(): DocumentSummaryDto[] {
  const enc = preserveApiIdForRequest(props.currentEncounterId) ?? '';
  const rows = (props.historyDocuments ?? []).filter((doc) => {
    if (!isProgressNoteDocument(doc)) return false;
    if (!enc) return true;
    return (preserveApiIdForRequest(doc.encounterId) ?? '') === enc;
  });
  return [...rows].toSorted((a, b) => {
    const ta = Date.parse(a.createdAt ?? '') || Date.parse(a.updatedAt ?? '') || 0;
    const tb = Date.parse(b.createdAt ?? '') || Date.parse(b.updatedAt ?? '') || 0;
    return ta - tb;
  });
}

/** 按模板编码取病程模板 */
function findProgressTemplateByCode(code: string): TemplateDto | undefined {
  const want = code.trim().toUpperCase();
  if (!want) return undefined;
  return listProgressTemplates().find(
    (tpl) => String(tpl.code ?? '').trim().toUpperCase() === want,
  );
}

/**
 * 续写选模板：尚无病程用首次；已有则用日常（避开 PN_FIRST 唯一约束）。
 */
function pickProgressTemplateForContinue(hasExistingDoc = false): TemplateDto | undefined {
  const tpls = listProgressTemplates();
  if (tpls.length === 0) return undefined;
  const hasExisting = hasExistingDoc || listCurrentProgressNotes().length > 0;
  if (!hasExisting) {
    return findProgressTemplateByCode(EMR_TEMPLATE_CODE_FIRST_PROGRESS) ?? tpls[0];
  }
  return (
    findProgressTemplateByCode(EMR_TEMPLATE_CODE_DAILY_PROGRESS) ??
    tpls.find(
      (tpl) =>
        String(tpl.code ?? '').trim().toUpperCase() !== EMR_TEMPLATE_CODE_FIRST_PROGRESS,
    ) ??
    tpls[0]
  );
}

/** 弹窗可选病程模板；已有文书时排除首次病程（同就诊只能一份） */
const progressTemplatesForDialog = computed(() => {
  const rows = listProgressTemplates();
  if (!progressEntrySource.value) return rows;
  return rows.filter(
    (tpl) =>
      String(tpl.code ?? '').trim().toUpperCase() !== EMR_TEMPLATE_CODE_FIRST_PROGRESS,
  );
});

/** 选中某个病程模板：标题跟模板名走 */
function handleProgressTemplatePick(id: string) {
  const key = String(id ?? '').trim();
  progressEntryTemplateId.value = key;
  const hit = listProgressTemplates().find(
    (tpl) => (preserveApiIdForRequest(tpl.id) ?? '') === key,
  );
  progressEntryTemplate.value = hit ?? null;
  if (hit) progressEntryTitle.value = (hit.name ?? '').trim();
}

/** 点常用词条：必须对上已有模板，不能只拿标题去插 */
function handleProgressTitleChange(name: string) {
  progressEntryTitle.value = name;
  const hit = listProgressTemplates().find(
    (tpl) => (tpl.name ?? '').trim() === name.trim(),
  );
  if (hit) {
    handleProgressTemplatePick(preserveApiIdForRequest(hit.id) ?? '');
    return;
  }
  ElMessage.warning(`未找到「${name}」模板，请先在「模板」中维护`);
}

/** 当前标题是否等于这条常用词条 */
function isProgressTitlePhraseActive(name: string): boolean {
  return progressEntryTitle.value.trim() === name.trim();
}

function formatNowForProgressEntry(): string {
  const d = new Date();
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}:00`;
}

/** 打开「新增病程」：已有文书时选对应模板和时间，再把模板整段贴到文末 */
function openProgressEntryDialog(
  node?: EmrTemplateTreeNode,
  tpl?: TemplateDto,
) {
  const existing = listCurrentProgressNotes();
  const source =
    node?.document ?? (existing.length > 0 ? existing[existing.length - 1] : undefined);
  const picked =
    tpl ?? pickProgressTemplateForContinue(Boolean(source));
  if (!source && !picked) {
    ElMessage.warning('暂无病程记录模板，请先在「模板」中维护首次/日常病程');
    return;
  }
  // 还没有病程文书：首次就是引用模板起稿，不要弹窗再打一段日常病程标题
  if (!source && picked) {
    emit('continueProgressNote', {
      template: picked,
      sourceDocument: undefined,
      entryTitle: (picked.name ?? '').trim() || '首次病程记录',
      recordedAt: formatNowForProgressEntry(),
    });
    return;
  }
  if (!picked) {
    ElMessage.warning('请先在「模板」中维护对应病程模板');
    return;
  }
  const defaultTitle = (picked.name ?? '').trim() || '日常病程记录';
  progressEntrySource.value = source;
  progressEntryTemplate.value = picked;
  progressEntryTemplateId.value = preserveApiIdForRequest(picked.id) ?? '';
  progressEntryTitle.value = defaultTitle;
  progressEntryTime.value = formatNowForProgressEntry();
  progressEntryDialogOpen.value = true;
}

/** 确认新增：必须带上对应病程模板，再按所选时间套整段 */
function confirmProgressEntryDialog() {
  const recordedAt = progressEntryTime.value.trim();
  if (!recordedAt) {
    ElMessage.warning('请选择时间');
    return;
  }
  const source = progressEntrySource.value;
  const tpl = progressEntryTemplate.value;
  if (!tpl) {
    ElMessage.warning('请选择病程模板。每种病程都要有对应模板，不能只插标题和时间');
    return;
  }
  const title = progressEntryTitle.value.trim() || (tpl.name ?? '').trim();
  if (!title) {
    ElMessage.warning('该模板缺少名称');
    return;
  }
  const pickedCode = String(tpl.code ?? '').trim().toUpperCase();
  if (source && pickedCode === EMR_TEMPLATE_CODE_FIRST_PROGRESS) {
    ElMessage.warning('该就诊已有病程记录，请改选日常病程或查房模板');
    return;
  }
  progressEntryDialogOpen.value = false;
  emit('continueProgressNote', {
    template: tpl,
    sourceDocument: source,
    entryTitle: title,
    recordedAt,
  });
}

/** 本诊病程夹 / 文书：打开时间+模板弹窗 */
function handleNewProgressNote(node?: EmrTemplateTreeNode) {
  openProgressEntryDialog(node);
}

/** 某范围下的自定义文件夹 */
function customFoldersOfScope(scope?: string): TemplateDto[] {
  const code = String(scope ?? '')
    .trim()
    .toUpperCase();
  if (!code) return [];
  return cachedTemplates.value
    .filter((tpl) => isEmrTemplateFolder(tpl))
    .filter((tpl) => String(tpl.scopeLevel ?? '').trim().toUpperCase() === code)
    .toSorted((a, b) =>
      (a.name ?? '').localeCompare(b.name ?? '', 'zh-CN', { numeric: true }),
    );
}

/** 本诊已写是否可存为模板：本次就诊、未归档 */
function canSaveAsTemplateDocument(node: EmrTemplateTreeNode): boolean {
  if (props.viewOnly) return false;
  if (!node.isDocument || !node.document) return false;
  if (isOtherEncounterDocument(node.document)) return false;
  const current = preserveApiIdForRequest(props.currentEncounterId) ?? '';
  const docEnc = preserveApiIdForRequest(node.document.encounterId) ?? '';
  if (!current || !docEnc || docEnc !== current) return false;
  const status = (node.document.status ?? '').trim();
  if (status === 'ARCHIVED' || status === 'PENDING_ARCHIVE') return false;
  return Boolean((node.document.documentTypeCode ?? '').trim());
}

/** 本诊文书类型夹 */
function isCurrentTypeFolder(node: EmrTemplateTreeNode): boolean {
  return node.nodeKey.startsWith('type:CURRENT:');
}

/** 节点是否按病程处理（类型码或类型名） */
function isProgressNoteNode(node: EmrTemplateTreeNode): boolean {
  if (node.isProgressNoteRoot) return true;
  if (isProgressNoteTypeCode(node.documentTypeCode)) return true;
  if (isProgressNoteTypeName(node.documentTypeName)) return true;
  const doc = node.document;
  if (!doc) return false;
  return (
    isProgressNoteTypeCode(doc.documentTypeCode) ||
    isProgressNoteTypeName(doc.documentTypeName)
  );
}

/** 右键「新增病程」：空夹、病程根、已有这份文书都可以追加 */
function isProgressNewTarget(node: EmrTemplateTreeNode): boolean {
  if (props.viewOnly) return false;
  if (node.isProgressEntry) return false;
  if (node.isProgressNoteRoot) return true;
  if (node.isDocument && isProgressNoteNode(node)) return true;
  return isCurrentTypeFolder(node) && isProgressNoteNode(node);
}

/** 病程右键：默认新增 + 各模板当一段插入 */
function listProgressNewActions(node: EmrTemplateTreeNode): CtxAction[] {
  const tpls = listProgressTemplates(node);
  const acts: CtxAction[] = [{ command: 'new-progress-note', label: '新增病程记录' }];
  const hasDoc = listCurrentProgressNotes().length > 0 || Boolean(node.document);
  let firstTpl = true;
  for (const tpl of tpls) {
    const code = String(tpl.code ?? '').trim().toUpperCase();
    if (hasDoc && code === EMR_TEMPLATE_CODE_FIRST_PROGRESS) continue;
    const id = preserveApiIdForRequest(tpl.id) ?? '';
    if (!id) continue;
    const name = (tpl.name ?? '').trim() || '未命名模板';
    const suffix = formatScopeSuffix(tpl);
    acts.push({
      command: `new-from-tpl:${id}`,
      label: suffix ? `新增：${name}（${suffix}）` : `新增：${name}`,
      divided: firstTpl,
    });
    firstTpl = false;
  }
  return acts;
}

/** 病程根/已有病程文书：新增段 + 打开/重命名/删除 */
function listProgressDocumentActions(data: EmrTemplateTreeNode): CtxAction[] {
  const acts = listProgressNewActions(data);
  if (canReuseDocument(data)) {
    acts.push({ command: 'reuse', label: '复用到本次就诊', divided: true });
  }
  acts.push({ command: 'openInNewTab', label: '在新标签打开' });
  if (canRenameDocument(data)) {
    acts.push({ command: 'rename-document', label: '重命名' });
  }
  if (canSaveAsTemplateDocument(data)) {
    acts.push({ command: 'save-as-template', label: '存为模板…' });
  }
  if (canDeleteDocument(data)) {
    acts.push({
      command: 'delete-document',
      label: '删除病历',
      divided: true,
      danger: true,
    });
  }
  return acts;
}

/** 按节点身份拼右键菜单；无可操作项则不弹 */
function listContextActions(data: EmrTemplateTreeNode): CtxAction[] {
  if (data.isProgressEntry) return [];

  if (data.isDocument && data.document && isProgressNewTarget(data)) {
    return listProgressDocumentActions(data);
  }

  if (data.isDocument && data.document) {
    const acts: CtxAction[] = [];
    if (canReuseDocument(data)) {
      acts.push({ command: 'reuse', label: '复用到本次就诊' });
    }
    acts.push({ command: 'openInNewTab', label: '在新标签打开' });
    if (canRenameDocument(data)) {
      acts.push({ command: 'rename-document', label: '重命名' });
    }
    if (canSaveAsTemplateDocument(data)) {
      acts.push({ command: 'save-as-template', label: '存为模板…' });
    }
    if (canDeleteDocument(data)) {
      acts.push({
        command: 'delete-document',
        label: '删除病历',
        divided: true,
        danger: true,
      });
    }
    return acts;
  }

  if (data.isTemplate && data.template) {
    const acts: CtxAction[] = [{ command: 'use-template', label: '使用该模板新建' }];
    if (props.viewOnly) return acts;
    const scope = String(data.template.scopeLevel ?? '')
      .trim()
      .toUpperCase();
    if (scope === EMR_TEMPLATE_SCOPE_LEVEL.HOSPITAL) {
      acts.push({ command: 'copy-personal', label: '另存为个人模板' });
      if (hasLoginOrganization()) {
        acts.push({ command: 'copy-department', label: '另存为科室模板' });
      }
      return acts;
    }
    if (!canManageTemplate(data)) return acts;
    acts.push({ command: 'rename-template', label: '重命名' });
    acts.push({
      command: 'update-template',
      label: '用当前病历更新内容',
      disabled: !props.canUpdateTemplateContent,
    });
    const parentId = preserveApiIdForRequest(data.template.parentId) ?? '';
    let moveDivided = true;
    // 同范围自定义夹，供移入
    for (const folder of customFoldersOfScope(scope)) {
      const folderId = preserveApiIdForRequest(folder.id) ?? '';
      if (!folderId || folderId === parentId) continue;
      const folderName = (folder.name ?? '').trim() || '未命名文件夹';
      acts.push({
        command: `move-in:${folderId}`,
        label: `移入「${folderName}」`,
        divided: moveDivided,
      });
      moveDivided = false;
    }
    if (parentId) {
      acts.push({ command: 'move-out', label: '移出文件夹', divided: moveDivided });
    }
    // 预制病程（PN_*）禁止删除，名称和正文仍可改
    if (!isPresetProgressTemplateCode(data.template.code)) {
      acts.push({
        command: 'delete-template',
        label: '删除模板',
        divided: true,
        danger: true,
      });
    }
    return acts;
  }

  if (props.viewOnly) return [];

  if (data.isCustomFolder && canManageScope(data.scopeLevel)) {
    return [
      { command: 'new-template', label: '新建模板' },
      { command: 'rename-folder', label: '重命名文件夹', divided: true },
      { command: 'delete-folder', label: '删除文件夹', danger: true },
    ];
  }

  if (
    data.isScopeGroup &&
    (data.scopeLevel === EMR_TEMPLATE_SCOPE_LEVEL.PERSONAL ||
      data.scopeLevel === EMR_TEMPLATE_SCOPE_LEVEL.DEPARTMENT) &&
    canManageScope(data.scopeLevel)
  ) {
    return [
      { command: 'new-folder', label: '新建文件夹' },
      { command: 'new-template', label: '新建模板' },
    ];
  }

  if (isProgressNewTarget(data) && data.documentTypeCode) {
    return listProgressNewActions(data);
  }

  if (isCurrentTypeFolder(data) && data.documentTypeCode) {
    const tpls = templatesForDocumentType(data.documentTypeCode);
    const acts: CtxAction[] = [];
    let firstTpl = true;
    for (const tpl of tpls) {
      const id = preserveApiIdForRequest(tpl.id) ?? '';
      const name = (tpl.name ?? '').trim() || '未命名模板';
      const suffix = formatScopeSuffix(tpl);
      acts.push({
        command: `new-from-tpl:${id}`,
        label: suffix ? `新建：${name}（${suffix}）` : `新建：${name}`,
        divided: firstTpl && acts.length > 0,
      });
      firstTpl = false;
    }
    return acts;
  }

  return [];
}

/** 当前右键节点的菜单项 */
const ctxMenuActions = computed(() => {
  const node = ctxMenu.value.node;
  if (!node) return [];
  return listContextActions(node);
});

/** 新建模板弹窗可选文书类型（跟侧栏目录分类一致） */
function newTplTypeOptions(): { code: string; name: string }[] {
  const catalog = new Set(
    (resolveTypeCatalogCategories() ?? []).map((c) => c.trim().toUpperCase()).filter(Boolean),
  );
  const rows: { code: string; name: string }[] = [];
  for (const dt of cachedTypes.value) {
    const code = String(dt.code ?? '').trim();
    if (!code) continue;
    const cat = resolveEmrDirectoryCategory(code, dt.categoryCode);
    if (catalog.size > 0 && !catalog.has(cat)) continue;
    rows.push({
      code,
      name: resolveDocumentTypeDisplayName(code, dt.name),
    });
  }
  return rows;
}

/** 静默刷新模板树（建夹/另存后） */
async function refreshTemplatesAndTree() {
  try {
    cachedTemplates.value = await fetchTemplatesForTree();
  } catch {
    ElMessage.error('刷新模板失败');
    return;
  }
  rebuildTree();
  await nextTick();
  treeRef.value?.filter((props.filterText ?? '').trim());
  restoreExpandedState();
}

/** 打开个人/科室「新建模板」弹窗 */
function openNewTemplateDialog(node: EmrTemplateTreeNode) {
  const scope = String(node.scopeLevel ?? '')
    .trim()
    .toUpperCase();
  if (scope !== EMR_TEMPLATE_SCOPE_LEVEL.PERSONAL && scope !== EMR_TEMPLATE_SCOPE_LEVEL.DEPARTMENT) {
    return;
  }
  if (!canManageScope(scope)) {
    ElMessage.warning('仅可在本人个人或当前登录科室下新建模板');
    return;
  }
  const types = newTplTypeOptions();
  newTplScope.value = scope === EMR_TEMPLATE_SCOPE_LEVEL.DEPARTMENT ? 'DEPARTMENT' : 'PERSONAL';
  newTplParentId.value = node.isCustomFolder ? (node.folderId ?? '') : '';
  newTplName.value = '';
  newTplTypeCode.value =
    types.find((t) => t.code === 'PROGRESS_NOTE')?.code ||
    types.find((t) => t.code === 'OUTPATIENT_RECORD')?.code ||
    types[0]?.code ||
    '';
  newTplDialogOpen.value = true;
}

/** 提交空白个人/科室模板 */
async function confirmNewTemplate() {
  const name = newTplName.value.trim();
  if (!name) {
    ElMessage.warning('请输入模板名称');
    return;
  }
  const typeCode = newTplTypeCode.value.trim();
  if (!typeCode) {
    ElMessage.warning('请选择文书类型');
    return;
  }
  if (newTplScope.value === 'PERSONAL') {
    const me = resolveLoginPractitionerIdForRequest(
      userStore.userInfo as Record<string, unknown> | undefined,
    );
    if (!me) {
      ElMessage.warning('当前账号未关联医务人员，无法新建个人模板');
      return;
    }
  } else if (!hasLoginOrganization()) {
    ElMessage.warning('请先选择登录科室后再新建科室模板');
    return;
  }
  newTplSaving.value = true;
  try {
    await createTemplateApi({
      name,
      documentTypeCode: typeCode,
      scopeLevel:
        newTplScope.value === 'DEPARTMENT'
          ? EMR_TEMPLATE_SCOPE_LEVEL.DEPARTMENT
          : EMR_TEMPLATE_SCOPE_LEVEL.PERSONAL,
      encounterClassCode: resolveEncounterClassForCreate(),
      organizationId:
        newTplScope.value === 'DEPARTMENT'
          ? (preserveApiIdForRequest(authStore.getSelectedOrganization()) ?? undefined)
          : undefined,
      ownerPractitionerId:
        newTplScope.value === 'PERSONAL'
          ? resolveLoginPractitionerIdForRequest(
              userStore.userInfo as Record<string, unknown> | undefined,
            ) || undefined
          : undefined,
      parentId: newTplParentId.value.trim() || undefined,
      fromDoctorStation: true,
      content: serializeEmrTemplateContent(emptyStationRecordDoc()),
      enabled: true,
    });
    ElMessage.success(newTplScope.value === 'DEPARTMENT' ? '已新建科室模板' : '已新建个人模板');
    newTplDialogOpen.value = false;
    await refreshTemplatesAndTree();
  } catch {
    // 拦截器已提示
  } finally {
    newTplSaving.value = false;
  }
}

/** 范围夹：新建自定义文件夹 */
async function createScopeFolder(scopeLevel?: string) {
  const scope = String(scopeLevel ?? '')
    .trim()
    .toUpperCase();
  if (scope !== EMR_TEMPLATE_SCOPE_LEVEL.PERSONAL && scope !== EMR_TEMPLATE_SCOPE_LEVEL.DEPARTMENT) {
    return;
  }
  if (!canManageScope(scope)) {
    ElMessage.warning('仅可在本人个人或当前登录科室下新建文件夹');
    return;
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
    return;
  }
  if (!folderName) return;
  try {
    await createTemplateApi({
      name: folderName,
      scopeLevel: scope,
      encounterClassCode: resolveEncounterClassForCreate(),
      organizationId:
        scope === EMR_TEMPLATE_SCOPE_LEVEL.DEPARTMENT
          ? (preserveApiIdForRequest(authStore.getSelectedOrganization()) ?? undefined)
          : undefined,
      ownerPractitionerId:
        scope === EMR_TEMPLATE_SCOPE_LEVEL.PERSONAL
          ? resolveLoginPractitionerIdForRequest(
              userStore.userInfo as Record<string, unknown> | undefined,
            ) || undefined
          : undefined,
      fromDoctorStation: true,
      folder: true,
      enabled: true,
    });
    ElMessage.success('已新建文件夹');
    await refreshTemplatesAndTree();
  } catch {
    // 拦截器已提示
  }
}

/** 自定义夹改名 */
async function renameCustomFolder(node: EmrTemplateTreeNode) {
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
    await refreshTemplatesAndTree();
  } catch {
    // 拦截器已提示
  }
}

/** 删自定义夹：夹内模板改为未分组 */
async function deleteCustomFolder(node: EmrTemplateTreeNode) {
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
    await refreshTemplatesAndTree();
  } catch {
    // 拦截器已提示
  }
}

/** 全院模板另存为个人或科室 */
async function copyTemplateToScope(
  tpl: TemplateDto,
  scope: typeof EMR_TEMPLATE_SCOPE_LEVEL.DEPARTMENT | typeof EMR_TEMPLATE_SCOPE_LEVEL.PERSONAL,
) {
  const sourceId = preserveApiIdForRequest(tpl.id) ?? '';
  if (!sourceId) {
    ElMessage.warning('该模板缺少有效 ID');
    return;
  }
  if (scope === EMR_TEMPLATE_SCOPE_LEVEL.PERSONAL) {
    const me = resolveLoginPractitionerIdForRequest(
      userStore.userInfo as Record<string, unknown> | undefined,
    );
    if (!me) {
      ElMessage.warning('当前账号未关联医务人员，无法另存为个人模板');
      return;
    }
  } else if (!hasLoginOrganization()) {
    ElMessage.warning('请先选择登录科室后再另存为科室模板');
    return;
  }
  const currentName = (tpl.name ?? '').trim();
  const scopeLabel = scope === EMR_TEMPLATE_SCOPE_LEVEL.DEPARTMENT ? '科室' : '个人';
  let name = currentName;
  try {
    const { value } = await ElMessageBox.prompt('请输入模板名称', `另存为${scopeLabel}模板`, {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      inputValue: currentName,
      inputPattern: /\S+/,
      inputErrorMessage: '模板名称不能为空',
    });
    name = String(value ?? '').trim();
  } catch {
    return;
  }
  if (!name) return;
  try {
    const detail = await getTemplateContentApi({ templateId: sourceId });
    await createTemplateApi({
      name,
      documentTypeCode: (detail.documentTypeCode ?? tpl.documentTypeCode ?? '').trim() || undefined,
      scopeLevel: scope,
      encounterClassCode: resolveEncounterClassForCreate(),
      organizationId:
        scope === EMR_TEMPLATE_SCOPE_LEVEL.DEPARTMENT
          ? (preserveApiIdForRequest(authStore.getSelectedOrganization()) ?? undefined)
          : undefined,
      ownerPractitionerId:
        scope === EMR_TEMPLATE_SCOPE_LEVEL.PERSONAL
          ? resolveLoginPractitionerIdForRequest(
              userStore.userInfo as Record<string, unknown> | undefined,
            ) || undefined
          : undefined,
      fromDoctorStation: true,
      content: detail.content ?? emptyStationRecordDoc(),
      enabled: true,
    });
    ElMessage.success(`已另存为${scopeLabel}模板`);
    await refreshTemplatesAndTree();
  } catch {
    // 拦截器已提示
  }
}

/** 个人/科室模板移入或移出文件夹 */
async function moveTemplateToFolder(tpl: TemplateDto, folderId: string) {
  const id = preserveApiIdForRequest(tpl.id) ?? '';
  if (!id) return;
  try {
    await updateTemplateApi({
      id,
      parentId: folderId,
      parentIdSpecified: true,
    });
    ElMessage.success(folderId ? '已移入文件夹' : '已移出文件夹');
    await refreshTemplatesAndTree();
  } catch {
    // 拦截器已提示
  }
}

/** 本诊类型夹：按所选模板新建 */
function emitUseTemplate(tpl: TemplateDto) {
  const tplId = preserveApiIdForRequest(tpl.id) ?? '';
  if (!tplId) {
    ElMessage.warning('该模板缺少有效 ID');
    return;
  }
  emit('select', {
    nodeKey: `tpl:${tplId}`,
    label: (tpl.name ?? '').trim() || '模板',
    documentTypeCode: (tpl.documentTypeCode ?? '').trim() || undefined,
    documentTypeName: (tpl.documentTypeName ?? '').trim() || undefined,
    templateId: tplId,
    isTemplate: true,
    template: tpl,
    scopeLevel: String(tpl.scopeLevel ?? '').trim() || undefined,
  });
}

function isDocumentOpen(node: EmrTemplateTreeNode): boolean {
  if (!node.isDocument || !node.document) return false;
  const id = preserveApiIdForRequest(node.document.id) ?? '';
  if (!id || isDocumentActive(node)) return false;
  return (props.openDocumentIds ?? []).some(
    (openId) => (preserveApiIdForRequest(openId) ?? '') === id,
  );
}

/** 门诊病历文书类型；侧栏固定显示类型名，不用主诉或模板名 */
const OUTPATIENT_RECORD_TYPE_CODE = 'OUTPATIENT_RECORD';

function isOutpatientRecordDoc(doc: DocumentSummaryDto): boolean {
  return (doc.documentTypeCode ?? '').trim() === OUTPATIENT_RECORD_TYPE_CODE;
}

/** 门诊病历侧栏文案：文书类型名，缺省「门诊病历」 */
function formatOutpatientRecordLabel(doc: DocumentSummaryDto): string {
  return resolveDocumentTypeDisplayName(
    OUTPATIENT_RECORD_TYPE_CODE,
    doc.documentTypeName,
  );
}

/** 卡片主行：具体文书标题优先（与打印页眉一致），勿只用类型名（告知书会糊成一片） */
function formatDocumentCardPrimary(doc: DocumentSummaryDto): string {
  if (isOutpatientRecordDoc(doc)) return formatOutpatientRecordLabel(doc);
  const rawTitle = (doc.title ?? '').trim();
  const strippedTitle = rawTitle
    .replace(/-\d{4}-\d{2}-\d{2}(?:[ T]\d{2}:\d{2}(?::\d{2})?)?.*$/u, '')
    .replace(/[（(]\s*标准\s*[）)]/g, '')
    .replace(/标准$/u, '')
    .trim();
  if (strippedTitle && !looksLikeDocumentTypeCode(strippedTitle)) return strippedTitle;
  const typeName = resolveDocumentTypeDisplayName(
    doc.documentTypeCode ?? '',
    doc.documentTypeName,
  );
  return typeName !== '未归类' ? typeName : (doc.chiefComplaint ?? '').trim() || '病历';
}

/** 卡片第二行：门诊病历固定类型名；其余展示文书标题（右键可重命名） */
function formatDocumentCardSubline(doc: DocumentSummaryDto): string {
  if (isOutpatientRecordDoc(doc)) return formatOutpatientRecordLabel(doc);
  return formatDocumentCardPrimary(doc);
}

/** 侧栏单行展示用短时间 */
function formatDocumentCardTimeShort(doc: DocumentSummaryDto): string {
  return formatDocumentTreeTimeShort(doc, resolveDocumentSortMode()) || '未保存';
}

/** 同级最后一个子节点：病程段竖线画成 └，其余画 ├ */
function isLastTreeSibling(node: Node): boolean {
  const siblings = node.parent?.childNodes;
  if (!siblings?.length) return true;
  return siblings[siblings.length - 1] === node;
}

function handleNodeClick(
  data: EmrTemplateTreeNode,
  _node: Node,
  _nodeInstance?: unknown,
  event?: MouseEvent,
) {
  if (data.isDocumentType || data.isGroup) return;
  if (data.isProgressEntry && data.document && data.progressTitleId) {
    emit('locateProgressEntry', {
      document: data.document,
      titleId: data.progressTitleId,
    });
    return;
  }
  if (data.isDocument && data.document) {
    if (event?.ctrlKey || event?.metaKey) {
      emit('openDocumentInNewTab', data.document);
      return;
    }
    emit('selectDocument', data.document);
    return;
  }
  if (data.isTemplate || data.templateId) {
    // 只读调阅不响应模板点击（目录中也不应出现模板节点）
    if (props.viewOnly) return;
    emit('select', data);
  }
}

/** 文书右键菜单：复用 / 新标签打开 / 重命名 / 删除（仅创建人） */
async function handleDocumentCommand(
  command: string,
  doc: DocumentSummaryDto,
  node?: EmrTemplateTreeNode,
) {
  if (command === 'reuse') {
    if (node && !canReuseDocument(node)) {
      ElMessage.warning('仅历史或关联病历可复用到本次就诊');
      return;
    }
    emit('reuseDocument', doc);
    return;
  }
  if (command === 'openInNewTab') {
    emit('openDocumentInNewTab', doc);
    return;
  }
  if (command === 'rename') {
    if (node && !canRenameDocument(node)) {
      ElMessage.warning('当前病历不可重命名');
      return;
    }
    emit('renameDocument', doc);
    return;
  }
  if (command === 'delete') {
    if (node && !canDeleteDocument(node)) {
      ElMessage.warning('仅创建者可删除该病历');
      return;
    }
    const title = formatDocumentCardPrimary(doc);
    try {
      await ElMessageBox.confirm(`确定删除病历「${title}」吗？删除后列表不再显示。`, '提示', {
        cancelButtonText: '取消',
        confirmButtonText: '确定',
        type: 'warning',
      });
    } catch {
      return;
    }
    emit('deleteDocument', doc);
  }
}

/** 模板右键：重命名 / 用当前病历更新 / 删除 */
async function handleTemplateCommand(
  command: string,
  tpl: TemplateDto,
  node?: EmrTemplateTreeNode,
) {
  if (node && !canManageTemplate(node)) {
    ElMessage.warning('仅可维护本人个人模板或本登录科室的科室模板');
    return;
  }
  if (command === 'rename') {
    emit('renameTemplate', tpl);
    return;
  }
  if (command === 'updateContent') {
    if (!props.canUpdateTemplateContent) {
      ElMessage.warning('请先打开可编辑病历后再更新模板内容');
      return;
    }
    emit('updateTemplateContent', tpl);
    return;
  }
  if (command === 'delete') {
    if (isPresetProgressTemplateCode(tpl.code)) {
      ElMessage.warning('平台预制病程模板不允许删除，仅可编辑内容和名称');
      return;
    }
    const title = (tpl.name ?? '').trim() || (tpl.code ?? '').trim() || '模板';
    try {
      await ElMessageBox.confirm(`确定删除模板「${title}」吗？删除后左侧树不再显示。`, '提示', {
        cancelButtonText: '取消',
        confirmButtonText: '确定',
        type: 'warning',
      });
    } catch {
      return;
    }
    emit('deleteTemplate', tpl);
  }
}

/** 树节点右键：按 command 分发到文书 / 模板 / 文件夹 */
async function handleContextCommand(data: EmrTemplateTreeNode, command: string) {
  if (!command || command === 'noop') return;

  if (command === 'reuse' && data.document) {
    await handleDocumentCommand('reuse', data.document, data);
    return;
  }
  if (command === 'openInNewTab' && data.document) {
    await handleDocumentCommand('openInNewTab', data.document, data);
    return;
  }
  if (command === 'rename-document' && data.document) {
    await handleDocumentCommand('rename', data.document, data);
    return;
  }
  if (command === 'delete-document' && data.document) {
    await handleDocumentCommand('delete', data.document, data);
    return;
  }
  if (command === 'save-as-template' && data.document) {
    if (!canSaveAsTemplateDocument(data)) {
      ElMessage.warning('当前病历不可存为模板');
      return;
    }
    emit('saveAsTemplate', data.document);
    return;
  }

  if (command === 'new-progress-note') {
    handleNewProgressNote(data);
    return;
  }
  if (command === 'use-template' && data.template) {
    emitUseTemplate(data.template);
    return;
  }
  if (command.startsWith('new-from-tpl:')) {
    const id = command.slice('new-from-tpl:'.length);
    const tpl = cachedTemplates.value.find((row) => preserveApiIdForRequest(row.id) === id);
    if (!tpl || isEmrTemplateFolder(tpl)) {
      ElMessage.warning('未找到该模板');
      return;
    }
    if (
      isProgressNoteTypeCode(tpl.documentTypeCode) ||
      isProgressNoteTypeName(tpl.documentTypeName)
    ) {
      openProgressEntryDialog(data, tpl);
      return;
    }
    emitUseTemplate(tpl);
    return;
  }
  if (command === 'copy-personal' && data.template) {
    await copyTemplateToScope(data.template, EMR_TEMPLATE_SCOPE_LEVEL.PERSONAL);
    return;
  }
  if (command === 'copy-department' && data.template) {
    await copyTemplateToScope(data.template, EMR_TEMPLATE_SCOPE_LEVEL.DEPARTMENT);
    return;
  }
  if (command === 'rename-template' && data.template) {
    await handleTemplateCommand('rename', data.template, data);
    return;
  }
  if (command === 'update-template' && data.template) {
    await handleTemplateCommand('updateContent', data.template, data);
    return;
  }
  if (command === 'delete-template' && data.template) {
    await handleTemplateCommand('delete', data.template, data);
    return;
  }
  if (command.startsWith('move-in:') && data.template) {
    const folderId = command.slice('move-in:'.length);
    await moveTemplateToFolder(data.template, folderId);
    return;
  }
  if (command === 'move-out' && data.template) {
    await moveTemplateToFolder(data.template, '');
    return;
  }

  if (command === 'new-folder') {
    await createScopeFolder(data.scopeLevel);
    return;
  }
  if (command === 'new-template') {
    openNewTemplateDialog(data);
    return;
  }
  if (command === 'rename-folder') {
    await renameCustomFolder(data);
    return;
  }
  if (command === 'delete-folder') {
    await deleteCustomFolder(data);
  }
}

watch(
  () => props.filterText,
  (val) => {
    treeRef.value?.filter((val ?? '').trim());
  },
);

watch(
  () => props.stationKind,
  () => {
    void loadTree();
  },
);

watch(
  () => [props.sidebarMode, props.documentGroupBy] as const,
  () => {
    void loadTree();
  },
);

watch(
  () =>
    [
      props.documents,
      props.historyDocuments,
      props.historyRootLabel,
      props.progressOutlineByDocId,
    ] as const,
  () => {
    rebuildTree();
    void nextTick(async () => {
      treeRef.value?.filter((props.filterText ?? '').trim());
      restoreExpandedState();
      await syncCurrentHighlight();
    });
  },
  { deep: true },
);

watch(
  () => props.currentDocumentId,
  () => {
    void syncCurrentHighlight();
  },
);

/** 关闭树右键菜单 */
function closeCtxMenu() {
  ctxMenu.value.visible = false;
  ctxMenu.value.node = null;
}

/** 把菜单夹进视口，避免贴边被裁 */
function clampCtxMenu() {
  const el = document.querySelector('.emr-template-tree__ctx') as HTMLElement | null;
  if (!el) return;
  const rect = el.getBoundingClientRect();
  const pad = 8;
  let x = ctxMenu.value.x;
  let y = ctxMenu.value.y;
  if (x + rect.width > window.innerWidth - pad) {
    x = Math.max(pad, window.innerWidth - rect.width - pad);
  }
  if (y + rect.height > window.innerHeight - pad) {
    y = Math.max(pad, window.innerHeight - rect.height - pad);
  }
  ctxMenu.value.x = x;
  ctxMenu.value.y = y;
}

/** 树节点右键：在鼠标处弹出操作菜单 */
function handleNodeContextmenu(event: Event, data: TreeNodeData) {
  const e = event as MouseEvent;
  e.preventDefault();
  e.stopPropagation();
  const node = data as EmrTemplateTreeNode;
  const actions = listContextActions(node);
  if (actions.length === 0) {
    closeCtxMenu();
    return;
  }
  ctxMenu.value = {
    visible: true,
    x: e.clientX,
    y: e.clientY,
    node,
  };
  void nextTick(() => clampCtxMenu());
}

/** 执行右键菜单项 */
async function handleCtxMenuAction(command: string) {
  const node = ctxMenu.value.node;
  const action = ctxMenuActions.value.find((row) => row.command === command);
  closeCtxMenu();
  if (!node || !action || action.disabled) return;
  await handleContextCommand(node, command);
}

/** 点击菜单外收起 */
function onDocPointerDown(ev: Event) {
  if (!ctxMenu.value.visible) return;
  const el = ev.target as HTMLElement | null;
  if (el?.closest?.('.emr-template-tree__ctx')) return;
  closeCtxMenu();
}

/** Esc 关闭右键菜单 */
function onDocKeydown(ev: KeyboardEvent) {
  if (ev.key === 'Escape') closeCtxMenu();
}

onMounted(() => {
  document.addEventListener('pointerdown', onDocPointerDown, true);
  document.addEventListener('keydown', onDocKeydown);
  loadTree();
});

onBeforeUnmount(() => {
  document.removeEventListener('pointerdown', onDocPointerDown, true);
  document.removeEventListener('keydown', onDocKeydown);
});

defineExpose({
  reload: loadTree,
});
</script>

<template>
  <div v-loading="loading" class="emr-template-tree min-h-[120px]">
    <div v-if="!loading && treeData.length === 0" class="text-text-sub py-8 text-center text-sm">
      <p v-if="sidebarMode === 'documentsOnly' && documentGroupBy === 'dept'">
        暂无其他就诊病历
      </p>
      <p v-else-if="sidebarMode === 'documentsOnly'">
        {{ viewOnly ? '暂无本次就诊病历' : '暂无本诊已写病历，可在右侧模板中新建' }}
      </p>
      <template v-else>
        <p>暂无文书类型或模板</p>
        <p v-if="stationKind === EMR_TEMPLATE_STATION_KIND.INPATIENT" class="mt-2 text-xs">
          请在「基础数据 → 病历模板」维护住院（IMP）文书类型与模板，或联系管理员配置全院模板
        </p>
      </template>
    </div>
    <ElTree
      v-else
      ref="treeRef"
      :data="treeData"
      :props="{ children: 'children', label: 'label' }"
      :expand-on-click-node="true"
      :indent="8"
      highlight-current
      node-key="nodeKey"
      :filter-node-method="filterNode"
      @node-click="handleNodeClick"
      @node-contextmenu="handleNodeContextmenu"
      @node-expand="persistExpandedState"
      @node-collapse="persistExpandedState"
    >
      <template #default="{ data, node }">
        <div
          class="emr-template-tree__node"
          :class="{
            'emr-template-tree__node--type':
              data.isDocumentType || data.isGroup,
            'emr-template-tree__node--file':
              (data.isDocument || data.isTemplate) && !data.isProgressEntry,
            'emr-template-tree__node--progress-entry': data.isProgressEntry,
          }"
        >
          <span
            v-if="data.isProgressEntry"
            class="emr-template-tree__vline"
            :class="{ 'emr-template-tree__vline--last': isLastTreeSibling(node) }"
            aria-hidden="true"
          />
          <ElIcon
            v-else
            class="emr-template-tree__icon"
            :class="{
              'emr-template-tree__icon--type':
                data.isDocumentType || data.isGroup,
              'emr-template-tree__icon--file':
                data.isTemplate || data.isDocument,
            }"
          >
            <FolderOpened
              v-if="(data.isDocumentType || data.isGroup) && node.expanded"
            />
            <Folder v-else-if="data.isDocumentType || data.isGroup" />
            <Tickets v-else />
          </ElIcon>
          <span class="emr-template-tree__label">
            {{
              data.isProgressEntry
                ? data.label
                : data.isDocument && data.document
                  ? formatDocumentCardSubline(data.document)
                  : data.label
            }}
          </span>
          <span
            v-if="data.isDocument && data.document && !data.isProgressEntry"
            class="emr-template-tree__time"
          >
            {{ formatDocumentCardTimeShort(data.document) }}
          </span>
        </div>
      </template>
    </ElTree>

    <ElDialog
      v-model="newTplDialogOpen"
      title="新建模板"
      width="480px"
      append-to-body
      destroy-on-close
      :close-on-click-modal="false"
    >
      <ElForm label-width="88px" class="emr-template-tree__new-tpl-form">
        <ElFormItem label="模板名称" required>
          <ElInput
            v-model="newTplName"
            maxlength="64"
            show-word-limit
            placeholder="请输入模板名称"
            clearable
          />
        </ElFormItem>
        <ElFormItem label="文书类型" required>
          <ElSelect v-model="newTplTypeCode" filterable placeholder="请选择文书类型">
            <ElOption
              v-for="opt in newTplTypeOptions()"
              :key="opt.code"
              :label="opt.name"
              :value="opt.code"
            />
          </ElSelect>
        </ElFormItem>
        <ElFormItem label="归属范围">
          <span class="emr-template-tree__new-tpl-scope">
            {{ newTplScope === 'DEPARTMENT' ? '科室模板' : '个人模板' }}
          </span>
        </ElFormItem>
      </ElForm>
      <template #footer>
        <ElButton @click="newTplDialogOpen = false">取消</ElButton>
        <ElButton type="primary" :loading="newTplSaving" @click="confirmNewTemplate">
          保存
        </ElButton>
      </template>
    </ElDialog>

    <ElDialog
      v-model="progressEntryDialogOpen"
      title="新增病程"
      width="480px"
      append-to-body
      destroy-on-close
      :close-on-click-modal="false"
    >
      <ElForm label-width="88px" class="emr-template-tree__new-tpl-form">
        <ElFormItem label="时间" required>
          <ElDatePicker
            v-model="progressEntryTime"
            type="datetime"
            placeholder="选择书写时间"
            format="YYYY-MM-DD HH:mm"
            value-format="YYYY-MM-DD HH:mm:ss"
            style="width: 100%"
          />
        </ElFormItem>
        <ElFormItem label="病程模板" required>
          <ElSelect
            v-model="progressEntryTemplateId"
            filterable
            placeholder="请选择对应病程模板"
            style="width: 100%"
            @change="handleProgressTemplatePick"
          >
            <ElOption
              v-for="tpl in progressTemplatesForDialog"
              :key="preserveApiIdForRequest(tpl.id) ?? tpl.name"
              :label="tpl.name"
              :value="preserveApiIdForRequest(tpl.id) ?? ''"
            />
          </ElSelect>
          <div class="emr-template-tree__phrases">
            <ElTag
              v-for="name in DEFAULT_PROGRESS_TITLES"
              :key="name"
              class="emr-template-tree__phrase"
              :type="isProgressTitlePhraseActive(name) ? 'primary' : undefined"
              :effect="isProgressTitlePhraseActive(name) ? 'dark' : 'plain'"
              @click="handleProgressTitleChange(name)"
            >
              {{ name }}
            </ElTag>
          </div>
        </ElFormItem>
      </ElForm>
      <template #footer>
        <ElButton @click="progressEntryDialogOpen = false">取消</ElButton>
        <ElButton type="primary" @click="confirmProgressEntryDialog">确定</ElButton>
      </template>
    </ElDialog>
  </div>

  <Teleport to="body">
    <ul
      v-show="ctxMenu.visible && ctxMenuActions.length > 0"
      class="emr-template-tree__ctx"
      :style="{ left: `${ctxMenu.x}px`, top: `${ctxMenu.y}px` }"
      @contextmenu.prevent
    >
      <li
        v-for="act in ctxMenuActions"
        :key="act.command"
        class="emr-template-tree__ctx-item"
        :class="{
          'emr-template-tree__ctx-item--danger': act.danger,
          'emr-template-tree__ctx-item--divided': act.divided,
          'emr-template-tree__ctx-item--disabled': act.disabled,
        }"
        @click="void handleCtxMenuAction(act.command)"
      >
        {{ act.label }}
      </li>
    </ul>
  </Teleport>
</template>

<style scoped lang="scss">
.emr-template-tree {
  /* 01-色彩 §4.4 / 08 分区线：#b0b5bf，禁止 EP 默认浅边 #dcdfe6 */
  --ds-control-border: #b0b5bf;

  :deep(.el-tree) {
    --el-tree-node-indent: 8px;
  }

  :deep(.el-tree-node__content) {
    height: auto;
    min-height: 28px;
    align-items: center;
    padding-top: 0;
    padding-bottom: 0;
  }

  /* 病程段叶子：收掉空白展开三角，竖线贴齐文书图标列 */
  :deep(
    .el-tree-node:has(> .el-tree-node__content .emr-template-tree__node--progress-entry)
      > .el-tree-node__content
      > .el-tree-node__expand-icon.is-leaf
  ) {
    width: 0;
    padding: 0;
    margin: 0;
    overflow: hidden;
    visibility: hidden;
  }

  :deep(
    .el-tree-node:has(> .el-tree-node__content .emr-template-tree__node--progress-entry)
      > .el-tree-node__content
  ) {
    align-items: stretch;
  }
}

.emr-template-tree__node {
  display: flex;
  flex: 1;
  min-width: 0;
  align-items: center;
  gap: 6px;
  padding-right: 4px;
}

.emr-template-tree__icon {
  flex-shrink: 0;
  font-size: 14px;
  color: var(--el-text-color-secondary);
}

.emr-template-tree__icon--type {
  color: var(--el-color-warning);
}

.emr-template-tree__icon--file {
  color: var(--el-color-primary);
}

.emr-template-tree__node--progress-entry {
  position: relative;
  align-self: stretch;
  min-height: 28px;
  /* 叶子比文书多一层缩进，但展开三角被收掉，补 16px 让竖线对准上级 Tickets 图标 */
  margin-left: 16px;
  padding-left: 16px;
  gap: 4px;
}

.emr-template-tree__vline {
  position: absolute;
  top: 0;
  bottom: 0;
  left: 0;
  width: 12px;
  pointer-events: none;
}

.emr-template-tree__vline::before,
.emr-template-tree__vline::after {
  content: '';
  position: absolute;
  background-color: var(--ds-control-border);
}

.emr-template-tree__vline::before {
  top: 0;
  bottom: 0;
  left: 4px;
  width: 1px;
}

.emr-template-tree__vline::after {
  top: 50%;
  left: 4px;
  width: 8px;
  height: 1px;
}

.emr-template-tree__vline--last::before {
  bottom: auto;
  height: 50%;
}

.emr-template-tree__label {
  display: block;
  flex: 1;
  min-width: 0;
  overflow: hidden;
  font-size: 13px;
  line-height: 1.4;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.emr-template-tree__node--type .emr-template-tree__label {
  font-weight: 500;
  color: var(--el-text-color-primary);
}

.emr-template-tree__node--file .emr-template-tree__label,
.emr-template-tree__node--progress-entry .emr-template-tree__label {
  color: var(--el-text-color-primary);
}

.emr-template-tree__time {
  flex-shrink: 0;
  font-size: 13px;
  line-height: 1.4;
  color: var(--el-text-color-regular);
}

.emr-template-tree__new-tpl-form {
  --ds-control-border: #b0b5bf;
}

.emr-template-tree__new-tpl-form :deep(.el-form-item) {
  margin-bottom: 14px;
}

.emr-template-tree__new-tpl-scope {
  font-size: 13px;
  color: var(--el-text-color-regular);
}

.emr-template-tree__phrases {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 8px;
}

.emr-template-tree__phrase {
  cursor: pointer;
  font-size: 13px;
}
</style>

<style lang="scss">
/* 右键菜单 Teleport 到 body，不能走 scoped */
.emr-template-tree__ctx {
  position: fixed;
  z-index: 5000;
  min-width: 160px;
  margin: 0;
  padding: 4px 0;
  list-style: none;
  background: var(--el-bg-color-overlay);
  border: 1px solid var(--el-border-color-light);
  border-radius: var(--el-border-radius-base);
  box-shadow: var(--el-box-shadow-light);
}

.emr-template-tree__ctx-item {
  padding: 8px 16px;
  font-size: 13px;
  line-height: 1.4;
  color: var(--el-text-color-primary);
  cursor: pointer;
  user-select: none;
  white-space: nowrap;
}

.emr-template-tree__ctx-item:hover {
  background: var(--el-fill-color-light);
}

.emr-template-tree__ctx-item--divided {
  margin-top: 4px;
  padding-top: 8px;
  border-top: 1px solid var(--el-border-color-lighter);
}

.emr-template-tree__ctx-item--danger {
  color: var(--el-color-danger);
}

.emr-template-tree__ctx-item--disabled {
  color: var(--el-text-color-placeholder);
  cursor: not-allowed;
}

.emr-template-tree__ctx-item--disabled:hover {
  background: transparent;
}
</style>
