<!--
  科室/医生工作量：先进「各科室工作量」（对齐费用明细按科室：结算人次+售价/进价），
  再点科室进入该科医生卡片；卡片点进明细弹窗。
-->
<script setup lang="ts">
import type {
  EncounterScope,
  LoadPractitionerWorkloadPageInitRequest,
  PractitionerWorkloadDepartmentSettlementRowDto,
  PractitionerWorkloadFinTypeRowDto,
  PractitionerWorkloadQueryFilter,
  PractitionerWorkloadRegistrationRowDto,
  PractitionerWorkloadSummaryTotalsDto,
} from '#/api/report/practitioner-workload';
import type { ApiOptionItem } from '#/types/api-response';

import { computed, onMounted, reactive, ref, watch } from 'vue';

import dayjs from 'dayjs';
import { ArrowLeft, Search } from '@element-plus/icons-vue';
import {
  ElButton,
  ElDatePicker,
  ElEmpty,
  ElFormItem,
  ElMessage,
  ElOption,
  ElRadioButton,
  ElRadioGroup,
  ElSelect,
} from 'element-plus';

import {
  ENCOUNTER_SCOPE_INPATIENT,
  ENCOUNTER_SCOPE_OUTPATIENT,
  listPractitionerWorkloadDoctorCardsApi,
  loadPractitionerWorkloadPageInitApi,
  queryPractitionerWorkloadSummaryApi,
} from '#/api/report/practitioner-workload';
import { useRequest } from '#/hooks/use-request';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';
import { optionDtosToSelectItems } from '#/views/report/shared/report-format';
import { buildReportDateRangeShortcuts } from '#/views/report/shared/report-date-range-shortcuts';
import {
  REPORT_QUERY_CONTROL,
  REPORT_QUERY_CONTROL_DATERANGE,
  ReportQueryBar,
  sumReportPurchaseCornerFromRows,
} from '#/views/report/shared';

import PractitionerWorkloadDepartmentCard from './practitioner-workload-department-card.vue';
import PractitionerWorkloadDoctorCard from './practitioner-workload-doctor-card.vue';
import PractitionerWorkloadDoctorDetailDialog from './practitioner-workload-doctor-detail-dialog.vue';
import PractitionerWorkloadTotalsBar from './practitioner-workload-totals-bar.vue';

defineOptions({ name: 'PractitionerWorkloadPanel' });

interface Props {
  /** 嵌入首页时压缩外边距。 */
  embedded?: boolean;
}

interface QueryState {
  encounterScope: EncounterScope;
  dateFrom: string;
  dateTo: string;
  /** 开立科室多选；空数组=各科室总览。 */
  organizationIds: string[];
}

interface DoctorWorkloadCardView {
  finTypeRows: PractitionerWorkloadFinTypeRowDto[];
  practitionerId: string;
  practitionerName: string;
  registrationRows: PractitionerWorkloadRegistrationRowDto[];
  summaryTotals: PractitionerWorkloadSummaryTotalsDto;
}

const props = withDefaults(defineProps<Props>(), {
  embedded: false,
});

const encounterScopeOptions = ref<ApiOptionItem[]>([]);
const organizationOptions = ref<ApiOptionItem[]>([]);
const practitionerOptions = ref<ApiOptionItem[]>([]);
const doctorCards = ref<DoctorWorkloadCardView[]>([]);
const summaryTotals = ref<PractitionerWorkloadSummaryTotalsDto>({});
/** 各开立科室汇总（人次+售价/优惠/实收/进价；对齐费用明细按科室）。 */
const departmentSettlementRows = ref<PractitionerWorkloadDepartmentSettlementRowDto[]>([]);
const discountFeatureEnabled = ref(false);

/** 仅门诊展示优惠/实收；住院无行级折让不加优惠列。 */
const showOutpatientDiscount = computed(
  () =>
    discountFeatureEnabled.value &&
    queryParams.encounterScope === ENCOUNTER_SCOPE_OUTPATIENT,
);
const cardsLoading = ref(false);
const detailDialogVisible = ref(false);
const selectedDoctor = ref<DoctorWorkloadCardView | null>(null);
/** 钻取科室时展示名（回退/标题用）。 */
const drilledDepartmentName = ref('');

