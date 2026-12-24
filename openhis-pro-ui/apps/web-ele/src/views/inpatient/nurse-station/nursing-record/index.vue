<script setup lang="ts">
/**
 * 产品默认：护理记录单（RECORD）。
 * 评估单 / 血糖等院点专属纸面由院点 override 整页或组件提供，不落本仓。
 */
import type { NurseStationModulePatient } from '../components/nurse-station-module-patient.types';
import type {
  NursingRecordPaperHeader,
  NursingRecordViewRow,
} from './components/nursing-record.types';

import { computed, nextTick, onMounted, ref, watch } from 'vue';

import { useUserStore } from '@zxplat/stores';
import { ElMessage } from 'element-plus';

import {
  httpDeleteNurseStationNursingRecord,
  httpListNurseStationNursingRecords,
  httpLoadNurseStationNursingRecordInit,
  httpSaveNurseStationNursingRecordsBatch,
} from '#/api/inpatient/nurse-station/inpatient-nurse-station-nursing-record.http';
import { httpLoadNurseStationSkinTestInit } from '#/api/inpatient/nurse-station/inpatient-nurse-station-skin-test.http';
import {
  DEFAULT_FORM_KEYBOARD_SELECTORS,
  FORM_KEYBOARD_GRID_NAV_KEYS,
  useFormKeyboardNavigation,
} from '#/hooks/use-form-keyboard-navigation';
import { useRequest } from '#/hooks/use-request';
import {
  preserveApiIdForRequest,
  resolveLoginPractitionerIdForRequest,
} from '#/utils/format/preserve-api-id';
import {
  resolveDefaultPractitionerIdForSelect,
  resolveLoginPractitionerLabelFromUserInfo,
} from '#/utils/inventory/inventory-workbench-list';

import NursingRecordPaperTable from '#/views/inpatient/nurse-station/nursing-record/components/nursing-record-paper-table.vue';
import { canDeleteNursingRecordRow } from '#/views/inpatient/nurse-station/nursing-record/components/nursing-record-row-state';
import {
  NURSING_RECORD_DOC_TYPE_OPTIONS,
  NURSING_RECORD_DOC_TYPE_SWITCH_ENABLED,
} from '#/views/inpatient/nurse-station/nursing-record/nursing-record-doc-type.config';
import { NURSING_RECORD_PAPER_USE_WEEK_SKELETON } from '#/views/inpatient/nurse-station/nursing-record/nursing-record-paper.config';
import { printNursingPaperElement } from '#/views/inpatient/nurse-station/nursing-record/services/nursing-record-browser-print';
import { resolvePaperTableFocusIndex } from './services/nursing-record-paper-keyboard';
import {
  applyBatchSavedRowsToViewRows,
  buildNarrativePaperRows,
  buildWeekSkeletonRows,
  countInclusiveDays,
  createEmptyNursingRecordRow,
  getNowDateTime,
  mapApiPaperHeaderToView,
  mapViewRowToBatchSaveItem,
  mergePaperNursingRecordRows,
  normalizeNursingRecordNurseSignatures,
  resolveCurrentWeekRange,
} from './services/map-nurse-station-nursing-record';

/** 纸质组件暴露的打印根节点。 */
interface NursingPaperPrintExpose {
  getPrintRoot: () => HTMLElement | null;
}

const DOC_KIND_RECORD = 'RECORD';

interface Props {
  patients?: NurseStationModulePatient[];
  /** 只读：禁止新增/保存/删除与字段编辑，医生站查看用 */
  readonly?: boolean;
  /**
   * 首选查询日起（yyyy-MM-dd）；病案首页等嵌入场景按入院日带入。
   * 与 preferredDateTo 同时有值时覆盖默认「本周」。
   */
  preferredDateFrom?: string;
  /** 首选查询日止（yyyy-MM-dd）；出院日或今日 */
  preferredDateTo?: string;
}

interface NurseSignatureOption {
  label: string;
  value: string;
}

defineOptions({
  name: 'InpatientNurseStationNursingRecordModule',
});

const props = withDefaults(defineProps<Props>(), {
  patients: () => [],
  readonly: false,
  preferredDateFrom: undefined,
  preferredDateTo: undefined,
});

const userStore = useUserStore();

