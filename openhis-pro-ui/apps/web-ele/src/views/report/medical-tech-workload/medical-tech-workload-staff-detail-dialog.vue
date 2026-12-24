<!--
  单个医技工作量明细弹窗：汇总指标 + 诊疗执行/耗材使用明细表。
-->
<script setup lang="ts">
import type { TableColumn } from '@zxplat-core/table-layout-ui';

import type {
  MedicalTechConsumableDetailRowDto,
  MedicalTechConsumableSummaryRowDto,
  MedicalTechExecutionDetailRowDto,
  MedicalTechExecutionSummaryRowDto,
  MedicalTechMainTabCode,
  MedicalTechWorkloadQueryFilter,
} from '#/api/report/medical-tech-workload';

import { computed, reactive, ref, watch } from 'vue';

import { Download } from '@element-plus/icons-vue';
import { ElButton, ElMessage, ElPagination, ElTabPane, ElTabs } from 'element-plus';

import {
  exportMedicalTechWorkloadDetailApi,
  MEDICAL_TECH_MAIN_TAB_CONSUMABLE,
  MEDICAL_TECH_MAIN_TAB_EXECUTION,
  pageMedicalTechConsumableWorkloadDetailApi,
  pageMedicalTechExecutionWorkloadDetailApi,
} from '#/api/report/medical-tech-workload';
import AppDialog from '#/components/app-dialog.vue';
import SectionTitle from '#/components/layouts/section-title.vue';
import { useRequest } from '#/hooks/use-request';
import { buildExcelExportColumns } from '#/utils/export/build-excel-export-columns';
import { downloadBinaryExportFile } from '#/utils/export/download-binary-export';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';
import { fmtReportNumber, fmtReportPurchaseMoney } from '#/views/report/shared/report-format';
import ReportSchemaElTable from '#/views/report/shared/components/report-schema-el-table.vue';

import { formatChipQuantity, type MedicalTechConsumableItemChip } from './medical-tech-workload-card-data';

defineOptions({ name: 'MedicalTechWorkloadStaffDetailDialog' });

interface Props {
  baseFilter: MedicalTechWorkloadQueryFilter;
  consumableDiscountAmountTotal?: number | string;
  consumableActualReceivedAmountTotal?: number | string;
  consumableItemChips?: MedicalTechConsumableItemChip[];
  consumableItemCount?: number;
  consumablePurchaseAmountTotal?: number | string | null;
  consumableSummaryRows: MedicalTechConsumableSummaryRowDto[];
  consumableSaleAmountTotal?: number | string;
  consumableTotalQuantity?: number | string;
  discountFeatureEnabled?: boolean;
  executionDiscountAmountTotal?: number | string;
  executionActualReceivedAmountTotal?: number | string;
  executionPurchaseAmountTotal?: number | string | null;
  executionSaleAmountTotal?: number | string;
  executionSummaryRows: MedicalTechExecutionSummaryRowDto[];
  executionTotalCount?: number;
  practitionerId: string;
  practitionerName: string;
}

const props = withDefaults(defineProps<Props>(), {
  consumableDiscountAmountTotal: 0,
  consumableActualReceivedAmountTotal: 0,
  consumableItemChips: () => [],
  consumableItemCount: 0,
  consumableSaleAmountTotal: 0,
  consumableTotalQuantity: 0,
  discountFeatureEnabled: false,
  executionDiscountAmountTotal: 0,
  executionActualReceivedAmountTotal: 0,
  executionPurchaseAmountTotal: null,
  executionSaleAmountTotal: 0,
  executionTotalCount: 0,
});
const visible = defineModel<boolean>({ default: false });

const mainTab = ref<MedicalTechMainTabCode>(MEDICAL_TECH_MAIN_TAB_EXECUTION);
const executionDetailRows = ref<MedicalTechExecutionDetailRowDto[]>([]);
const executionDetailTotal = ref(0);
const consumableDetailRows = ref<MedicalTechConsumableDetailRowDto[]>([]);
const consumableDetailTotal = ref(0);
const detailPage = reactive({ pageNo: 1, pageSize: 10 });

const showDiscount = computed(() => Boolean(props.discountFeatureEnabled));