const queryParams = reactive<QueryState>({
  encounterScope: ENCOUNTER_SCOPE_OUTPATIENT,
  dateFrom: '',
  dateTo: '',
  organizationIds: [],
});

/** 是否已应用过后端返回的默认就诊范围（仅首次初始化）。 */
const hasAppliedInitialScope = ref(false);

/** 是否已写入默认统计日期（仅首次；切换科室/范围不覆盖用户已选窗）。 */
const hasAppliedInitialDates = ref(false);

/** 挂载初始化中：跳过科室/范围 watch，避免与 onMounted 竞态双发。 */
const isInitializing = ref(true);

/** 程序化改科室时跳过 watch，避免与 drill/back 双发查询。 */
const suppressOrgWatch = ref(false);

/** 查询序号：切换科室/日期时丢弃过期汇总与卡片。 */
let querySeq = 0;

/**
 * 页面默认统计窗：近一个月（今日往前 1 自然月～今日）。
 * 查询时间完全以前端传参为准，不依赖后端 init 日期占位。
 */
function buildDefaultDateWindow(): { dateFrom: string; dateTo: string } {
  const today = dayjs();
  return {
    dateFrom: today.subtract(1, 'month').format('YYYY-MM-DD'),
    dateTo: today.format('YYYY-MM-DD'),
  };
}

const { run: runInit, loading: initLoading } = useRequest(loadPractitionerWorkloadPageInitApi, {
  manual: true,
  onSuccess: (data) => {
    encounterScopeOptions.value = optionDtosToSelectItems(data?.encounterScopeOptions);
    organizationOptions.value = optionDtosToSelectItems(data?.organizationOptions);
    practitionerOptions.value = optionDtosToSelectItems(data?.practitionerOptions);
    if (!hasAppliedInitialScope.value) {
      queryParams.encounterScope =
        (data?.defaultEncounterScope as EncounterScope) ?? ENCOUNTER_SCOPE_OUTPATIENT;
      hasAppliedInitialScope.value = true;
    }
    // 仅首次写入近一个月；切科室/门诊住院不覆盖用户已选窗
    if (!hasAppliedInitialDates.value) {
      const window = buildDefaultDateWindow();
      queryParams.dateFrom = window.dateFrom;
      queryParams.dateTo = window.dateTo;
      hasAppliedInitialDates.value = true;
    }
    discountFeatureEnabled.value = Boolean(data?.discountFeatureEnabled);
  },
});

const { run: runOverallSummary, loading: summaryLoading } = useRequest(
  queryPractitionerWorkloadSummaryApi,
  {
    manual: true,
  },
);

defineExpose({
  summaryTotals,
});

/** 未选具体科室 = 各科室总览（不拉医生卡片）。 */
const isDepartmentOverview = computed(() => queryParams.organizationIds.length === 0);

const doctorCountLabel = computed(() => {
  // 总览层不展示医生人数（未拉卡片）
  if (isDepartmentOverview.value) {
    return 0;
  }
  return doctorCards.value.length;
});

const isListLoading = computed(
  () => initLoading.value || summaryLoading.value || cardsLoading.value,
);

const dateRangeShortcuts = buildReportDateRangeShortcuts();

const dateRange = computed<[string, string] | undefined>({
  get() {
    if (!queryParams.dateFrom || !queryParams.dateTo) {
      return undefined;
    }
    return [queryParams.dateFrom, queryParams.dateTo];
  },
  set(value) {
    queryParams.dateFrom = value?.[0] ?? '';
    queryParams.dateTo = value?.[1] ?? '';
  },
});

/**
 * 将 UI 多选开立科室转为查询体：空=总览不传；单选时附带 legacy 单字段。
 */
function buildOrganizationFilterPayload(): Pick<
  PractitionerWorkloadQueryFilter,
  'organizationId' | 'organizationIds' | 'requestingOrgId' | 'requestingOrgIds'
> {
  const ids = queryParams.organizationIds
    .map((id) => preserveApiIdForRequest(id))
    .filter((id): id is string => !!id);
  if (ids.length === 0) {
    return {};
  }
  const payload: Pick<
    PractitionerWorkloadQueryFilter,
    'organizationId' | 'organizationIds' | 'requestingOrgId' | 'requestingOrgIds'
  > = {
    requestingOrgIds: ids,
    organizationIds: ids,
  };
  if (ids.length === 1) {
    payload.requestingOrgId = ids[0];
    payload.organizationId = ids[0];
  }
  return payload;
}

