<!--
  护士工作量：先进各护士站卡片，点站进入该站护士；默认近一个月（前端组装传参）。
-->
<script setup lang="ts">
import type {
  EncounterScope,
  LoadNurseWorkloadFormInitRequest,
  NurseConsumableSummaryRowDto,
  NurseExecutionSummaryRowDto,
  NurseWorkloadNurseCardDto,
  NurseWorkloadQueryFilter,
  NurseWorkloadStationCardDto,
} from '#/api/report/nurse-workload';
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
  listNurseWorkloadNurseCardsApi,
  loadNurseWorkloadFormInitApi,
} from '#/api/report/nurse-workload';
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
  type NurseConsumableItemChip,
  type NurseExecutionItemChip,
} from './nurse-workload-card-data';
import NurseWorkloadNurseCard from './nurse-workload-nurse-card.vue';
import NurseWorkloadNurseDetailDialog from './nurse-workload-nurse-detail-dialog.vue';
import NurseWorkloadStationCard from './nurse-workload-station-card.vue';
import NurseWorkloadTotalsBar from './nurse-workload-totals-bar.vue';

defineOptions({ name: 'NurseWorkloadPanel' });

interface Props {
  embedded?: boolean;
}

interface QueryState {
  encounterScope: EncounterScope;
  dateFrom: string;
  dateTo: string;
  /** 工作科室多选；空数组=护士站总览。 */
  organizationIds: string[];
}

interface NurseWorkloadCardView {
  consumableItemChips: NurseConsumableItemChip[];
  consumableItemCount: number;
  consumableSaleAmountTotal: number | string;
  consumableDiscountAmountTotal?: number | string;
  consumableActualReceivedAmountTotal?: number | string;
  consumablePurchaseAmountTotal?: number | string | null;
  consumableSummaryRows: NurseConsumableSummaryRowDto[];
  consumableTotalQuantity: number | string;
  executionChips: NurseExecutionItemChip[];
  executionSaleAmountTotal: number | string;
  executionDiscountAmountTotal?: number | string;
  executionActualReceivedAmountTotal?: number | string;
  executionPurchaseAmountTotal?: number | string | null;
  executionSummaryRows: NurseExecutionSummaryRowDto[];
  executionTotalCount: number;
  /** 药品售价合计（已含于总售价）。 */
  medicationSaleTotal?: number | string;
  practitionerId: string;
  practitionerName: string;
}

const props = withDefaults(defineProps<Props>(), {
  embedded: false,
});

const encounterScopeOptions = ref<ApiOptionItem[]>([]);
const organizationOptions = ref<ApiOptionItem[]>([]);
const nurseOptions = ref<ApiOptionItem[]>([]);
const nurseCards = ref<NurseWorkloadCardView[]>([]);
/** 各护士站汇总卡（未选工作科室时展示）。 */
const stationCards = ref<NurseWorkloadStationCardDto[]>([]);
const overallExecutionTotal = ref(0);
const overallConsumableTotal = ref<number | string>(0);
const overallExecutionSaleAmount = ref<number | string>(0);
const overallExecutionPurchaseAmount = ref<number | string | null>(null);
const overallConsumableSaleAmount = ref<number | string>(0);
const overallConsumableDiscountAmount = ref<number | string>(0);
const overallConsumablePurchaseAmount = ref<number | string | null>(null);
const overallExecutionDiscountAmount = ref<number | string>(0);
/** 药品售价合计（页脚独立块；已含于售价合计）。 */
const overallMedicationSaleAmount = ref<number | string>(0);
const discountFeatureEnabled = ref(false);

/** 仅门诊展示优惠/实收；住院不加。 */
const showOutpatientDiscount = computed(
  () =>
    discountFeatureEnabled.value &&
    queryParams.encounterScope === ENCOUNTER_SCOPE_OUTPATIENT,
);
const cardsLoading = ref(false);
const detailDialogVisible = ref(false);
const selectedNurse = ref<NurseWorkloadCardView | null>(null);
const isInitializing = ref(true);
/** 钻取护士站时展示名。 */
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

