<!--
  医技工作量：先进各医技科室卡片，点科室进入该科人员；默认近一个月（前端组装传参）。
-->
<script setup lang="ts">
import type {
  EncounterScope,
  LoadMedicalTechWorkloadFormInitRequest,
  MedicalTechConsumableSummaryRowDto,
  MedicalTechExecutionSummaryRowDto,
  MedicalTechWorkloadStaffCardDto,
  MedicalTechWorkloadQueryFilter,
  MedicalTechWorkloadStationCardDto,
} from '#/api/report/medical-tech-workload';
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
  listMedicalTechWorkloadStaffCardsApi,
  loadMedicalTechWorkloadFormInitApi,
} from '#/api/report/medical-tech-workload';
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

import {
  buildExecutionItemChips,
  type MedicalTechConsumableItemChip,
  type MedicalTechExecutionItemChip,
} from './medical-tech-workload-card-data';
import MedicalTechWorkloadStaffCard from './medical-tech-workload-staff-card.vue';
import MedicalTechWorkloadStaffDetailDialog from './medical-tech-workload-staff-detail-dialog.vue';
import MedicalTechWorkloadStationCard from './medical-tech-workload-station-card.vue';
import MedicalTechWorkloadTotalsBar from './medical-tech-workload-totals-bar.vue';

defineOptions({ name: 'MedicalTechWorkloadPanel' });

interface Props {
  embedded?: boolean;
}

interface QueryState {
  encounterScope: EncounterScope;
  dateFrom: string;
  dateTo: string;
  /** 工作科室多选；空数组=医技科室总览。 */
  organizationIds: string[];
}

interface MedicalTechWorkloadCardView {
  consumableItemChips: MedicalTechConsumableItemChip[];
  consumableItemCount: number;
  consumableSaleAmountTotal: number | string;
  consumableDiscountAmountTotal?: number | string;
  consumableActualReceivedAmountTotal?: number | string;
  consumablePurchaseAmountTotal?: number | string | null;
  consumableSummaryRows: MedicalTechConsumableSummaryRowDto[];
  consumableTotalQuantity: number | string;
  executionChips: MedicalTechExecutionItemChip[];
  executionSaleAmountTotal: number | string;
  executionDiscountAmountTotal?: number | string;
  executionActualReceivedAmountTotal?: number | string;
  executionPurchaseAmountTotal?: number | string | null;
  executionSummaryRows: MedicalTechExecutionSummaryRowDto[];
  executionTotalCount: number;
  practitionerId: string;
  practitionerName: string;
}

const props = withDefaults(defineProps<Props>(), {
  embedded: false,
});

const encounterScopeOptions = ref<ApiOptionItem[]>([]);
const organizationOptions = ref<ApiOptionItem[]>([]);
const staffOptions = ref<ApiOptionItem[]>([]);
const staffCards = ref<MedicalTechWorkloadCardView[]>([]);
/** 各医技科室汇总卡（未选工作科室时展示）。 */
const stationCards = ref<MedicalTechWorkloadStationCardDto[]>([]);
const overallExecutionTotal = ref(0);
const overallConsumableTotal = ref<number | string>(0);
const overallExecutionSaleAmount = ref<number | string>(0);
const overallExecutionPurchaseAmount = ref<number | string | null>(null);
const overallConsumableSaleAmount = ref<number | string>(0);
const overallConsumableDiscountAmount = ref<number | string>(0);
const overallConsumablePurchaseAmount = ref<number | string | null>(null);
const overallExecutionDiscountAmount = ref<number | string>(0);
const discountFeatureEnabled = ref(false);

/** 仅门诊展示优惠/实收；住院不加。 */
const showOutpatientDiscount = computed(
  () =>
    discountFeatureEnabled.value &&
    queryParams.encounterScope === ENCOUNTER_SCOPE_OUTPATIENT,
);
const cardsLoading = ref(false);
const detailDialogVisible = ref(false);
const selectedStaff = ref<MedicalTechWorkloadCardView | null>(null);
const isInitializing = ref(true);
/** 钻取医技科室时展示名。 */
const drilledStationName = ref('');
/** 程序化改科室时跳过 change 双发。 */
const suppressOrgChange = ref(false);