const baseQueryFilter = computed<PractitionerWorkloadQueryFilter>(() => ({
  encounterScope: queryParams.encounterScope,
  dateFrom: queryParams.dateFrom,
  dateTo: queryParams.dateTo,
  ...buildOrganizationFilterPayload(),
}));

/** 组装查询筛选（不含医生）。 */
function buildQueryFilter(): PractitionerWorkloadQueryFilter {
  return { ...baseQueryFilter.value };
}

/**
 * 同步钻取标题：单科室用名称，多选用「已选 N 个科室」或顿号拼接（最多 3 个）。
 */
function syncDrilledDepartmentName() {
  const ids = queryParams.organizationIds;
  if (ids.length === 0) {
    drilledDepartmentName.value = '';
    return;
  }
  if (ids.length === 1) {
    const id = String(ids[0]);
    const matched = organizationOptions.value.find((opt) => String(opt.value) === id);
    drilledDepartmentName.value = matched?.label || id;
    return;
  }
  const labels = ids
    .map((id) => {
      const matched = organizationOptions.value.find((opt) => String(opt.value) === String(id));
      return matched?.label || String(id);
    })
    .filter((label) => label.length > 0);
  drilledDepartmentName.value =
    labels.length > 0 && labels.length <= 3 ? labels.join('、') : `已选${ids.length}个科室`;
}

/**
 * 解析科室行可钻取的开立科室 id（UNKNOWN/空不可点进）。
 *
 * @param row 科室汇总行
 */
function resolveDepartmentDrillOrgId(
  row: PractitionerWorkloadDepartmentSettlementRowDto,
): string | undefined {
  const raw = row.organizationId;
  if (raw === undefined || raw === null || raw === '') {
    return undefined;
  }
  const id = preserveApiIdForRequest(raw);
  if (!id) {
    return undefined;
  }
  return id;
}

/** 一次批量拉卡片合计；fin_type/号源留给弹窗懒加载 IF-02。 */
async function loadDoctorCards(filter: PractitionerWorkloadQueryFilter, seq: number) {
  const doctors = practitionerOptions.value;
  cardsLoading.value = true;
  try {
    // 医生主键须原样 string 提交，禁止 Number 精度丢失；空下拉仍请求以便后端补开单医生
    const practitionerIds = doctors.map((doctor) => preserveApiIdForRequest(doctor.value));
    const data = await listPractitionerWorkloadDoctorCardsApi({
      ...filter,
      practitionerIds: practitionerIds.filter((id): id is string => !!id),
    });
    // 过期查询：切换科室后旧卡片不得覆盖新结果
    if (seq !== querySeq) {
      return;
    }
    // 后端按开单/接诊并集回卡并带姓名；下拉仅作姓名回落
    const nameById = new Map(doctors.map((doctor) => [String(doctor.value), doctor.label]));
    const cards: DoctorWorkloadCardView[] = (data?.cards ?? []).map((card) => {
      const practitionerId = String(card.practitionerId ?? '');
      return {
        practitionerId,
        practitionerName: card.practitionerName || nameById.get(practitionerId) || practitionerId,
        summaryTotals: card.summaryTotals ?? {},
        finTypeRows: [],
        registrationRows: [],
      };
    });
    // 开单金额高的医生排前，便于快速浏览
    doctorCards.value = cards.sort((left, right) => {
      const leftAmount = Number(left.summaryTotals.saleAmountTotal ?? 0);
      const rightAmount = Number(right.summaryTotals.saleAmountTotal ?? 0);
      if (rightAmount !== leftAmount) {
        return rightAmount - leftAmount;
      }
      return left.practitionerName.localeCompare(right.practitionerName, 'zh-CN');
    });
  } finally {
    if (seq === querySeq) {
      cardsLoading.value = false;
    }
  }
}

/**
 * 组装 init 请求的科室参数（与查询体口径一致）。
 */
