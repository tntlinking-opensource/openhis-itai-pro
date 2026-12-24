<script setup lang="ts">
import type { EmrTemplateTreeNode } from './build-emr-template-tree';

import type { DocumentSummaryDto } from '#/api/emr/document';
import type { TemplateDto } from '#/api/emr/template';
import type { EmrTemplateStationKind } from '#/views/basic/emr-template/emr-template-scope.constants';

import { computed, ref, watch } from 'vue';
import { useRouter } from 'vue-router';

import { Tickets } from '@element-plus/icons-vue';
import { ElButton, ElIcon, ElInput, ElMessage } from 'element-plus';

import { getDocumentContentApi, getDocumentListApi } from '#/api/emr/document';
import {
  extractProgressNoteOutline,
  type ProgressNoteOutlineEntry,
  type ProgressNoteOutlineMap,
} from '#/emr-canvas/utils/progress-note-outline';
import { parsePagedRowsFromApiData } from '#/utils/api/unwrap-paged-response';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';
import { isProgressNoteDocument } from '#/views/basic/emr-template/emr-progress-note.constants';
import { EMR_TEMPLATE_STATION_KIND } from '#/views/basic/emr-template/emr-template-scope.constants';

import EmrTemplateTree from './emr-template-tree.vue';

defineOptions({
  name: 'HistoryTemplatePanel',
});

const props = withDefaults(defineProps<Props>(), {
  patientId: '',
  encounterId: '',
  currentDocumentId: '',
  openDocumentIds: () => [],
  viewOnly: false,
  encounterScoped: false,
  restrictHistoryToInpatient: false,
  canUpdateTemplateContent: false,
  catalogMode: 'documents',
});

const emit = defineEmits<{
  select: [item: EmrTemplateTreeNode];
  selectDocument: [row: DocumentSummaryDto];
  openDocumentInNewTab: [row: DocumentSummaryDto];
  deleteDocument: [row: DocumentSummaryDto];
  renameDocument: [row: DocumentSummaryDto];
  reuseDocument: [row: DocumentSummaryDto];
  renameTemplate: [tpl: TemplateDto];
  updateTemplateContent: [tpl: TemplateDto];
  deleteTemplate: [tpl: TemplateDto];
  saveAsTemplate: [row: DocumentSummaryDto];
  continueProgressNote: [
    payload: {
      template?: TemplateDto;
      sourceDocument?: DocumentSummaryDto;
      entryTitle: string;
      recordedAt: string;
    },
  ];
  locateProgressEntry: [payload: { document: DocumentSummaryDto; titleId: string }];
}>();

type SidebarTab = 'hist' | 'now';

type CatalogMode = 'documents' | 'templates';

interface Props {
  patientId?: string;
  encounterId?: string;
  /** 当前激活文书 ID，用于高亮 */
  currentDocumentId?: string;
  /** 已打开（含非激活）的文书 ID */
  openDocumentIds?: string[];
  /** 门诊 / 住院医生站场景，驱动模板可见范围 */
  stationKind?: EmrTemplateStationKind;
  /**
   * documents=左侧本诊/历史；templates=右侧模板树。
   * 两栏拆开，避免模板和本诊文书排成同一组页签。
   */
  catalogMode?: CatalogMode;
  /** 只读调阅：侧栏不展示可新建模板，仅打开已有病历 */
  viewOnly?: boolean;
  /**
   * 按就诊收窄：仅拉取本 encounter 文书，不拉患者跨就诊历史。
   * 病案「门诊/住院病例查询」打开编辑时使用（列表行锚点为就诊）。
   */
  encounterScoped?: boolean;
  /**
   * 仅护士站：侧栏文书按「住院病历」目录过滤。
   * 病案只读查阅勿开。
   */
  restrictHistoryToInpatient?: boolean;
  /** 当前编辑器是否可用来覆盖更新模板正文 */
  canUpdateTemplateContent?: boolean;
}

const router = useRouter();
const searchKeyword = ref('');
const historyLoading = ref(false);
/** 本诊病程文书的文内标题目录 */
const progressOutlineByDocId = ref<ProgressNoteOutlineMap>({});
/** 已写病历列表：医生站=本次+历史；就诊收窄=仅本 encounter */
const historyRows = ref<DocumentSummaryDto[]>([]);
const templateTreeRef = ref<InstanceType<typeof EmrTemplateTree> | null>(null);
/** 侧栏分段：本诊 / 历史（模板在右侧独立栏） */
const sidebarTab = ref<SidebarTab>('now');

/** 是否为右侧模板目录 */
const isTemplateCatalog = computed(() => props.catalogMode === 'templates');