const workloadMetrics = computed(() => {
  const rows = [
    { label: '处置次数', value: String(props.executionTotalCount ?? 0) },
    { label: '处置售价', value: fmtReportNumber(props.executionSaleAmountTotal, 2) },
    { label: '耗材项数', value: String(props.consumableItemCount ?? 0) },
    {
      label: '耗材总数量',
      value: fmtReportNumber(props.consumableTotalQuantity, 2),
    },
    {
      label: '耗材售价',
      value: fmtReportNumber(props.consumableSaleAmountTotal, 2),
      highlight: true,
    },
    {
      label: '耗材进价',
      value: fmtReportPurchaseMoney(props.consumablePurchaseAmountTotal),
    },
    {
      label: '售价合计',
      value: fmtReportNumber(
        Number(props.executionSaleAmountTotal ?? 0) + Number(props.consumableSaleAmountTotal ?? 0),
        2,
      ),
      highlight: true,
    },
  ];
  if (showDiscount.value) {
    rows.push({
      label: '优惠合计',
      value: fmtReportNumber(
        Number(props.executionDiscountAmountTotal ?? 0) +
          Number(props.consumableDiscountAmountTotal ?? 0),
        2,
      ),
      highlight: true,
    });
    rows.push({
      label: '实收合计',
      value: fmtReportNumber(
        Number(props.executionActualReceivedAmountTotal ?? 0) +
          Number(props.consumableActualReceivedAmountTotal ?? 0),
        2,
      ),
      highlight: true,
    });
  }
  return rows;
});

const hasExecutionBreakdown = computed(() => props.executionSummaryRows.length > 0);
const hasConsumableBreakdown = computed(
  () => (props.consumableItemChips?.length ?? 0) > 0 || props.consumableSummaryRows.length > 0,
);

const { run: runExecutionDetail, loading: executionDetailLoading } = useRequest(
  pageMedicalTechExecutionWorkloadDetailApi,
  {
    manual: true,
    onSuccess: (data) => {
      executionDetailRows.value = data?.rows ?? [];
      executionDetailTotal.value = Number(data?.total ?? 0);
    },
  },
);

const { run: runConsumableDetail, loading: consumableDetailLoading } = useRequest(
  pageMedicalTechConsumableWorkloadDetailApi,
  {
    manual: true,
    onSuccess: (data) => {
      consumableDetailRows.value = data?.rows ?? [];
      consumableDetailTotal.value = Number(data?.total ?? 0);
    },
  },
);

const { run: runExport, loading: exportLoading } = useRequest(exportMedicalTechWorkloadDetailApi, {
  manual: true,
});

const executionDetailColumns = computed<TableColumn[]>(() => {
  const columns: TableColumn[] = [
    { prop: 'itemName', label: '诊疗项目', minWidth: 180 },
    { prop: 'categoryDisplay', label: '类目', minWidth: 88 },
    { prop: 'generateSourceDisplay', label: '来源', minWidth: 80 },
    {
      prop: 'saleAmount',
      label: '售价',
      minWidth: 88,
      align: 'right',
      formatter: (row) => fmtReportNumber((row as MedicalTechExecutionDetailRowDto).saleAmount, 2),
    },
  ];
  if (showDiscount.value) {
    columns.push({
      prop: 'discountAmount',
      label: '优惠',
      minWidth: 88,
      align: 'right',
      formatter: (row) =>
        fmtReportNumber((row as MedicalTechExecutionDetailRowDto).discountAmount, 2),
    });
    columns.push({
      prop: 'actualReceivedAmount',
      label: '实收',
      minWidth: 88,
      align: 'right',
      formatter: (row) =>
        fmtReportNumber((row as MedicalTechExecutionDetailRowDto).actualReceivedAmount, 2),
    });
  }
  columns.push(
    {
      prop: 'purchaseAmount',
      label: '进价',
      minWidth: 88,
      align: 'right',
      formatter: (row) =>
        fmtReportPurchaseMoney((row as MedicalTechExecutionDetailRowDto).purchaseAmount),
    },
    { prop: 'recordedTime', label: '执行时间', minWidth: 150 },
    { prop: 'encounterBusNo', label: '就诊号', minWidth: 150 },
    { prop: 'patientName', label: '患者', minWidth: 88 },
  );
  return columns;
});