const recordList = ref<NursingRecordViewRow[]>([]);
const paperHeaderInfo = ref<NursingRecordPaperHeader | null>(null);
const nurseOptions = ref<NurseSignatureOption[]>([]);
const consciousnessOptions = ref<NurseSignatureOption[]>([]);
const formAreaRef = ref<HTMLElement | null>(null);
const savingAll = ref(false);
const deletingRowId = ref('');
const pageInitialized = ref(false);

/**
 * 解析进入页默认单据类型；未开放切换时固定 RECORD。
 *
 * @returns 初始 docKind code
 */
function resolveInitialDocKind(): string {
  // 未开放切换的院点始终进入护理记录单
  if (!NURSING_RECORD_DOC_TYPE_SWITCH_ENABLED) {
    return DOC_KIND_RECORD;
  }
  const first = NURSING_RECORD_DOC_TYPE_OPTIONS[0]?.code;
  // 配置首项存在时作为进入默认；否则回落 RECORD
  if (first) {
    return first;
  }
  return DOC_KIND_RECORD;
}

/** 单据类型（院点开启下拉时可用；产品默认固定 RECORD） */
const selectedDocKind = ref(resolveInitialDocKind());

/** 解析嵌入场景首选日期区间；非法则回落本周 */
function resolveInitialQueryRange(): [string, string] {
  const from = (props.preferredDateFrom ?? '').trim().slice(0, 10);
  const to = (props.preferredDateTo ?? '').trim().slice(0, 10);
  if (from && to && from <= to) {
    return [from, to];
  }
  const weekRange = resolveCurrentWeekRange();
  return [weekRange.from, weekRange.to];
}

/** 查询区间（默认本周；病案嵌入可带入入院～出院/今日） */
const queryDateRange = ref<[string, string]>(resolveInitialQueryRange());
/** 当前纸面打印中 */
const printingPaper = ref(false);
const recordSheetRef = ref<NursingPaperPrintExpose | null>(null);

const listRequest = useRequest(httpListNurseStationNursingRecords, { manual: true });
const nurseInitRequest = useRequest(httpLoadNurseStationSkinTestInit, { manual: true });
const nursingRecordInitRequest = useRequest(httpLoadNurseStationNursingRecordInit, {
  manual: true,
});
const { handleFormKeydown } = useFormKeyboardNavigation(formAreaRef, {
  // 纸质内容列为 contenteditable 时纳入网格导航（院点 override 纸面可能用到）
  selectors: `${DEFAULT_FORM_KEYBOARD_SELECTORS},[contenteditable="true"]`,
  keys: FORM_KEYBOARD_GRID_NAV_KEYS,
  navigationMode: 'grid',
  gridTolerance: { row: 32, col: 48 },
  resolveFocusIndex: resolvePaperTableFocusIndex,
  shouldIgnoreEvent: (event, target) => {
    if (event.key !== 'Enter') {
      return false;
    }
    if (target.tagName === 'TEXTAREA') {
      return true;
    }
    return target.isContentEditable;
  },
});

/** 护理记录仅支持左侧单选患者 */
const canOperateRecord = computed(() => props.patients.length === 1);

/** 当前登录人姓名（仅取 label，兜底展示） */
const defaultNurseSignatureLabel = computed(() =>
  resolveLoginPractitionerLabelFromUserInfo(
    userStore.userInfo as null | Record<string, unknown> | undefined,
  ),
);

/** 护士签名下拉默认 value（医务人员 id） */
const defaultNurseSignatureValue = computed(() => {
  const fromOptions = resolveDefaultPractitionerIdForSelect(
    nurseOptions.value,
    userStore.userInfo as null | Record<string, unknown> | undefined,
  );
  if (fromOptions) {
    return fromOptions;
  }
  return (
    resolveLoginPractitionerIdForRequest(
      userStore.userInfo as null | Record<string, unknown> | undefined,
    ) || ''
  );
});

/** 当前选中就诊上下文 */
const selectedPatientContext = computed(() => {
  if (!canOperateRecord.value) {
    return null;
  }
  const patient = props.patients[0];
  if (!patient) {
    return null;
  }
  const encounterId = preserveApiIdForRequest(patient.id);
  const patientId = preserveApiIdForRequest(patient.patientId ?? patient.id);
  if (!encounterId || !patientId) {
    return null;
  }
  return { encounterId, patientId, patient };
});