function buildInitOrganizationPayload(): LoadPractitionerWorkloadPageInitRequest {
  const ids = queryParams.organizationIds
    .map((id) => preserveApiIdForRequest(id))
    .filter((id): id is string => !!id);
  const body: LoadPractitionerWorkloadPageInitRequest = {
    encounterScope: queryParams.encounterScope,
  };
  if (ids.length > 0) {
    body.organizationIds = ids;
    body.requestingOrgIds = ids;
    if (ids.length === 1) {
      body.organizationId = ids[0];
      body.requestingOrgId = ids[0];
    }
  }
  return body;
}

/** 重新加载科室/医生下拉（切换门诊住院时清空已选科室）。 */
async function reloadInitOptions(clearOrganization = false) {
  if (clearOrganization) {
    queryParams.organizationIds = [];
    drilledDepartmentName.value = '';
  }
  await runInit(buildInitOrganizationPayload());
}

/**
 * 开立科室多选变更：刷新级联下拉并查询。
 *
 * @param value 多选值
 */
async function handleOrganizationChange(value?: string | string[]) {
  if (suppressOrgWatch.value) {
    return;
  }
  queryParams.organizationIds = Array.isArray(value) ? value : value ? [value] : [];
  syncDrilledDepartmentName();
  await reloadInitOptions(false);
  await handleQuery();
}

/** 判断整体合计是否存在有效数据。 */
function hasOverallWorkloadData(totals: PractitionerWorkloadSummaryTotalsDto) {
  return (
    Number(totals.encounterCountTotal ?? 0) !== 0 ||
    Number(totals.prescriptionCountTotal ?? 0) !== 0 ||
    Number(totals.activityItemCountTotal ?? 0) !== 0 ||
    Number(totals.saleAmountTotal ?? 0) !== 0 ||
    Number(totals.registrationNetCountTotal ?? 0) !== 0 ||
    Number(totals.settlementPersonTimesTotal ?? 0) !== 0
  );
}

/**
 * 应用 IF-02 汇总响应：页脚 + 科室表；进价角 Type B。
 *
 * <p>总览可见行为科室卡片时，进价角=科室行 purchaseAmount 加总（与卡片一致）；
 * 否则回落 fin_type 行 purchaseAmount（字段名禁止误用 purchaseAmountTotal）。</p>
 *
 * @param summaryData IF-02 响应
 */
function applySummaryResponse(
  summaryData: Awaited<ReturnType<typeof queryPractitionerWorkloadSummaryApi>> | undefined,
) {
  summaryTotals.value = summaryData?.summaryTotals ?? {};
  departmentSettlementRows.value = summaryData?.departmentSettlementRows ?? [];
  const departmentRows = summaryData?.departmentSettlementRows ?? [];
  let purchaseFromRows = '';
  // 总览：页脚进价与可见科室卡片同管线
  if (isDepartmentOverview.value && departmentRows.length > 0) {
    purchaseFromRows = sumReportPurchaseCornerFromRows(
      departmentRows as Array<Record<string, unknown>>,
      'purchaseAmount',
    );
  } else {
    // 钻取/无科室行：仍按 fin_type 行进价加总（字段=purchaseAmount）
    purchaseFromRows = sumReportPurchaseCornerFromRows(
      (summaryData?.finTypeRows ?? []) as Array<Record<string, unknown>>,
      'purchaseAmount',
    );
  }
  if (purchaseFromRows !== '') {
    summaryTotals.value = {
      ...summaryTotals.value,
      purchaseAmountTotal: purchaseFromRows,
    };
  }
}

/** 查询：总览只拉科室汇总；钻取科室再拉医生卡片。 */
async function handleQuery() {
  if (!queryParams.dateFrom || !queryParams.dateTo) {
    ElMessage.warning('请选择统计日期');
    return;
  }
  const seq = ++querySeq;
  const filter = buildQueryFilter();
  doctorCards.value = [];
  // 总览：科室表来自 IF-02；钻取后科室表可空（当前已收窄单科）
  if (isDepartmentOverview.value) {
    departmentSettlementRows.value = [];
  }
  const summaryData = await runOverallSummary(filter);
  // 过期汇总：勿用「全部」结果覆盖当前科室筛选
  if (seq !== querySeq) {
    return;
  }
  applySummaryResponse(summaryData);
  // 总览层：只看各科室，禁止拉全院医生卡片（性能）
  if (isDepartmentOverview.value) {
    return;
  }
  if (!hasOverallWorkloadData(summaryTotals.value)) {
    doctorCards.value = [];
    return;
  }
  await loadDoctorCards(filter, seq);
}