const consumableDetailColumns = computed<TableColumn[]>(() => {
  const columns: TableColumn[] = [
    { prop: 'deviceName', label: '耗材名称', minWidth: 180 },
    { prop: 'specText', label: '规格', minWidth: 96 },
    { prop: 'hvcmDisplay', label: '高/低值', minWidth: 80 },
    { prop: 'generateSourceDisplay', label: '来源', minWidth: 80 },
    { prop: 'businessTime', label: '业务时间', minWidth: 150 },
    {
      prop: 'quantity',
      label: '数量',
      minWidth: 72,
      align: 'right',
      formatter: (row) => fmtReportNumber((row as MedicalTechConsumableDetailRowDto).quantity, 2),
    },
    {
      prop: 'saleAmount',
      label: '售价',
      minWidth: 80,
      align: 'right',
      formatter: (row) => fmtReportNumber((row as MedicalTechConsumableDetailRowDto).saleAmount, 2),
    },
  ];
  if (showDiscount.value) {
    columns.push({
      prop: 'discountAmount',
      label: '优惠',
      minWidth: 80,
      align: 'right',
      formatter: (row) =>
        fmtReportNumber((row as MedicalTechConsumableDetailRowDto).discountAmount, 2),
    });
    columns.push({
      prop: 'actualReceivedAmount',
      label: '实收',
      minWidth: 80,
      align: 'right',
      formatter: (row) =>
        fmtReportNumber((row as MedicalTechConsumableDetailRowDto).actualReceivedAmount, 2),
    });
  }
  columns.push(
    {
      prop: 'purchaseAmount',
      label: '进价',
      minWidth: 80,
      align: 'right',
      formatter: (row) =>
        fmtReportPurchaseMoney((row as MedicalTechConsumableDetailRowDto).purchaseAmount),
    },
    { prop: 'unitCodeLabel', label: '单位', minWidth: 56 },
    { prop: 'encounterBusNo', label: '就诊号', minWidth: 150 },
    { prop: 'patientName', label: '患者', minWidth: 88 },
  );
  return columns;
});

/** 组装带医技人员 id 的明细查询条件。 */
function buildStaffDetailFilter() {
  return {
    ...props.baseFilter,
    practitionerId: preserveApiIdForRequest(props.practitionerId),
  };
}

/** 拉取当前主 Tab 明细分页。 */
async function loadDetailPage() {
  const filter = buildStaffDetailFilter();
  if (mainTab.value === MEDICAL_TECH_MAIN_TAB_EXECUTION) {
    await runExecutionDetail({
      ...filter,
      pageNo: detailPage.pageNo,
      pageSize: detailPage.pageSize,
    });
    return;
  }
  await runConsumableDetail({
    ...filter,
    pageNo: detailPage.pageNo,
    pageSize: detailPage.pageSize,
  });
}

/** 导出当前主 Tab 明细 Excel（列清单与当前表明细列一致）。 */
async function handleExportDetail() {
  const sourceColumns =
    mainTab.value === MEDICAL_TECH_MAIN_TAB_EXECUTION
      ? executionDetailColumns.value
      : consumableDetailColumns.value;
  // TableColumn.prop → Excel 导出行 field；执行时间/业务时间走 Text 别名
  const exportColumns = buildExcelExportColumns(
    sourceColumns
      .filter((col) => Boolean(col.prop))
      .map((col) => ({
        field: String(col.prop),
        title: String(col.label ?? col.prop),
      })),
    {
      fieldAliases: {
        recordedTime: 'recordedTimeText',
        businessTime: 'businessTimeText',
      },
    },
  );
  const data = await runExport({
    ...buildStaffDetailFilter(),
    mainTabCode: mainTab.value,
    exportColumns,
  });
  if (!data?.fileBytes?.trim()) {
    ElMessage.warning('当前条件下无明细可导出');
    return;
  }
  const tabLabel = mainTab.value === MEDICAL_TECH_MAIN_TAB_EXECUTION ? '诊疗执行' : '耗材使用';
  downloadBinaryExportFile(
    data,
    data.fileName ?? `${props.practitionerName}_医技工作量_${tabLabel}.xlsx`,
  );
  if (data.truncated) {
    ElMessage.warning('导出数据已触达行数上限');
  } else {
    ElMessage.success(`导出成功，共 ${data.exportedRowCount ?? 0} 行`);
  }
}

/** 主 Tab 切换后重置分页并重新拉取。 */
function handleMainTabChange() {
  detailPage.pageNo = 1;
  void loadDetailPage();
}

/** 明细翻页。 */
function handleCurrentPageChange(page: number) {
  detailPage.pageNo = page;
  void loadDetailPage();
}

/** 明细每页条数变更。 */
function handlePageSizeChange(size: number) {
  detailPage.pageSize = size;
  detailPage.pageNo = 1;
  void loadDetailPage();
}

const detailLoading = computed(
  () =>
    (mainTab.value === MEDICAL_TECH_MAIN_TAB_EXECUTION && executionDetailLoading.value) ||
    (mainTab.value === MEDICAL_TECH_MAIN_TAB_CONSUMABLE && consumableDetailLoading.value),
);