const queryParams = reactive<QueryState>({
  encounterScope: ENCOUNTER_SCOPE_OUTPATIENT,
  dateFrom: '',
  dateTo: '',
  organizationIds: [],
});

/** 是否已应用过后端返回的默认就诊范围（仅首次初始化）。 */
const hasAppliedInitialScope = ref(false);

/** 是否已写入默认近一个月（仅首次；切换科室不覆盖用户日期）。 */
const hasAppliedInitialDates = ref(false);

/**
 * 页面默认统计窗：近一个月（今日往前 1 自然月～今日）；查询以前端传参为准。
 */
function buildDefaultDateWindow(): { dateFrom: string; dateTo: string } {
  const today = dayjs();
  return {
    dateFrom: today.subtract(1, 'month').format('YYYY-MM-DD'),
    dateTo: today.format('YYYY-MM-DD'),
  };
}

const { run: runInit, loading: initLoading } = useRequest(loadMedicalTechWorkloadFormInitApi, {
  manual: true,
  onSuccess: (data) => {
    encounterScopeOptions.value = optionDtosToSelectItems(data?.encounterScopeOptions);
    organizationOptions.value = optionDtosToSelectItems(data?.organizationOptions);
    staffOptions.value = optionDtosToSelectItems(data?.nurseOptions);
    if (!hasAppliedInitialScope.value) {
      queryParams.encounterScope =
        (data?.defaultEncounterScope as EncounterScope) ?? ENCOUNTER_SCOPE_OUTPATIENT;
      hasAppliedInitialScope.value = true;
    }
    // 仅首次写入近一个月
    if (!hasAppliedInitialDates.value) {
      const window = buildDefaultDateWindow();
      queryParams.dateFrom = window.dateFrom;
      queryParams.dateTo = window.dateTo;
      hasAppliedInitialDates.value = true;
    }
    discountFeatureEnabled.value = Boolean(data?.discountFeatureEnabled);
  },
});

/** 未选工作科室 = 医技科室总览。 */
const isStationOverview = computed(() => queryParams.organizationIds.length === 0);

const staffCountLabel = computed(() => {
  // 总览不展示医技人数（未拉个人卡列表展示）
  if (isStationOverview.value) {
    return 0;
  }
  return staffCards.value.length;
});

const isListLoading = computed(() => initLoading.value || cardsLoading.value);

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
 * 将 UI 多选工作科室转为查询体：空=总览不传；单选时附带 legacy 单字段。
 */
function buildOrganizationFilterPayload(): Pick<
  MedicalTechWorkloadQueryFilter,
  'organizationId' | 'organizationIds'
> {
  const ids = queryParams.organizationIds
    .map((id) => preserveApiIdForRequest(id))
    .filter((id): id is string => !!id);
  if (ids.length === 0) {
    return {};
  }
  const payload: Pick<MedicalTechWorkloadQueryFilter, 'organizationId' | 'organizationIds'> = {
    organizationIds: ids,
  };
  if (ids.length === 1) {
    payload.organizationId = ids[0];
  }
  return payload;
}

const baseQueryFilter = computed<MedicalTechWorkloadQueryFilter>(() => ({
  encounterScope: queryParams.encounterScope,
  dateFrom: queryParams.dateFrom,
  dateTo: queryParams.dateTo,
  ...buildOrganizationFilterPayload(),
}));

/** 组装查询筛选（不含单医技人员）。 */
function buildQueryFilter(): MedicalTechWorkloadQueryFilter {
  return { ...baseQueryFilter.value };
}

/**
 * 同步钻取医技科室标题：单科用名称，多选用顿号拼接或「已选 N 个科室」。
 */