/**
 * 纸质单展示顺序与 recordList 一致，编辑过程中不做实时重排。
 * 否则 focus 补默认时间/签名、填写病情观察后会触发排序，行内容看起来「串到下一行」。
 */
const paperRecords = computed(() => recordList.value);

/** 当前查询区间闭区间天数（骨架行数量依据） */
const queryDayCount = computed(() => {
  const [from, to] = queryDateRange.value;
  return countInclusiveDays(from, to);
});

/** 纸质单未保存条数 */
const paperUnsavedCount = computed(() => recordList.value.filter((row) => row.isDirty).length);

/** 加载护士签名与意识下拉 */
async function loadNurseSignatureOptions() {
  const [initRes, nursingInitRes] = await Promise.all([
    nurseInitRequest.run(),
    nursingRecordInitRequest.run(),
  ]);
  // 下拉 value 用医务人员 id，label 用姓名；保存时传 recorderId
  const mapped = (initRes.nurseOptions ?? [])
    .map((opt) => {
      const value = preserveApiIdForRequest(opt.value);
      const label = (opt.label ?? '').trim() || value || '';
      return value ? { label, value } : null;
    })
    .filter((opt): opt is NurseSignatureOption => opt !== null);

  const loginId = resolveLoginPractitionerIdForRequest(
    userStore.userInfo as null | Record<string, unknown> | undefined,
  );
  const loginLabel = defaultNurseSignatureLabel.value;
  if (loginId && !mapped.some((opt) => opt.value === loginId)) {
    mapped.unshift({ label: loginLabel || loginId, value: loginId });
  }
  nurseOptions.value = mapped;

  // 意识：纸质单落库存展示文案（与吸氧方式等自由文本列同构）
  consciousnessOptions.value = (nursingInitRes.consciousnessOptions ?? [])
    .map((opt) => {
      const label = `${opt.label ?? opt.value ?? ''}`.trim();
      return label ? { label, value: label } : null;
    })
    .filter((opt): opt is NurseSignatureOption => opt !== null);
}

/** 加载查询区间内护理记录 */
async function loadNursingRecords() {
  const context = selectedPatientContext.value;
  // 未选患者时清空单据态，避免串患者
  if (!context) {
    recordList.value = [];
    paperHeaderInfo.value = null;
    return;
  }

  // 首次进入页时拉取护士签名与术语下拉
  if (!pageInitialized.value) {
    await loadNurseSignatureOptions();
    pageInitialized.value = true;
  }

  const [recordedAtFrom, recordedAtTo] = queryDateRange.value;
  const response = await listRequest.run({
    encounterId: context.encounterId,
    patientId: context.patientId,
    recordedAtFrom,
    recordedAtTo,
    sortAsc: true,
    docKind: selectedDocKind.value || DOC_KIND_RECORD,
  });

  paperHeaderInfo.value = mapApiPaperHeaderToView(response.paperHeader);

  // 周骨架院：预置行合并；叙事院：已存行 + 空白垫行
  if (NURSING_RECORD_PAPER_USE_WEEK_SKELETON) {
    const skeletonRows = buildWeekSkeletonRows(queryDayCount.value);
    recordList.value = mergePaperNursingRecordRows(skeletonRows, response.rows ?? []);
  } else {
    recordList.value = buildNarrativePaperRows(response.rows ?? []);
  }
  // 回显姓名对齐为下拉医务人员 id，便于签名可改选并回写
  normalizeNursingRecordNurseSignatures(recordList.value, nurseOptions.value);
}

/**
 * 单据类型切换：带 docKind 重查（产品默认无下拉；院点 override 页可扩展）。
 *
 * @param value 下拉选中的 docKind
 */
function handleDocKindChange(value: string) {
  // 清空下拉时回落护理记录单，避免无 docKind 请求
  if (value) {
    selectedDocKind.value = value;
  } else {
    selectedDocKind.value = DOC_KIND_RECORD;
  }
  void loadNursingRecords();
}

/** 查询区间变更后重新加载 */
function handleQueryDateRangeChange(value: [string, string] | null) {
  if (!value?.[0] || !value[1]) {
    const weekRange = resolveCurrentWeekRange();
    queryDateRange.value = [weekRange.from, weekRange.to];
  }
  void loadNursingRecords();
}