/** 跨就诊历史：只读调阅 / 按就诊收窄时不展示 */
const showHistoryTab = computed(
  () => !isTemplateCatalog.value && !props.viewOnly && !props.encounterScoped,
);

/** 超过一个分段才画切换条 */
const showSidebarTabs = computed(() => showHistoryTab.value);

/** 侧栏根节点文案：就诊收窄时不用「历史」以免误解 */
const historyRootLabel = computed(() =>
  props.encounterScoped || props.viewOnly ? '本次就诊病历' : '历史病历',
);

/** 当前就诊文书 */
const currentEncounterDocs = computed(() => {
  const enc = preserveApiIdForRequest(props.encounterId) ?? '';
  if (!enc) return historyRows.value;
  return historyRows.value.filter((doc) => preserveApiIdForRequest(doc.encounterId) === enc);
});

/** 其他就诊文书 */
const crossEncounterDocs = computed(() => {
  const enc = preserveApiIdForRequest(props.encounterId) ?? '';
  if (!enc) return [];
  return historyRows.value.filter((doc) => {
    const docEnc = preserveApiIdForRequest(doc.encounterId) ?? '';
    return Boolean(docEnc && docEnc !== enc);
  });
});

/** 搜索框占位 */
const searchPlaceholder = computed(() => {
  if (isTemplateCatalog.value) return '搜索模板…';
  if (sidebarTab.value === 'hist') return '搜索历史病历…';
  return props.viewOnly || props.encounterScoped ? '搜索本次就诊病历…' : '搜索本诊病历…';
});

/** 树内容模式：左侧只挂文书，右侧只挂模板 */
const treeSidebarMode = computed(() =>
  isTemplateCatalog.value ? 'templatesOnly' : 'documentsOnly',
);

/** 本诊按文书类型；历史按科室 */
const treeDocumentGroupBy = computed(() => (sidebarTab.value === 'hist' ? 'dept' : 'type'));

/** 当前分段要展示的已写文书 */
const treeHistoryDocuments = computed(() => {
  if (isTemplateCatalog.value) return [];
  if (sidebarTab.value === 'hist') return crossEncounterDocs.value;
  return currentEncounterDocs.value;
});

/** 切到本诊分段 */
function selectNowTab() {
  sidebarTab.value = 'now';
}

/** 切到历史分段 */
function selectHistTab() {
  if (!showHistoryTab.value) return;
  sidebarTab.value = 'hist';
}

/** 住院医生站可写：侧栏提供病案首页跳转入口 */
const showCaseRecordHomepageEntry = computed(
  () =>
    !isTemplateCatalog.value &&
    props.stationKind === EMR_TEMPLATE_STATION_KIND.INPATIENT &&
    !props.viewOnly &&
    !!(props.encounterId ?? '').trim(),
);

/** 按 id 去重合并文书列表（保留先出现的项） */
function mergeDocumentsUnique(...lists: DocumentSummaryDto[][]): DocumentSummaryDto[] {
  const seen = new Set<string>();
  const out: DocumentSummaryDto[] = [];
  for (const list of lists) {
    for (const doc of list) {
      const id = preserveApiIdForRequest(doc.id) ?? '';
      if (id) {
        if (seen.has(id)) continue;
        seen.add(id);
      }
      out.push(doc);
    }
  }
  return out;
}

/**
 * 拉取侧栏已写文书。
 * 就诊收窄 / 只读调阅：仅当前 encounter；医生站可写：本次+关联+患者全量历史。
 */
async function fetchHistoryList() {
  const patientId = (props.patientId ?? '').trim();
  if (!patientId) {
    historyRows.value = [];
    progressOutlineByDocId.value = {};
    return;
  }
  const encounterId = (props.encounterId ?? '').trim();
  historyLoading.value = true;
  try {
    // 病案按就诊打开 / 护士站只读：禁止跨就诊患者史
    if (props.viewOnly || props.encounterScoped) {
      if (!encounterId) {
        historyRows.value = [];
        return;
      }
      const sessionResult = await getDocumentListApi({
        patientId,
        encounterId,
        includeLinkedEncounters: false,
        pageNo: 1,
        pageSize: 200,
      });
      historyRows.value =
        parsePagedRowsFromApiData<DocumentSummaryDto>(sessionResult).content ?? [];
      return;
    }

    const [sessionResult, allResult] = await Promise.allSettled([
      encounterId
        ? getDocumentListApi({
            patientId,
            encounterId,
            includeLinkedEncounters: true,
            pageNo: 1,
            pageSize: 200,
          })
        : Promise.resolve(null),
      getDocumentListApi({
        patientId,
        pageNo: 1,
        pageSize: 200,
      }),
    ]);

    const sessionData =
      sessionResult.status === 'fulfilled' && sessionResult.value
        ? (parsePagedRowsFromApiData<DocumentSummaryDto>(sessionResult.value).content ?? [])
        : [];
    const allData =
      allResult.status === 'fulfilled'
        ? (parsePagedRowsFromApiData<DocumentSummaryDto>(allResult.value).content ?? [])
        : [];

    // 全量优先；并入本次/关联文书，避免全量接口漏数时侧栏缺本次
    historyRows.value = mergeDocumentsUnique(allData, sessionData);
  } catch {
    historyRows.value = [];
  } finally {
    historyLoading.value = false;
  }
  await loadProgressOutlines();
}