function syncDrilledStationName() {
  const ids = queryParams.organizationIds;
  if (ids.length === 0) {
    drilledStationName.value = '';
    return;
  }
  if (ids.length === 1) {
    const id = String(ids[0]);
    const matched = organizationOptions.value.find((opt) => String(opt.value) === id);
    drilledStationName.value = matched?.label || id;
    return;
  }
  const labels = ids
    .map((id) => {
      const matched = organizationOptions.value.find((opt) => String(opt.value) === String(id));
      return matched?.label || String(id);
    })
    .filter((label) => label.length > 0);
  drilledStationName.value =
    labels.length > 0 && labels.length <= 3 ? labels.join('、') : `已选${ids.length}个科室`;
}

/**
 * 组装 init 请求的工作科室参数。
 */
function buildInitOrganizationPayload(): LoadMedicalTechWorkloadFormInitRequest {
  const ids = queryParams.organizationIds
    .map((id) => preserveApiIdForRequest(id))
    .filter((id): id is string => !!id);
  const body: LoadMedicalTechWorkloadFormInitRequest = {
    encounterScope: queryParams.encounterScope,
  };
  if (ids.length > 0) {
    body.organizationIds = ids;
    if (ids.length === 1) {
      body.organizationId = ids[0];
    }
  }
  return body;
}

/**
 * 重新加载下拉（切换门诊/住院或工作科室时刷新人员列表）。
 *
 * @param clearOrganization 是否重置科室为总览（空选）
 */
async function reloadInitOptions(clearOrganization = false) {
  if (clearOrganization) {
    queryParams.organizationIds = [];
    drilledStationName.value = '';
  }
  await runInit(buildInitOrganizationPayload());
}

/**
 * 工作科室多选变更：清空=总览，并刷新人员下拉后再查询。
 *
 * @param value 多选值
 */
async function handleOrganizationChange(value?: string | string[]) {
  if (suppressOrgChange.value) {
    return;
  }
  queryParams.organizationIds = Array.isArray(value) ? value : value ? [value] : [];
  syncDrilledStationName();
  await reloadInitOptions(false);
  await handleQuery();
}

/** 清空页脚合计与医技科室卡（无数据或查询前）。 */
function resetOverallTotals() {
  overallExecutionTotal.value = 0;
  overallConsumableTotal.value = 0;
  overallExecutionSaleAmount.value = 0;
  overallExecutionDiscountAmount.value = 0;
  overallExecutionPurchaseAmount.value = null;
  overallConsumableSaleAmount.value = 0;
  overallConsumableDiscountAmount.value = 0;
  overallConsumablePurchaseAmount.value = null;
  stationCards.value = [];
}

/** 将后端卡片 DTO 映射为面板视图（补齐姓名与 chip）。 */
function mapStaffCardView(
  card: MedicalTechWorkloadStaffCardDto,
  practitionerName: string,
): MedicalTechWorkloadCardView {
  const executionSummaryRows = card.executionSummaryRows ?? [];
  const consumableItemChips: MedicalTechConsumableItemChip[] = (card.consumableItemChips ?? []).map(
    (chip) => ({
      key: chip.key ?? '',
      label: chip.label ?? '未知耗材',
      quantity: Number(chip.quantity ?? 0),
    }),
  );
  return {
    practitionerId: preserveApiIdForRequest(card.practitionerId),
    practitionerName,
    executionTotalCount: Number(card.executionTotalCount ?? 0),
    executionSaleAmountTotal: card.executionSaleAmountTotal ?? 0,
    executionDiscountAmountTotal: card.executionDiscountAmountTotal ?? 0,
    executionActualReceivedAmountTotal: card.executionActualReceivedAmountTotal ?? 0,
    executionPurchaseAmountTotal: card.executionPurchaseAmountTotal ?? null,
    executionSummaryRows,
    executionChips: buildExecutionItemChips(executionSummaryRows),
    consumableTotalQuantity: card.consumableTotalQuantity ?? 0,
    consumableSaleAmountTotal: card.consumableSaleAmountTotal ?? 0,
    consumableDiscountAmountTotal: card.consumableDiscountAmountTotal ?? 0,
    consumableActualReceivedAmountTotal: card.consumableActualReceivedAmountTotal ?? 0,
    consumablePurchaseAmountTotal: card.consumablePurchaseAmountTotal ?? null,
    consumableSummaryRows: card.consumableSummaryRows ?? [],
    consumableItemChips,
    consumableItemCount: consumableItemChips.length,
  };
}