const { run: runInit, loading: initLoading } = useRequest(loadNurseWorkloadFormInitApi, {
  manual: true,
  onSuccess: (data) => {
    encounterScopeOptions.value = optionDtosToSelectItems(data?.encounterScopeOptions);
    organizationOptions.value = optionDtosToSelectItems(data?.organizationOptions);
    nurseOptions.value = optionDtosToSelectItems(data?.nurseOptions);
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

/** 未选工作科室 = 护士站总览。 */
const isStationOverview = computed(() => queryParams.organizationIds.length === 0);

const nurseCountLabel = computed(() => {
  // 总览不展示护士人数（未拉个人卡列表展示）
  if (isStationOverview.value) {
    return 0;
  }
  return nurseCards.value.length;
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
  NurseWorkloadQueryFilter,
  'organizationId' | 'organizationIds'
> {
  const ids = queryParams.organizationIds
    .map((id) => preserveApiIdForRequest(id))
    .filter((id): id is string => !!id);
  if (ids.length === 0) {
    return {};
  }
  const payload: Pick<NurseWorkloadQueryFilter, 'organizationId' | 'organizationIds'> = {
    organizationIds: ids,
  };
  if (ids.length === 1) {
    payload.organizationId = ids[0];
  }
  return payload;
}

const baseQueryFilter = computed<NurseWorkloadQueryFilter>(() => ({
  encounterScope: queryParams.encounterScope,
  dateFrom: queryParams.dateFrom,
  dateTo: queryParams.dateTo,
  ...buildOrganizationFilterPayload(),
}));

/** 组装查询筛选（不含单护士）。 */
function buildQueryFilter(): NurseWorkloadQueryFilter {
  return { ...baseQueryFilter.value };
}

/**
 * 同步钻取护士站标题：单站用名称，多选用顿号拼接或「已选 N 个科室」。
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
function buildInitOrganizationPayload(): LoadNurseWorkloadFormInitRequest {
  const ids = queryParams.organizationIds
    .map((id) => preserveApiIdForRequest(id))
    .filter((id): id is string => !!id);
  const body: LoadNurseWorkloadFormInitRequest = {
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

/** 清空页脚合计与护士站卡（无数据或查询前）。 */
function resetOverallTotals() {
  overallExecutionTotal.value = 0;
  overallConsumableTotal.value = 0;
  overallExecutionSaleAmount.value = 0;
  overallExecutionDiscountAmount.value = 0;
  overallExecutionPurchaseAmount.value = null;
  overallConsumableSaleAmount.value = 0;
  overallConsumableDiscountAmount.value = 0;
  overallConsumablePurchaseAmount.value = null;
  overallMedicationSaleAmount.value = 0;
  stationCards.value = [];
}

/** 将后端卡片 DTO 映射为面板视图（补齐姓名与 chip）。 */
function mapNurseCardView(
  card: NurseWorkloadNurseCardDto,
  practitionerName: string,
): NurseWorkloadCardView {
  const executionSummaryRows = card.executionSummaryRows ?? [];
  const consumableItemChips: NurseConsumableItemChip[] = (card.consumableItemChips ?? []).map(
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
    medicationSaleTotal: card.medicationSaleTotal ?? 0,
  };
}

/**
 * 一次拉卡片墙 + 页脚合计（同源事实，禁止再打 IF-02/04 全窗扫库）。
 * 总览取 stationCards；钻取仅展示有处置/耗材的护士卡，禁止为无数据护士补零卡。
 *
 * @param filter 查询筛选
 */
async function loadNurseCards(filter: NurseWorkloadQueryFilter) {
  cardsLoading.value = true;
  try {
    const data = await listNurseWorkloadNurseCardsApi(filter);
    overallExecutionTotal.value = Number(data?.totalExecutionCount ?? 0);
    overallExecutionSaleAmount.value = data?.totalExecutionSaleAmount ?? 0;
    overallExecutionDiscountAmount.value = data?.totalExecutionDiscountAmount ?? 0;
    overallExecutionPurchaseAmount.value = null;
    overallConsumableTotal.value = data?.totalConsumableQuantity ?? 0;
    overallConsumableSaleAmount.value = data?.totalConsumableSaleAmount ?? 0;
    overallConsumableDiscountAmount.value = data?.totalConsumableDiscountAmount ?? 0;
    overallMedicationSaleAmount.value = data?.totalMedicationSaleAmount ?? 0;
    // Type B：总览进价优先站卡加总；钻取按护士卡加总
    if (isStationOverview.value) {
      stationCards.value = data?.stationCards ?? [];
      nurseCards.value = [];
      const purchaseCorner = sumReportPurchaseCornerFromRows(
        stationCards.value as unknown as Array<Record<string, unknown>>,
        'purchaseAmountTotal',
      );
      overallConsumablePurchaseAmount.value =
        purchaseCorner === '' ? (data?.totalConsumablePurchaseAmount ?? null) : purchaseCorner;
      return;
    }
    stationCards.value = [];
    const nurses = nurseOptions.value;
    // 仅有数据护士出卡；零统计不补零值卡
    const cardViews: NurseWorkloadCardView[] = [];
    for (const card of data?.cards ?? []) {
      const nurseId = preserveApiIdForRequest(card.practitionerId);
      if (!nurseId) {
        continue;
      }
      const nurseName = nurses.find((nurse) => String(nurse.value) === nurseId)?.label ?? nurseId;
      const view = mapNurseCardView(card, nurseName);
      // 处置、耗材、药品皆零 → 不展示
      if (
        (view.executionTotalCount ?? 0) <= 0 &&
        (view.consumableItemCount ?? 0) <= 0 &&
        Number(view.consumableTotalQuantity ?? 0) <= 0 &&
        Number(view.medicationSaleTotal ?? 0) === 0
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
    nurseCards.value = cardViews.sort((left, right) => {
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
  nurseCards.value = [];
  resetOverallTotals();
  await loadNurseCards(filter);
}

/**
 * 从护士站总览点进该站护士列表。
 *
 * @param row 护士站汇总卡
 */
async function openStationNurses(row: NurseWorkloadStationCardDto) {
  const orgId = preserveApiIdForRequest(row.organizationId);
  if (!orgId) {
    ElMessage.warning('该站无工作科室，无法查看护士');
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

/** 返回各护士站总览。 */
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

/** 打开指定护士明细弹窗。 */
function openNurseDetail(card: NurseWorkloadCardView) {
  selectedNurse.value = card;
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
  <div class="nurse-workload-panel" :class="{ 'nurse-workload-panel--embedded': props.embedded }">
    <h2 v-if="!props.embedded" class="workload-panel__heading">护士工作量统计</h2>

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

    <NurseWorkloadTotalsBar
      :execution-total-count="overallExecutionTotal"
      :consumable-total-quantity="overallConsumableTotal"
      :execution-total-sale-amount="overallExecutionSaleAmount"
      :execution-total-discount-amount="overallExecutionDiscountAmount"
      :execution-total-purchase-amount="overallExecutionPurchaseAmount"
      :consumable-total-sale-amount="overallConsumableSaleAmount"
      :consumable-total-discount-amount="overallConsumableDiscountAmount"
      :consumable-total-purchase-amount="overallConsumablePurchaseAmount"
      :medication-sale-total="overallMedicationSaleAmount"
      :discount-feature-enabled="showOutpatientDiscount"
      :nurse-count="nurseCountLabel"
      :hide-nurse-count="isStationOverview"
    />

    <!-- 总览：各护士站卡片 -->
    <div v-if="isStationOverview" class="nurse-workload-panel__list-wrap">
      <div class="nurse-workload-panel__list-head">
        <span class="workload-panel__heading">各护士站工作量</span>
        <span class="nurse-workload-panel__hint">点击护士站查看该站护士</span>
      </div>
      <div v-loading="isListLoading" class="nurse-workload-panel__station-cards">
        <ElEmpty
          v-if="!isListLoading && stationCards.length === 0"
          description="当前条件暂无护士站工作量数据"
        />
        <NurseWorkloadStationCard
          v-for="row in stationCards"
          :key="String(row.organizationId ?? row.organizationName ?? '')"
          :row="row"
          @click="openStationNurses(row)"
        />
      </div>
    </div>

    <!-- 钻取：该站护士 -->
    <div v-else class="nurse-workload-panel__list-wrap">
      <div class="nurse-workload-panel__list-head">
        <div class="nurse-workload-panel__drill-title">
          <ElButton
            text
            type="primary"
            :icon="ArrowLeft"
            class="nurse-workload-panel__back"
            @click="backToStationOverview"
          >
            返回各护士站
          </ElButton>
          <span class="workload-panel__heading">
            {{ drilledStationName || '护士站' }} · 护士工作量
          </span>
        </div>
      </div>

      <div v-loading="isListLoading" class="nurse-workload-panel__list-body">
        <ElEmpty
          v-if="!isListLoading && nurseCards.length === 0"
          description="当前条件暂无护士工作量数据"
        />
        <NurseWorkloadNurseCard
          v-for="card in nurseCards"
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
          @view-detail="openNurseDetail(card)"
        />
      </div>
    </div>

    <NurseWorkloadNurseDetailDialog
      v-if="selectedNurse"
      v-model="detailDialogVisible"
      :base-filter="baseQueryFilter"
      :practitioner-id="selectedNurse.practitionerId"
      :practitioner-name="selectedNurse.practitionerName"
      :execution-total-count="selectedNurse.executionTotalCount"
      :execution-sale-amount-total="selectedNurse.executionSaleAmountTotal"
      :execution-discount-amount-total="selectedNurse.executionDiscountAmountTotal"
      :execution-actual-received-amount-total="selectedNurse.executionActualReceivedAmountTotal"
      :execution-purchase-amount-total="selectedNurse.executionPurchaseAmountTotal"
      :execution-summary-rows="selectedNurse.executionSummaryRows"
      :consumable-total-quantity="selectedNurse.consumableTotalQuantity"
      :consumable-sale-amount-total="selectedNurse.consumableSaleAmountTotal"
      :consumable-discount-amount-total="selectedNurse.consumableDiscountAmountTotal"
      :consumable-actual-received-amount-total="selectedNurse.consumableActualReceivedAmountTotal"
      :discount-feature-enabled="showOutpatientDiscount"
      :consumable-purchase-amount-total="selectedNurse.consumablePurchaseAmountTotal"
      :consumable-summary-rows="selectedNurse.consumableSummaryRows"
      :consumable-item-chips="selectedNurse.consumableItemChips"
      :consumable-item-count="selectedNurse.consumableItemCount"
    />
  </div>
</template>

<style scoped>
.nurse-workload-panel {
  display: flex;
  flex-direction: column;
  gap: 16px;
  min-height: 100%;
  padding: 16px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  background: #fff;
}

.nurse-workload-panel--embedded {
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

.nurse-workload-panel__list-wrap {
  display: flex;
  min-height: 0;
  flex: 1;
  flex-direction: column;
  overflow: hidden;
}

.nurse-workload-panel__list-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  flex-shrink: 0;
  padding-bottom: 8px;
}

.nurse-workload-panel__hint {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.nurse-workload-panel__drill-title {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.nurse-workload-panel__back {
  flex-shrink: 0;
  padding: 0 4px;
}

.nurse-workload-panel__station-cards {
  position: relative;
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 14px;
  align-content: start;
  min-height: 0;
  flex: 1;
  overflow: auto;
}

.nurse-workload-panel--embedded .nurse-workload-panel__station-cards {
  grid-template-columns: repeat(auto-fill, minmax(260px, 1fr));
}

.nurse-workload-panel__list-body {
  position: relative;
  display: flex;
  min-height: 0;
  flex: 1;
  flex-direction: column;
  gap: 10px;
  overflow: auto;
}

.nurse-workload-panel--embedded .nurse-workload-panel__list-body {
  min-height: 0;
  max-height: none;
}
</style>