/**
 * 从科室总览点进某科医生工作量。
 *
 * @param row 科室汇总行
 */
async function openDepartmentDoctors(row: PractitionerWorkloadDepartmentSettlementRowDto) {
  const orgId = resolveDepartmentDrillOrgId(row);
  // 无开立科室 id（未指定科室）不可钻取
  if (!orgId) {
    ElMessage.warning('该行无开立科室，无法查看医生工作量');
    return;
  }
  drilledDepartmentName.value = row.organizationName || orgId;
  suppressOrgWatch.value = true;
  queryParams.organizationIds = [orgId];
  try {
    await reloadInitOptions(false);
    await handleQuery();
  } finally {
    suppressOrgWatch.value = false;
  }
}

/** 返回各科室总览。 */
async function backToDepartmentOverview() {
  drilledDepartmentName.value = '';
  suppressOrgWatch.value = true;
  queryParams.organizationIds = [];
  try {
    await reloadInitOptions(false);
    await handleQuery();
  } finally {
    suppressOrgWatch.value = false;
  }
}

/** 打开指定医生明细弹窗。 */
function openDoctorDetail(card: DoctorWorkloadCardView) {
  selectedDoctor.value = card;
  detailDialogVisible.value = true;
}

watch(
  () => queryParams.encounterScope,
  () => {
    if (isInitializing.value) {
      return;
    }
    void reloadInitOptions(true).then(() => handleQuery());
  },
);

onMounted(async () => {
  queryParams.organizationIds = [];
  await reloadInitOptions(false);
  isInitializing.value = false;
  if (queryParams.dateFrom && queryParams.dateTo) {
    await handleQuery();
  }
});
</script>