/**
 * 一次拉卡片墙 + 页脚合计（同源事实，禁止再打 IF-02/04 全窗扫库）。
 * 总览取 stationCards；钻取仅展示有处置/耗材的医技人员卡，禁止为无数据人员补零卡。
 *
 * @param filter 查询筛选
 */
async function loadStaffCards(filter: MedicalTechWorkloadQueryFilter) {
  cardsLoading.value = true;
  try {
    const data = await listMedicalTechWorkloadStaffCardsApi(filter);
    overallExecutionTotal.value = Number(data?.totalExecutionCount ?? 0);
    overallExecutionSaleAmount.value = data?.totalExecutionSaleAmount ?? 0;
    overallExecutionDiscountAmount.value = data?.totalExecutionDiscountAmount ?? 0;
    overallExecutionPurchaseAmount.value = null;
    overallConsumableTotal.value = data?.totalConsumableQuantity ?? 0;
    overallConsumableSaleAmount.value = data?.totalConsumableSaleAmount ?? 0;
    overallConsumableDiscountAmount.value = data?.totalConsumableDiscountAmount ?? 0;
    // 总览进价与处置/耗材页脚同源（后端事实合计）；禁止再站卡加总，避免多岗重复时上下对不上
    if (isStationOverview.value) {
      stationCards.value = data?.stationCards ?? [];
      staffCards.value = [];
      overallConsumablePurchaseAmount.value = data?.totalConsumablePurchaseAmount ?? null;
      return;
    }
    stationCards.value = [];
    const staffList = staffOptions.value;
    // 仅有数据医技人员出卡；零统计不补零值卡
    const cardViews: MedicalTechWorkloadCardView[] = [];
    for (const card of data?.cards ?? []) {
      const staffId = preserveApiIdForRequest(card.practitionerId);
      if (!staffId) {
        continue;
      }
      const staffName =
        staffList.find((item) => String(item.value) === staffId)?.label ?? staffId;
      const view = mapStaffCardView(card, staffName);
      // 处置、耗材皆零 → 不展示
      if (
        (view.executionTotalCount ?? 0) <= 0 &&
        (view.consumableItemCount ?? 0) <= 0 &&
        Number(view.consumableTotalQuantity ?? 0) <= 0
      ) {
        continue;
      }
      cardViews.push(view);
    }
    const purchaseCorner = sumReportPurchaseCornerFromRows(
      cardViews as unknown as Array<Record<string, unknown>>,
      'consumablePurchaseAmountTotal',
    );
    overallConsumablePurchaseAmount.value =
      purchaseCorner === '' ? (data?.totalConsumablePurchaseAmount ?? null) : purchaseCorner;
    // 按处置次数降序，其次姓名
    staffCards.value = cardViews.sort((left, right) => {
      if (right.executionTotalCount !== left.executionTotalCount) {
        return right.executionTotalCount - left.executionTotalCount;
      }
      return left.practitionerName.localeCompare(right.practitionerName, 'zh-CN');
    });
  } finally {
    cardsLoading.value = false;
  }
}

/** 查询：只打卡片墙一次（页脚合计随响应带回）。 */
async function handleQuery() {
  if (!queryParams.dateFrom || !queryParams.dateTo) {
    ElMessage.warning('请选择统计日期');
    return;
  }
  const filter = buildQueryFilter();
  staffCards.value = [];
  resetOverallTotals();
  await loadStaffCards(filter);
}