watch(
  () => [visible.value, props.practitionerId] as const,
  ([open]) => {
    // 关闭：清空态，避免下次闪旧数据
    if (!open) {
      executionDetailRows.value = [];
      executionDetailTotal.value = 0;
      consumableDetailRows.value = [];
      consumableDetailTotal.value = 0;
      detailPage.pageNo = 1;
      mainTab.value = MEDICAL_TECH_MAIN_TAB_EXECUTION;
      return;
    }
    // 打开或切换医技人员：须拉当前 Tab 明细（含首次挂载时 visible 已为 true 的场景）
    detailPage.pageNo = 1;
    void loadDetailPage();
  },
  // immediate：父级 v-if 首次挂载时 model 可能已是 true，无 change 也要加载
  { immediate: true },
);
</script>

<template>
  <AppDialog
    v-model="visible"
    :title="`${practitionerName} · 工作量明细`"
    width="1280px"
    top="2vh"
    destroy-on-close
    class="medical-tech-workload-staff-detail-dialog"
  >
    <div
      v-loading="detailLoading"
      element-loading-text="加载明细中..."
      class="medical-tech-workload-staff-detail"
    >
      <div class="medical-tech-workload-staff-detail__summary-card">
        <div class="medical-tech-workload-staff-detail__metrics">
          <div
            v-for="item in workloadMetrics"
            :key="item.label"
            class="medical-tech-workload-staff-detail__metric"
          >
            <span class="medical-tech-workload-staff-detail__metric-label">{{ item.label }}</span>
            <span
              class="medical-tech-workload-staff-detail__metric-value"
              :class="{ 'medical-tech-workload-staff-detail__metric-value--highlight': item.highlight }"
            >
              {{ item.value }}
            </span>
          </div>
        </div>
      </div>

      <div
        v-if="hasExecutionBreakdown || hasConsumableBreakdown"
        class="medical-tech-workload-staff-detail__breakdown"
      >
        <div v-if="hasExecutionBreakdown" class="medical-tech-workload-staff-detail__breakdown-row">
          <span class="medical-tech-workload-staff-detail__breakdown-label">诊疗类目</span>
          <template v-for="(row, index) in executionSummaryRows" :key="row.categoryEnum">
            <span v-if="index > 0" class="medical-tech-workload-staff-detail__breakdown-sep">·</span>
            <span>{{ row.categoryDisplay }} {{ row.executionCount ?? 0 }} 次</span>
          </template>
        </div>
        <div v-if="hasConsumableBreakdown" class="medical-tech-workload-staff-detail__breakdown-row">
          <span class="medical-tech-workload-staff-detail__breakdown-label">耗材明细</span>
          <template v-if="(consumableItemChips?.length ?? 0) > 0">
            <template v-for="(chip, index) in consumableItemChips" :key="chip.key">
              <span v-if="index > 0" class="medical-tech-workload-staff-detail__breakdown-sep">·</span>
              <span>{{ chip.label }} {{ formatChipQuantity(chip.quantity) }}</span>
            </template>
          </template>
          <template v-else>
            <template v-for="(row, index) in consumableSummaryRows" :key="row.hvcmDisplay">
              <span v-if="index > 0" class="medical-tech-workload-staff-detail__breakdown-sep">·</span>
              <span>{{ row.hvcmDisplay }} {{ fmtReportNumber(row.quantityTotal, 2) }}</span>
            </template>
          </template>
        </div>
      </div>

      <div class="medical-tech-workload-staff-detail__detail-section">
        <div class="medical-tech-workload-staff-detail__detail-head">
          <SectionTitle title="明细" />
          <ElButton :icon="Download" :loading="exportLoading" @click="handleExportDetail">
            导出明细
          </ElButton>
        </div>

        <div class="medical-tech-workload-staff-detail__table-wrap">
          <ElTabs
            v-model="mainTab"
            class="medical-tech-workload-staff-detail__tabs"
            @tab-change="handleMainTabChange"
          >
            <ElTabPane label="诊疗执行" :name="MEDICAL_TECH_MAIN_TAB_EXECUTION">
              <ReportSchemaElTable
                :data="executionDetailRows"
                :loading="executionDetailLoading"
                :columns="executionDetailColumns"
                height="100%"
                row-key="procedureId"
              />
            </ElTabPane>
            <ElTabPane label="耗材使用" :name="MEDICAL_TECH_MAIN_TAB_CONSUMABLE">
              <ReportSchemaElTable
                :data="consumableDetailRows"
                :loading="consumableDetailLoading"
                :columns="consumableDetailColumns"
                height="100%"
                row-key="dispenseId"
              />
            </ElTabPane>
          </ElTabs>
        </div>

        <div class="medical-tech-workload-staff-detail__pager">
          <ElPagination
            :current-page="detailPage.pageNo"
            :page-size="detailPage.pageSize"
            :page-sizes="[10, 20, 50]"
            :total="
              mainTab === MEDICAL_TECH_MAIN_TAB_EXECUTION ? executionDetailTotal : consumableDetailTotal
            "
            background
            layout="total, sizes, prev, pager, next"
            @size-change="handlePageSizeChange"
            @current-change="handleCurrentPageChange"
          />
        </div>
      </div>
    </div>
  </AppDialog>