/** 快捷切回本周并查询 */
function handleQueryCurrentWeek() {
  const weekRange = resolveCurrentWeekRange();
  queryDateRange.value = [weekRange.from, weekRange.to];
  void loadNursingRecords();
}

/** 纸质单新增额外时点行：带入当前时间与登录人签名 */
function handlePaperAddRow() {
  if (props.readonly) {
    return;
  }
  const now = getNowDateTime();
  const nurseSignature = defaultNurseSignatureValue.value || nurseOptions.value[0]?.value || '';
  recordList.value.push({
    ...createEmptyNursingRecordRow({
      recordDate: now.date,
      recordTime: now.time,
      nurseSignature,
    }),
    rowType: 'extra',
    isDirty: true,
  });
}

/** 纸质单批量保存全部未保存行 */
async function handlePaperSaveAll() {
  if (props.readonly) {
    return;
  }
  const context = selectedPatientContext.value;
  if (!context) {
    ElMessage.warning('请先选择患者');
    return;
  }

  const dirtyItems = recordList.value
    .map((row) => {
      const item = mapViewRowToBatchSaveItem(row);
      if (!item) {
        return null;
      }
      return { ...item, docKind: DOC_KIND_RECORD };
    })
    .filter((item): item is NonNullable<typeof item> => item !== null);

  if (dirtyItems.length === 0) {
    ElMessage.info('没有需要保存的变更');
    return;
  }

  savingAll.value = true;
  try {
    const response = await httpSaveNurseStationNursingRecordsBatch({
      encounterId: context.encounterId,
      patientId: context.patientId,
      records: dirtyItems,
    });
    recordList.value = applyBatchSavedRowsToViewRows(recordList.value, response.rows ?? []);
    normalizeNursingRecordNurseSignatures(recordList.value, nurseOptions.value);
    ElMessage.success(`已保存 ${response.savedCount ?? dirtyItems.length} 条护理记录`);
  } finally {
    savingAll.value = false;
  }
}

/** 删除护理记录行：已落库调删除接口；骨架槽清空留白，额外行直接移除 */
async function handlePaperDeleteRow(id: string) {
  if (props.readonly) {
    return;
  }
  const context = selectedPatientContext.value;
  const index = recordList.value.findIndex((item) => item.id === id);
  const target = index >= 0 ? recordList.value[index] : undefined;
  if (!target || !canDeleteNursingRecordRow(target)) {
    ElMessage.warning('空白行不可删除');
    return;
  }

  const vitalSignId = `${target.vitalSignId ?? ''}`.trim();
  if (vitalSignId) {
    if (!context) {
      ElMessage.warning('请先选择患者');
      return;
    }
    deletingRowId.value = id;
    try {
      await httpDeleteNurseStationNursingRecord({
        vitalSignId,
        encounterId: context.encounterId,
        patientId: context.patientId,
      });
    } finally {
      deletingRowId.value = '';
    }
  }

  // 额外行整行移除；骨架槽只清内容，避免纸质单预置行被抽掉
  if (target.rowType === 'extra') {
    recordList.value = recordList.value.filter((item) => item.id !== id);
    if (recordList.value.length === 0) {
      recordList.value = buildWeekSkeletonRows(queryDayCount.value);
    }
  } else {
    const next = recordList.value.slice();
    next[index] = {
      ...createEmptyNursingRecordRow(),
      rowType: 'skeleton',
      isDirty: false,
    };
    recordList.value = next;
  }
  ElMessage.success('已删除记录');
}

/** 纸质单字段变更时标记未保存 */
function handlePaperMarkDirty(id: string) {
  if (props.readonly) {
    return;
  }
  const target = recordList.value.find((item) => item.id === id);
  if (!target) {
    return;
  }
  target.isDirty = true;
}

/** 刷新：按当前查询区间重新拉取护理记录 */
async function handlePaperRefresh() {
  await loadNursingRecords();
}

/** 打印当前护理记录单纸面。 */
async function handlePrintCurrentPaper() {
  if (!canOperateRecord.value || props.patients.length !== 1) {
    ElMessage.warning('请先从左侧选择一位患者');
    return;
  }
  if (printingPaper.value) {
    return;
  }
  printingPaper.value = true;
  try {
    await nextTick();
    const root = recordSheetRef.value?.getPrintRoot?.() ?? null;
    if (!root) {
      ElMessage.warning('护理记录单纸面未就绪');
      return;
    }
    await printNursingPaperElement(root);
  } catch (error) {
    const message = error instanceof Error ? error.message : '打印失败';
    ElMessage.error(message);
  } finally {
    printingPaper.value = false;
  }
}