/**
 * 从医技科室总览点进该科人员列表。
 *
 * @param row 医技科室汇总卡
 */
async function openStationStaff(row: MedicalTechWorkloadStationCardDto) {
  const orgId = preserveApiIdForRequest(row.organizationId);
  if (!orgId) {
    ElMessage.warning('该科室无工作科室，无法查看医技人员');
    return;
  }
  drilledStationName.value = row.organizationName || orgId;
  suppressOrgChange.value = true;
  queryParams.organizationIds = [orgId];
  try {
    await reloadInitOptions(false);
    await handleQuery();
  } finally {
    suppressOrgChange.value = false;
  }
}

/** 返回各医技科室总览。 */
async function backToStationOverview() {
  drilledStationName.value = '';
  suppressOrgChange.value = true;
  queryParams.organizationIds = [];
  try {
    await reloadInitOptions(false);
    await handleQuery();
  } finally {
    suppressOrgChange.value = false;
  }
}

/** 打开指定医技人员明细弹窗。 */
function openStaffDetail(card: MedicalTechWorkloadCardView) {
  selectedStaff.value = card;
  detailDialogVisible.value = true;
}

watch(
  () => queryParams.encounterScope,
  () => {
    if (isInitializing.value) {
      return;
    }
    // 切换门诊/住院：科室下拉口径变化，重置为「全部」后重查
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
  <div class="medical-tech-workload-panel" :class="{ 'medical-tech-workload-panel--embedded': props.embedded }">
    <h2 v-if="!props.embedded" class="workload-panel__heading">医技工作量统计</h2>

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
        <ElFormItem label="工作科室">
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
          :loading="initLoading || cardsLoading"
          @click="handleQuery"
        >
          查询
        </ElButton>
      </template>
    </ReportQueryBar>

    <MedicalTechWorkloadTotalsBar
      :execution-total-count="overallExecutionTotal"
      :consumable-total-quantity="overallConsumableTotal"
      :execution-total-sale-amount="overallExecutionSaleAmount"
      :execution-total-discount-amount="overallExecutionDiscountAmount"
      :execution-total-purchase-amount="overallExecutionPurchaseAmount"
      :consumable-total-sale-amount="overallConsumableSaleAmount"
      :consumable-total-discount-amount="overallConsumableDiscountAmount"
      :consumable-total-purchase-amount="overallConsumablePurchaseAmount"
      :discount-feature-enabled="showOutpatientDiscount"
      :staff-count="staffCountLabel"
      :hide-staff-count="isStationOverview"
    />

    <!-- 总览：各医技科室卡片 -->
    <div v-if="isStationOverview" class="medical-tech-workload-panel__list-wrap">
      <div class="medical-tech-workload-panel__list-head">
        <span class="workload-panel__heading">各医技科室工作量</span>
        <span class="medical-tech-workload-panel__hint">点击医技科室查看该科人员</span>
      </div>
      <div v-loading="isListLoading" class="medical-tech-workload-panel__station-cards">
        <ElEmpty
          v-if="!isListLoading && stationCards.length === 0"
          description="当前条件暂无医技科室工作量数据"
        />
        <MedicalTechWorkloadStationCard
          v-for="row in stationCards"
          :key="String(row.organizationId ?? row.organizationName ?? '')"
          :row="row"
          @click="openStationStaff(row)"
        />
      </div>
    </div>

    <!-- 钻取：该科医技人员 -->
    <div v-else class="medical-tech-workload-panel__list-wrap">
      <div class="medical-tech-workload-panel__list-head">
        <div class="medical-tech-workload-panel__drill-title">
          <ElButton
            text
            type="primary"
            :icon="ArrowLeft"
            class="medical-tech-workload-panel__back"
            @click="backToStationOverview"
          >
            返回各医技科室
          </ElButton>
          <span class="workload-panel__heading">
            {{ drilledStationName || '医技科室' }} · 医技工作量
          </span>
        </div>
      </div>

      <div v-loading="isListLoading" class="medical-tech-workload-panel__list-body">
        <ElEmpty
          v-if="!isListLoading && staffCards.length === 0"
          description="当前条件暂无医技人员工作量数据"
        />
        <MedicalTechWorkloadStaffCard
          v-for="card in staffCards"
          :key="card.practitionerId"
          :practitioner-name="card.practitionerName"
          :execution-total-count="card.executionTotalCount"
          :execution-sale-amount-total="card.executionSaleAmountTotal"
          :execution-discount-amount-total="card.executionDiscountAmountTotal"
          :execution-chips="card.executionChips"
          :consumable-item-count="card.consumableItemCount"
          :consumable-sale-amount-total="card.consumableSaleAmountTotal"
          :consumable-discount-amount-total="card.consumableDiscountAmountTotal"
          :discount-feature-enabled="showOutpatientDiscount"
          :consumable-item-chips="card.consumableItemChips"
          @view-detail="openStaffDetail(card)"
        />
      </div>
    </div>

    <MedicalTechWorkloadStaffDetailDialog
      v-if="selectedStaff"
      v-model="detailDialogVisible"
      :base-filter="baseQueryFilter"
      :practitioner-id="selectedStaff.practitionerId"
      :practitioner-name="selectedStaff.practitionerName"
      :execution-total-count="selectedStaff.executionTotalCount"
      :execution-sale-amount-total="selectedStaff.executionSaleAmountTotal"
      :execution-discount-amount-total="selectedStaff.executionDiscountAmountTotal"
      :execution-actual-received-amount-total="selectedStaff.executionActualReceivedAmountTotal"
      :execution-purchase-amount-total="selectedStaff.executionPurchaseAmountTotal"
      :execution-summary-rows="selectedStaff.executionSummaryRows"
      :consumable-total-quantity="selectedStaff.consumableTotalQuantity"
      :consumable-sale-amount-total="selectedStaff.consumableSaleAmountTotal"
      :consumable-discount-amount-total="selectedStaff.consumableDiscountAmountTotal"
      :consumable-actual-received-amount-total="selectedStaff.consumableActualReceivedAmountTotal"
      :discount-feature-enabled="showOutpatientDiscount"
      :consumable-purchase-amount-total="selectedStaff.consumablePurchaseAmountTotal"
      :consumable-summary-rows="selectedStaff.consumableSummaryRows"
      :consumable-item-chips="selectedStaff.consumableItemChips"
      :consumable-item-count="selectedStaff.consumableItemCount"
    />
  </div>
</template>

<style scoped>
.medical-tech-workload-panel {
  display: flex;
  flex-direction: column;
  gap: 16px;
  min-height: 100%;
  padding: 16px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  background: #fff;
}

.medical-tech-workload-panel--embedded {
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

.medical-tech-workload-panel__list-wrap {
  display: flex;
  min-height: 0;
  flex: 1;
  flex-direction: column;
  overflow: hidden;
}

.medical-tech-workload-panel__list-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  flex-shrink: 0;
  padding-bottom: 8px;
}

.medical-tech-workload-panel__hint {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.medical-tech-workload-panel__drill-title {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.medical-tech-workload-panel__back {
  flex-shrink: 0;
  padding: 0 4px;
}

.medical-tech-workload-panel__station-cards {
  position: relative;
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 14px;
  align-content: start;
  min-height: 0;
  flex: 1;
  overflow: auto;
}

.medical-tech-workload-panel--embedded .medical-tech-workload-panel__station-cards {
  grid-template-columns: repeat(auto-fill, minmax(260px, 1fr));
}

.medical-tech-workload-panel__list-body {
  position: relative;
  display: flex;
  min-height: 0;
  flex: 1;
  flex-direction: column;
  gap: 10px;
  overflow: auto;
}

.medical-tech-workload-panel--embedded .medical-tech-workload-panel__list-body {
  min-height: 0;
  max-height: none;
}
</style>