</template>

<style scoped>
.medical-tech-workload-staff-detail {
  display: flex;
  height: 100%;
  min-height: 0;
  flex: 1;
  flex-direction: column;
  gap: 16px;
}

.medical-tech-workload-staff-detail__summary-card {
  flex-shrink: 0;
  padding: 14px 16px 16px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 10px;
  background: #fff;
  box-shadow: 0 1px 3px rgb(15 23 42 / 5%);
}

.medical-tech-workload-staff-detail__metrics {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px 16px;
}

.medical-tech-workload-staff-detail__metric {
  display: flex;
  min-width: 0;
  flex-direction: column;
  gap: 4px;
}

.medical-tech-workload-staff-detail__metric-label {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.medical-tech-workload-staff-detail__metric-value {
  font-size: 16px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  color: var(--el-text-color-primary);
}

.medical-tech-workload-staff-detail__metric-value--highlight {
  color: var(--el-color-primary);
}

.medical-tech-workload-staff-detail__breakdown {
  flex-shrink: 0;
  display: flex;
  flex-direction: column;
  gap: 6px;
  font-size: 13px;
  line-height: 1.5;
  color: var(--el-text-color-regular);
}

.medical-tech-workload-staff-detail__breakdown-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 4px;
}

.medical-tech-workload-staff-detail__breakdown-label {
  margin-right: 4px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.medical-tech-workload-staff-detail__breakdown-sep {
  color: var(--el-text-color-placeholder);
}

.medical-tech-workload-staff-detail__detail-section {
  display: flex;
  min-height: 0;
  flex: 1;
  flex-direction: column;
  gap: 10px;
}

.medical-tech-workload-staff-detail__detail-head {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

/* 明细表吃满汇总下方剩余高度，分页贴底 */
.medical-tech-workload-staff-detail__table-wrap {
  display: flex;
  min-height: 0;
  flex: 1 1 auto;
  flex-direction: column;
  overflow: auto;
}

.medical-tech-workload-staff-detail__tabs {
  display: flex;
  height: 100%;
  min-height: 280px;
  flex: 1;
  flex-direction: column;
}

.medical-tech-workload-staff-detail__tabs :deep(.el-tabs__header) {
  flex-shrink: 0;
  margin-bottom: 8px;
}

.medical-tech-workload-staff-detail__tabs :deep(.el-tabs__content) {
  flex: 1;
  min-height: 0;
  overflow: hidden;
}

.medical-tech-workload-staff-detail__tabs :deep(.el-tabs__body),
.medical-tech-workload-staff-detail__tabs :deep(.el-tab-pane) {
  display: flex;
  height: 100%;
  min-height: 0;
  flex-direction: column;
}

.medical-tech-workload-staff-detail__tabs :deep(.el-tab-pane) > * {
  flex: 1 1 auto;
  min-height: 0;
}

.medical-tech-workload-staff-detail__pager {
  display: flex;
  flex-shrink: 0;
  justify-content: flex-end;
}
</style>

<style>
/* 弹窗定高，下方空白留给明细表撑开（对齐医生工作量明细弹窗体感） */
.medical-tech-workload-staff-detail-dialog.el-dialog {
  display: flex;
  width: min(1280px, 96vw) !important;
  max-width: 96vw;
  height: calc(100vh - 48px) !important;
  max-height: calc(100vh - 48px);
  margin-bottom: 0;
  flex-direction: column;
  overflow: hidden;
}

.medical-tech-workload-staff-detail-dialog .el-dialog__header {
  flex-shrink: 0;
}

.medical-tech-workload-staff-detail-dialog .el-dialog__body {
  display: flex;
  min-height: 0;
  flex: 1 1 auto;
  flex-direction: column;
  padding-top: 8px;
  overflow: hidden;
}

.medical-tech-workload-staff-detail-dialog .el-dialog__body > .medical-tech-workload-staff-detail {
  flex: 1;
  min-height: 0;
  height: 100%;
}
</style>