/** 对本诊病程文书拉正文，抽出已盖章段和「标题+时间」手写段 */
async function loadProgressOutlines() {
  const enc = preserveApiIdForRequest(props.encounterId) ?? '';
  const docs = historyRows.value.filter((doc) => {
    if (!isProgressNoteDocument(doc)) return false;
    if (!enc) return true;
    return (preserveApiIdForRequest(doc.encounterId) ?? '') === enc;
  });
  const next: ProgressNoteOutlineMap = {};
  await Promise.all(
    docs.map(async (doc) => {
      const id = preserveApiIdForRequest(doc.id) ?? '';
      if (!id) return;
      try {
        const dto = await getDocumentContentApi({ documentId: id });
        next[id] = extractProgressNoteOutline(dto.content);
      } catch {
        next[id] = [];
      }
    }),
  );
  progressOutlineByDocId.value = next;
}

/** 追加段落后用直播目录覆盖侧栏，不必等保存 */
function setProgressOutline(documentId: string, entries: ProgressNoteOutlineEntry[]) {
  const id = preserveApiIdForRequest(documentId) ?? documentId.trim();
  if (!id) return;
  progressOutlineByDocId.value = {
    ...progressOutlineByDocId.value,
    [id]: entries,
  };
}

/** 刷新左侧模板树（存为模版后） */
function refreshTemplateTree() {
  void templateTreeRef.value?.reload?.();
}

/** 跳转当前就诊病案首页详情（无案号按 encounterId 打开） */
function handleOpenCaseRecordHomepage() {
  const encounterId = preserveApiIdForRequest(props.encounterId);
  if (!encounterId) {
    ElMessage.warning('缺少就诊主键，无法打开病案首页');
    return;
  }
  void router.push({
    name: 'MrmsCaseRecordHomepageDetail',
    query: { encounterId },
  });
}

watch(
  () => [props.patientId, props.encounterId, props.viewOnly, props.encounterScoped] as const,
  () => {
    if (!showHistoryTab.value && sidebarTab.value === 'hist') {
      sidebarTab.value = 'now';
    }
    if (isTemplateCatalog.value) return;
    void fetchHistoryList();
  },
  { immediate: true },
);

defineExpose({
  refreshHistory: fetchHistoryList,
  refreshTemplateTree,
  setProgressOutline,
});
</script>