<template>
  <div
    class="practitioner-workload-panel"
    :class="{ 'practitioner-workload-panel--embedded': props.embedded }"
  >
    <h2 v-if="!props.embedded" class="workload-panel__heading">科室医生工作量统计</h2>

    <ReportQueryBar :model="queryParams as Record<string, unknown>">
      <template #fields>
        <ElFormItem label="就诊范围">
          <ElRadioGroup v-model="queryParams.encounterScope">
            <ElRadioButton v-for="opt in encounterScopeOptions" :key="opt.value" :value="opt.value">
              {{ opt.label }}
            </ElRadioButton>
            <ElRadioButton
              v-if="encounterScopeOptions.length === 0"
              :value="ENCOUNTER_SCOPE_OUTPATIENT"
            >
              门诊
            </ElRadioButton>
            <ElRadioButton
              v-if="encounterScopeOptions.length === 0"
              :value="ENCOUNTER_SCOPE_INPATIENT"
            >
              住院
            </ElRadioButton>
          </ElRadioGroup>
        </ElFormItem>
        <ElFormItem label="开立科室">
          <ElSelect
            v-model="queryParams.organizationIds"
            clearable
            filterable
            multiple
            collapse-tags
            placeholder="全部"
            :class="REPORT_QUERY_CONTROL"
            @change="handleOrganizationChange"
          >
            <ElOption
              v-for="opt in organizationOptions"
              :key="opt.value"
              :label="opt.label"
              :value="opt.value"
            />
          </ElSelect>
        </ElFormItem>
        <ElFormItem label="统计日期">
          <ElDatePicker
            v-model="dateRange"
            type="daterange"
            unlink-panels
            value-format="YYYY-MM-DD"
            range-separator="至"
            start-placeholder="开始日期"
            end-placeholder="结束日期"
            :clearable="false"
            :shortcuts="dateRangeShortcuts"
            :class="[REPORT_QUERY_CONTROL, REPORT_QUERY_CONTROL_DATERANGE]"
            @change="handleQuery"
          />
        </ElFormItem>
      </template>
      <template #actions>
        <ElButton
          type="primary"
          :icon="Search"
          :loading="initLoading || summaryLoading || cardsLoading"
          @click="handleQuery"
        >
          查询
        </ElButton>
      </template>
    </ReportQueryBar>

    <PractitionerWorkloadTotalsBar
      :summary-totals="summaryTotals"
      :doctor-count="doctorCountLabel"
      :discount-feature-enabled="discountFeatureEnabled"
      :encounter-scope="queryParams.encounterScope"
      :hide-doctor-count="isDepartmentOverview"
    />

    <!-- 总览：各科室工作量卡片（与医生卡片同底子） -->
    <div
      v-if="isDepartmentOverview"
      class="practitioner-workload-panel__list-wrap"
    >
      <div class="practitioner-workload-panel__list-head">
        <span class="workload-panel__heading">各科室工作量</span>
        <span class="practitioner-workload-panel__hint">点击科室卡片查看该科医生工作量</span>
      </div>
      <div v-loading="isListLoading" class="practitioner-workload-panel__cards">
        <ElEmpty
          v-if="!isListLoading && departmentSettlementRows.length === 0"
          description="当前条件暂无各科室工作量数据"
        />
        <PractitionerWorkloadDepartmentCard
          v-for="row in departmentSettlementRows"
          :key="String(row.organizationId ?? row.organizationName ?? '')"
          :row="row"
          :clickable="!!resolveDepartmentDrillOrgId(row)"
          :discount-feature-enabled="showOutpatientDiscount"
          @click="openDepartmentDoctors(row)"
        />
      </div>
    </div>

    <!-- 钻取：该科医生工作量 -->
    <div
      v-else
      class="practitioner-workload-panel__list-wrap"
    >
      <div class="practitioner-workload-panel__list-head">
        <div class="practitioner-workload-panel__drill-title">
          <ElButton
            text
            type="primary"
            :icon="ArrowLeft"
            class="practitioner-workload-panel__back"
            @click="backToDepartmentOverview"
          >
            返回各科室
          </ElButton>
          <span class="workload-panel__heading">
            {{ drilledDepartmentName || '科室' }} · 医生工作量
          </span>
        </div>
      </div>

      <div v-loading="isListLoading" class="practitioner-workload-panel__cards">
        <ElEmpty
          v-if="!isListLoading && doctorCards.length === 0"
          description="当前科室暂无医生或暂无数据"
        />
        <PractitionerWorkloadDoctorCard
          v-for="card in doctorCards"
          :key="card.practitionerId"
          :practitioner-name="card.practitionerName"
          :summary-totals="card.summaryTotals"
          :discount-feature-enabled="showOutpatientDiscount"
          :encounter-scope="queryParams.encounterScope"
          @click="openDoctorDetail(card)"
        />
      </div>
    </div>

    <PractitionerWorkloadDoctorDetailDialog
      v-if="selectedDoctor"
      v-model="detailDialogVisible"
      :base-filter="baseQueryFilter"
      :practitioner-id="selectedDoctor.practitionerId"
      :practitioner-name="selectedDoctor.practitionerName"
      :summary-totals="selectedDoctor.summaryTotals"
      :discount-feature-enabled="showOutpatientDiscount"
    />
  </div>
</template>

<style scoped>
.practitioner-workload-panel {
  display: flex;
  flex-direction: column;
  gap: 16px;
  min-height: 100%;
  padding: 16px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  background: #fff;
}

.practitioner-workload-panel--embedded {
  height: 100%;
  min-height: 0;
  padding: 0;
  border: none;
  border-radius: 0;
  background: transparent;
  gap: 12px;
}

.workload-panel__heading {
  margin: 0;
  font-size: 18px;
  font-weight: 600;
  line-height: 1.4;
  color: var(--el-text-color-primary);
}

.practitioner-workload-panel__list-wrap {
  display: flex;
  min-height: 0;
  flex: 1;
  flex-direction: column;
  overflow: hidden;
}

.practitioner-workload-panel__list-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  flex-shrink: 0;
  padding-bottom: 8px;
}

.practitioner-workload-panel__hint {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.practitioner-workload-panel__drill-title {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.practitioner-workload-panel__back {
  flex-shrink: 0;
  padding: 0 4px;
}

.practitioner-workload-panel__cards {
  position: relative;
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 14px;
  align-content: start;
  min-height: 0;
  flex: 1;
  overflow: auto;
}

.practitioner-workload-panel--embedded .practitioner-workload-panel__cards {
  grid-template-columns: repeat(auto-fill, minmax(260px, 1fr));
}
</style>