/** 在护理记录编辑区统一处理键盘导航 */
function handleRecordAreaKeydown(event: KeyboardEvent) {
  handleFormKeydown(event);
}

onMounted(() => {
  void loadNursingRecords();
});

/** 仅在就诊切换时重载；切换患者时默认回到护理记录单 */
watch(
  () => selectedPatientContext.value?.encounterId,
  () => {
    if (NURSING_RECORD_DOC_TYPE_SWITCH_ENABLED) {
      selectedDocKind.value = DOC_KIND_RECORD;
    }
    void loadNursingRecords();
  },
);

/** 病案嵌入：父级带入首选日期后同步区间并重查 */
watch(
  () => [props.preferredDateFrom, props.preferredDateTo] as const,
  ([fromRaw, toRaw]) => {
    const from = (fromRaw ?? '').trim().slice(0, 10);
    const to = (toRaw ?? '').trim().slice(0, 10);
    if (!from || !to || from > to) {
      return;
    }
    const [curFrom, curTo] = queryDateRange.value;
    if (curFrom === from && curTo === to) {
      return;
    }
    queryDateRange.value = [from, to];
    void loadNursingRecords();
  },
);
</script>

<template>
  <div class="nursing-record-page">
    <ElEmpty v-if="!canOperateRecord" description="请先从左侧选择一位患者" />

    <div
      v-else
      ref="formAreaRef"
      v-loading="
        listRequest.loading.value ||
        nurseInitRequest.loading.value ||
        nursingRecordInitRequest.loading.value
      "
      class="record-content"
      @keydown.capture="handleRecordAreaKeydown"
    >
      <NursingRecordPaperTable
        ref="recordSheetRef"
        :paper-header="paperHeaderInfo"
        :rows="paperRecords"
        :nurse-options="nurseOptions"
        :consciousness-options="consciousnessOptions"
        :default-nurse-signature-label="defaultNurseSignatureValue"
        :saving-all="savingAll"
        :unsaved-count="paperUnsavedCount"
        :readonly="readonly"
        @add-row="handlePaperAddRow"
        @delete-row="handlePaperDeleteRow"
        @mark-dirty="handlePaperMarkDirty"
        @refresh="handlePaperRefresh"
        @save-all="handlePaperSaveAll"
      >
        <template #toolbar-main>
          <ElSelect
            v-if="NURSING_RECORD_DOC_TYPE_SWITCH_ENABLED"
            :model-value="selectedDocKind"
            class="nursing-record-doc-kind"
            @update:model-value="handleDocKindChange"
          >
            <ElOption
              v-for="opt in NURSING_RECORD_DOC_TYPE_OPTIONS"
              :key="opt.code"
              :label="opt.label"
              :value="opt.code"
            />
          </ElSelect>
          <ElDatePicker
            v-model="queryDateRange"
            type="daterange"
            unlink-panels
            value-format="YYYY-MM-DD"
            format="YYYY-MM-DD"
            start-placeholder="开始日期"
            end-placeholder="结束日期"
            :clearable="false"
            class="nursing-record-date-range"
            @change="handleQueryDateRangeChange"
          />
          <ElButton plain @click="handleQueryCurrentWeek">本周</ElButton>
        </template>
        <template #toolbar-extra>
          <ElButton plain :loading="printingPaper" @click="handlePrintCurrentPaper">
            打印
          </ElButton>
        </template>
      </NursingRecordPaperTable>
    </div>
  </div>
</template>

<style scoped>
.nursing-record-page {
  display: flex;
  height: 100%;
  flex: 1;
  flex-direction: column;
  gap: 6px;
  min-width: 0;
  min-height: 0;
  overflow: hidden;
  background: #f3f5f8;
}
.record-content {
  display: flex;
  flex: 1;
  flex-direction: column;
  gap: 6px;
  min-width: 0;
  min-height: 0;
}

.nursing-record-date-range {
  width: 260px;
}

.nursing-record-doc-kind {
  width: 150px;
  min-width: 150px;
}
</style>