<template>
  <div class="history-template-panel flex h-full flex-col border-l bg-white">
    <div
      class="history-template-panel__search flex h-[42px] flex-shrink-0 items-center border-b px-[10px]"
    >
      <ElInput
        v-model="searchKeyword"
        clearable
        class="history-template-panel__search-input"
        :placeholder="searchPlaceholder"
      />
    </div>

    <div
      v-if="showCaseRecordHomepageEntry"
      class="history-template-panel__homepage flex h-[36px] flex-shrink-0 items-center border-b px-[10px]"
    >
      <ElButton
        type="primary"
        link
        class="history-template-panel__homepage-btn"
        @click="handleOpenCaseRecordHomepage"
      >
        <ElIcon class="mr-1"><Tickets /></ElIcon>
        病案首页
      </ElButton>
    </div>

    <div
      v-if="isTemplateCatalog"
      class="history-template-panel__seg"
      aria-label="模板目录"
    >
      <span class="history-template-panel__seg-title">模板</span>
    </div>

    <div
      v-if="showSidebarTabs"
      class="history-template-panel__seg"
      role="tablist"
      aria-label="病历目录分段"
    >
      <button
        type="button"
        role="tab"
        class="history-template-panel__seg-btn"
        :class="{ 'is-on': sidebarTab === 'now' }"
        :aria-selected="sidebarTab === 'now'"
        @click="selectNowTab"
      >
        本诊
        <span class="history-template-panel__seg-n">{{ currentEncounterDocs.length }}</span>
      </button>
      <button
        v-if="showHistoryTab"
        type="button"
        role="tab"
        class="history-template-panel__seg-btn"
        :class="{ 'is-on': sidebarTab === 'hist' }"
        :aria-selected="sidebarTab === 'hist'"
        @click="selectHistTab"
      >
        历史
        <span class="history-template-panel__seg-n">{{ crossEncounterDocs.length }}</span>
      </button>
    </div>

    <div v-loading="historyLoading" class="min-h-0 flex-1 overflow-y-auto px-2 py-1">
      <div
        v-if="!isTemplateCatalog && !(patientId ?? '').trim()"
        class="history-template-panel__hint py-6 text-center text-sm"
      >
        {{
          viewOnly || encounterScoped
            ? '缺少患者主键，无法加载本次就诊病历'
            : '请先选择患者后再查看本诊病历'
        }}
      </div>
      <EmrTemplateTree
        v-else
        ref="templateTreeRef"
        :key="`${treeSidebarMode}-${treeDocumentGroupBy}`"
        :station-kind="stationKind"
        :filter-text="searchKeyword"
        :history-documents="treeHistoryDocuments"
        :history-root-label="historyRootLabel"
        :current-document-id="currentDocumentId"
        :open-document-ids="openDocumentIds"
        :current-encounter-id="encounterId"
        :view-only="viewOnly"
        :restrict-history-to-inpatient="restrictHistoryToInpatient"
        :can-update-template-content="canUpdateTemplateContent"
        :sidebar-mode="treeSidebarMode"
        :document-group-by="treeDocumentGroupBy"
        :progress-outline-by-doc-id="progressOutlineByDocId"
        @select="(item) => emit('select', item)"
        @select-document="(row) => emit('selectDocument', row)"
        @open-document-in-new-tab="(row) => emit('openDocumentInNewTab', row)"
        @delete-document="(row) => emit('deleteDocument', row)"
        @rename-document="(row) => emit('renameDocument', row)"
        @reuse-document="(row) => emit('reuseDocument', row)"
        @rename-template="(tpl) => emit('renameTemplate', tpl)"
        @update-template-content="(tpl) => emit('updateTemplateContent', tpl)"
        @delete-template="(tpl) => emit('deleteTemplate', tpl)"
        @save-as-template="(row) => emit('saveAsTemplate', row)"
        @continue-progress-note="(payload) => emit('continueProgressNote', payload)"
        @locate-progress-entry="(payload) => emit('locateProgressEntry', payload)"
      />
    </div>
  </div>
</template>

<style scoped>
.history-template-panel {
  --ds-control-border: #b0b5bf;
}

.history-template-panel__search {
  border-bottom-color: var(--ds-control-border);
}

.history-template-panel__search-input {
  width: 100%;
}

/* 样式基线 09：默认高度 + 控件边 #b0b5bf（禁 small） */
.history-template-panel__search-input :deep(.el-input__wrapper) {
  box-shadow: 0 0 0 1px var(--ds-control-border) inset !important;
}

.history-template-panel__search-input :deep(.el-input__wrapper:hover) {
  box-shadow: 0 0 0 1px var(--el-color-primary-light-5) inset !important;
}

.history-template-panel__search-input :deep(.el-input__wrapper.is-focus) {
  box-shadow: 0 0 0 1px var(--el-color-primary) inset !important;
}

.history-template-panel__hint {
  color: var(--el-text-color-secondary);
}

.history-template-panel__homepage-btn {
  padding: 0;
  font-size: 13px;
}

.history-template-panel__seg {
  display: flex;
  flex-shrink: 0;
  height: 36px;
  padding: 0 8px;
  border-bottom: 1px solid var(--ds-control-border);
}

.history-template-panel__seg-btn {
  flex: 1;
  height: 100%;
  padding: 0 4px;
  border: 0;
  border-bottom: 2px solid transparent;
  margin-bottom: -1px;
  background: transparent;
  color: var(--el-text-color-regular);
  font-size: 13px;
  font-weight: 400;
  line-height: 22px;
  cursor: pointer;
}

.history-template-panel__seg-btn:hover {
  color: var(--el-color-primary);
}

.history-template-panel__seg-btn.is-on {
  color: var(--el-color-primary);
  font-weight: 500;
  border-bottom-color: var(--el-color-primary);
}

.history-template-panel__seg-n {
  margin-left: 4px;
  font-weight: 400;
}

.history-template-panel__seg-title {
  display: flex;
  align-items: center;
  height: 100%;
  color: var(--el-color-primary);
  font-size: 13px;
  font-weight: 500;
  line-height: 22px;
}
</style>
