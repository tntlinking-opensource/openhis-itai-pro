<!--
  门住结算记录统计（AS-RPT-018）：结算时间窗；科室/费用性质/人员类别多选；医生、患者关键字；按就诊组分页。
  reportScope 由门/住入口固定为 AMB|IMP。
-->
<script setup lang="ts">
import type {
  LoadSettlementRecordReportPageInitResponse,
  SettlementRecordReportAmountBlockDto,
  SettlementRecordReportRowDto,
  SettlementReportScope,
} from '#/api/report/settlement-record';
import type { ApiOptionItem } from '#/types/api-response';
import type { ReportPrintColumnDef } from '#/utils/print/print-report-list';
import type { ReportSummaryItem } from '#/views/report/shared/components/report-page-footer.vue';

import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue';

import { Page } from '@zxplat/common-ui';

import dayjs from 'dayjs';
import { Download, Refresh } from '@element-plus/icons-vue';
import {
  ElButton,
  ElDatePicker,
  ElFormItem,
  ElInput,
  ElMessage,
  ElOption,
  ElSelect,
  ElTableColumn,
} from 'element-plus';

import {
  REPORT_SCOPE_IMP,
  ROW_KIND_SUBTOTAL,
  exportSettlementRecordReportApi,
  loadSettlementRecordReportPageInitApi,
  pageSettlementRecordReportApi,
} from '#/api/report/settlement-record';
import { useRequest } from '#/hooks/use-request';
import { buildExcelExportColumns } from '#/utils/export/build-excel-export-columns';
import { downloadBinaryExportFile } from '#/utils/export/download-binary-export';
import {
  REPORT_QUERY_CONTROL,
  REPORT_QUERY_CONTROL_DATERANGE,
  ReportElTable,
  ReportListPageLayout,
  ReportListToolbar,
  ReportPageFooter,
  ReportQueryBar,
  ReportTableScroll,
} from '#/views/report/shared';
import {
  buildReportDateTimeRangeShortcuts,
  normalizeReportDateTime,
  toReportApiDateTimeRangePrecise,
} from '#/views/report/shared/report-date-range-shortcuts';
import { optionDtosToSelectItems } from '#/views/report/shared/report-format';

const props = defineProps<{
  /** 报表范围：AMB 门诊 / IMP 住院 */
  reportScope: SettlementReportScope;
  /** 页面标题 */
  pageTitle: string;
  /** 导出默认文件名 */
  exportFileLabel: string;
}>();

defineOptions({ name: 'SettlementRecordReportPage' });

interface QueryState {
  pageNo: number;
  pageSize: number;
  dateFrom: string;
  dateTo: string;
  /** 科室多选 */
  organizationIds: string[];
  practitionerId?: string;
  patientKeyword?: string;
  /** 费用性质多选：自费 / 省医保 / 市医保 */
  contractCategories: string[];
  /** 人员类别多选：职工 / 居民 */
  insutypeGroups: string[];
}

interface AmountColumnDef extends ReportPrintColumnDef {
  minWidth?: number;
}

/**
 * 默认结算时间窗：近一个月（前端组装，不读 init.defaultDate*）。
 * 止日固定落在 23:59:59，避免 datetimerange 落到 00:00:00 漏掉当天结算。
 */
function buildDefaultDateWindow(): { dateFrom: string; dateTo: string } {
  const today = dayjs();
  return {
    dateFrom: today.subtract(1, 'month').startOf('day').format('YYYY-MM-DD HH:mm:ss'),
    dateTo: today.endOf('day').format('YYYY-MM-DD HH:mm:ss'),
  };
}

/**
 * 止日若落到当天 00:00:00，收口为 23:59:59（与 default-time / 全日窗口径一致）。
 */
function coerceReportDateToEndOfDay(value?: string): string {
  const text = String(value ?? '').trim();
  if (!text) {
    return '';
  }
  const normalized = normalizeReportDateTime(text, 'end') || text;
  // 日历点选常落 00:00:00：按全日窗抬到当日最后一秒
  if (normalized.endsWith(' 00:00:00')) {
    return `${normalized.slice(0, 10)} 23:59:59`;
  }
  return normalized;
}

/** 人员/就诊/结算基础列 */
const BASE_COLUMNS: ReportPrintColumnDef[] = [
  { field: 'encounterBusNo', title: '门诊号/住院号', align: 'center', widthWeight: 1.2, minWidth: 130 },
  { field: 'patientName', title: '姓名', align: 'center', widthWeight: 0.9, minWidth: 88 },
  { field: 'genderText', title: '性别', align: 'center', widthWeight: 0.6, minWidth: 56 },
  { field: 'ageText', title: '年龄', align: 'center', widthWeight: 0.7, minWidth: 64 },
  { field: 'idCardNo', title: '身份证号', align: 'center', widthWeight: 1.4, minWidth: 160 },
  { field: 'phone', title: '电话', align: 'center', widthWeight: 1, minWidth: 110 },
  { field: 'organizationName', title: '科室', align: 'center', widthWeight: 1, minWidth: 100 },
  { field: 'doctorName', title: '医生', align: 'center', widthWeight: 0.9, minWidth: 88 },
  { field: 'feeNatureDisplay', title: '费用性质', align: 'center', widthWeight: 1, minWidth: 100 },
  { field: 'personnelTypeDisplay', title: '人员类别', align: 'center', widthWeight: 0.8, minWidth: 80 },
  { field: 'diagnosisText', title: '诊断', align: 'center', widthWeight: 1.4, minWidth: 140 },
];

/** 门诊时间列 */
const AMB_TIME_COLUMNS: ReportPrintColumnDef[] = [
  { field: 'visitStartTime', title: '就诊时间', align: 'center', widthWeight: 1.2, minWidth: 160 },
  { field: 'settlementTime', title: '结算时间', align: 'center', widthWeight: 1.2, minWidth: 160 },
];

/** 住院时间列 */
const IMP_TIME_COLUMNS: ReportPrintColumnDef[] = [
  { field: 'admissionTime', title: '入院时间', align: 'center', widthWeight: 1.2, minWidth: 160 },
  { field: 'dischargeTime', title: '出院时间', align: 'center', widthWeight: 1.2, minWidth: 160 },
  { field: 'settlementTime', title: '结算时间', align: 'center', widthWeight: 1.2, minWidth: 160 },
];

/** 金额列（居右） */
const AMOUNT_COLUMNS: AmountColumnDef[] = [
  { field: 'westernMedicineAmount', title: '西药费', align: 'right', widthWeight: 0.9, minWidth: 88 },
  { field: 'chinesePatentMedicineAmount', title: '中成药', align: 'right', widthWeight: 0.9, minWidth: 88 },
  { field: 'chineseHerbalMedicineAmount', title: '中草药', align: 'right', widthWeight: 0.9, minWidth: 88 },
  { field: 'examinationAmount', title: '检查费', align: 'right', widthWeight: 0.9, minWidth: 88 },
  { field: 'laboratoryAmount', title: '化验费', align: 'right', widthWeight: 0.9, minWidth: 88 },
  { field: 'treatmentAmount', title: '治疗费', align: 'right', widthWeight: 0.9, minWidth: 88 },
  { field: 'diagnosisFeeAmount', title: '诊查费', align: 'right', widthWeight: 0.9, minWidth: 88 },
  { field: 'totalCostAmount', title: '费用合计', align: 'right', widthWeight: 1, minWidth: 96 },
  { field: 'insuranceFundAmount', title: '统筹', align: 'right', widthWeight: 0.9, minWidth: 88 },
  { field: 'insuranceAccountAmount', title: '账户', align: 'right', widthWeight: 0.9, minWidth: 88 },
  { field: 'cashPayAmount', title: '现金', align: 'right', widthWeight: 0.9, minWidth: 88 },
  { field: 'discountAmount', title: '优惠', align: 'right', widthWeight: 0.9, minWidth: 88 },
];

const IMP_EXTRA_AMOUNT: AmountColumnDef[] = [
  { field: 'depositAmount', title: '预交金', align: 'right', widthWeight: 0.9, minWidth: 88 },
];

const organizationOptions = ref<ApiOptionItem[]>([]);
const practitionerOptions = ref<ApiOptionItem[]>([]);
const contractCategoryOptions = ref<ApiOptionItem[]>([]);
const insutypeGroupOptions = ref<ApiOptionItem[]>([]);
const rows = ref<SettlementRecordReportRowDto[]>([]);
const total = ref(0);
/** 当前筛选全窗结算行金额合计（后端 footer；不含小计伪行重复加） */
const pageFooter = ref<SettlementRecordReportAmountBlockDto | undefined>();
const tableScrollRef = ref<InstanceType<typeof ReportTableScroll> | null>(null);

const queryParams = reactive<QueryState>({
  pageNo: 1,
  pageSize: 20,
  dateFrom: '',
  dateTo: '',
  organizationIds: [],
  contractCategories: [],
  insutypeGroups: [],
});

const dateRangeShortcuts = buildReportDateTimeRangeShortcuts();
/** 日历点选日期时默认起 00:00:00、止 23:59:59（快捷项已自带时分秒）。 */
const dateTimeDefaultTime: [Date, Date] = [
  new Date(2000, 0, 1, 0, 0, 0),
  new Date(2000, 0, 1, 23, 59, 59),
];

const tableColumns = computed(() => {
  const timeCols =
    props.reportScope === REPORT_SCOPE_IMP ? IMP_TIME_COLUMNS : AMB_TIME_COLUMNS;
  const amountCols =
    props.reportScope === REPORT_SCOPE_IMP
      ? [...AMOUNT_COLUMNS, ...IMP_EXTRA_AMOUNT]
      : AMOUNT_COLUMNS;
  return [...BASE_COLUMNS, ...timeCols, ...amountCols];
});

const businessDateTimeRange = computed({
  get() {
    const start = normalizeReportDateTime(queryParams.dateFrom, 'start');
    const end = coerceReportDateToEndOfDay(queryParams.dateTo);
    if (start && end) {
      return [start, end] as [string, string];
    }
    return null;
  },
  set(value: [string, string] | null) {
    queryParams.dateFrom = value?.[0]
      ? normalizeReportDateTime(value[0], 'start') || ''
      : '';
    queryParams.dateTo = value?.[1] ? coerceReportDateToEndOfDay(value[1]) : '';
  },
});

const queryBarModel = computed(() => queryParams as Record<string, unknown>);

const { run: runInit, loading: initLoading } = useRequest(
  () => loadSettlementRecordReportPageInitApi({ reportScope: props.reportScope }),
  {
    manual: true,
    onSuccess: (data: LoadSettlementRecordReportPageInitResponse) => {
      organizationOptions.value = optionDtosToSelectItems(data?.organizationOptions);
      practitionerOptions.value = optionDtosToSelectItems(data?.practitionerOptions);
      contractCategoryOptions.value = optionDtosToSelectItems(data?.contractCategoryOptions);
      insutypeGroupOptions.value = optionDtosToSelectItems(data?.insutypeGroupOptions);
      const window = buildDefaultDateWindow();
      queryParams.dateFrom = window.dateFrom;
      queryParams.dateTo = window.dateTo;
      if (data?.defaultPageSize && data.defaultPageSize > 0) {
        queryParams.pageSize = data.defaultPageSize;
      }
    },
  },
);

const { run: runPage, loading: pageLoading } = useRequest(pageSettlementRecordReportApi, {
  manual: true,
  onSuccess: (data) => {
    rows.value = data?.content ?? [];
    total.value = Number(data?.totalCount ?? 0);
    pageFooter.value = data?.footer;
  },
});

/**
 * 页脚摘要：费用合计（当前筛选全窗）/ 统筹 / 账户 / 现金 / 预交金 / 优惠。
 * 预交金 = DEPOSIT_OFFSET，与现金分列合计。
 */
const footerSummaryItems = computed((): ReportSummaryItem[] => {
  const footer = pageFooter.value;
  const items: ReportSummaryItem[] = [
    {
      label: '费用合计',
      value: formatAmountCell(footer?.totalCostAmount),
      prefix: '¥',
      primary: true,
    },
    {
      label: '统筹',
      value: formatAmountCell(footer?.insuranceFundAmount),
      prefix: '¥',
    },
    {
      label: '账户',
      value: formatAmountCell(footer?.insuranceAccountAmount),
      prefix: '¥',
    },
    {
      label: '现金',
      value: formatAmountCell(footer?.cashPayAmount),
      prefix: '¥',
    },
  ];
  // 住院：预交金单独合计（DEPOSIT_OFFSET），插在现金后、优惠前
  if (props.reportScope === REPORT_SCOPE_IMP) {
    items.push({
      label: '预交金',
      value: formatAmountCell(footer?.depositAmount),
      prefix: '¥',
    });
  }
  items.push({
    label: '优惠',
    value: formatAmountCell(footer?.discountAmount),
    prefix: '¥',
  });
  return items;
});

const { run: runExport, loading: exportLoading } = useRequest(exportSettlementRecordReportApi, {
  manual: true,
  onSuccess: (data) => {
    downloadBinaryExportFile(data, props.exportFileLabel);
    const rowCount = data.rowCount ?? data.exportedRowCount ?? 0;
    if (data.truncated) {
      ElMessage.warning(`导出已截断，仅导出前 ${rowCount} 行（已达上限）`);
      return;
    }
    ElMessage.success(`导出成功，共 ${rowCount} 行`);
  },
});

const tableLoading = computed(() => initLoading.value || pageLoading.value || exportLoading.value);

/** 下拉 OptionDto → ElOption 结构。 */
function toSelectOptions(items: ApiOptionItem[]) {
  return items.map((item) => ({
    label: String(item.label ?? ''),
    value: String(item.value ?? ''),
  }));
}

/** 空单元格展示为破折号。 */
function formatTextCell(value: unknown): string {
  const text = String(value ?? '').trim();
  return text || '—';
}

/** 金额列展示。 */
function formatAmountCell(value: unknown): string {
  if (value === null || value === undefined || value === '') {
    return '—';
  }
  return String(value);
}

/** 是否小计行。 */
function isSubtotalRow(row: SettlementRecordReportRowDto): boolean {
  return row.rowKind === ROW_KIND_SUBTOTAL;
}

/** 表格行主键。 */
function resolveRowKey(row: SettlementRecordReportRowDto) {
  if (row.rowKind === ROW_KIND_SUBTOTAL) {
    return `sub-${row.encounterId ?? ''}-${row.settlementTime ?? ''}`;
  }
  return String(row.paymentId ?? `${row.encounterBusNo ?? ''}|${row.settlementTime ?? ''}`);
}

/** 行样式：小计行弱化。 */
function resolveRowClassName({ row }: { row: SettlementRecordReportRowDto }) {
  if (isSubtotalRow(row)) {
    return 'settlement-record-subtotal-row';
  }
  return '';
}

/** 组装查询/导出筛选；失败返回 null。 */
function buildFilterPayload() {
  const range = toReportApiDateTimeRangePrecise(queryParams.dateFrom, queryParams.dateTo);
  if (!range.start || !range.end) {
    ElMessage.warning('请选择结算时间范围');
    return null;
  }
  // 查询/导出统一把止日 00:00:00 抬到 23:59:59，避免漏当天结算
  const dateTo = coerceReportDateToEndOfDay(range.end);
  const practitionerId = String(queryParams.practitionerId ?? '').trim() || undefined;
  const patientKeyword = String(queryParams.patientKeyword ?? '').trim() || undefined;
  const organizationIds = (queryParams.organizationIds ?? [])
    .map((id) => String(id ?? '').trim())
    .filter(Boolean);
  const contractCategories = (queryParams.contractCategories ?? [])
    .map((code) => String(code ?? '').trim())
    .filter(Boolean);
  const insutypeGroups = (queryParams.insutypeGroups ?? [])
    .map((code) => String(code ?? '').trim())
    .filter(Boolean);
  return {
    reportScope: props.reportScope,
    dateFrom: range.start,
    dateTo,
    organizationIds: organizationIds.length > 0 ? organizationIds : undefined,
    practitionerId,
    patientKeyword,
    contractCategories: contractCategories.length > 0 ? contractCategories : undefined,
    insutypeGroups: insutypeGroups.length > 0 ? insutypeGroups : undefined,
  };
}

/** 拉取分页数据。 */
async function getList() {
  const filters = buildFilterPayload();
  if (!filters) {
    return;
  }
  await runPage({
    ...filters,
    pageNo: queryParams.pageNo,
    pageSize: queryParams.pageSize,
  });
  await nextTick();
  tableScrollRef.value?.updateTableHeight();
}

/** 筛选变更回第 1 页查询。 */
function handleQuery() {
  queryParams.pageNo = 1;
  void getList();
}

/** 重置为默认近一个月。 */
function handleReset() {
  queryParams.organizationIds = [];
  queryParams.practitionerId = undefined;
  queryParams.patientKeyword = undefined;
  queryParams.contractCategories = [];
  queryParams.insutypeGroups = [];
  const window = buildDefaultDateWindow();
  queryParams.dateFrom = window.dateFrom;
  queryParams.dateTo = window.dateTo;
  queryParams.pageNo = 1;
  void getList();
}

/** 导出 Excel：与列表同列（含医生/诊断/诊查费归并后金额），另带头序号。 */
async function handleExport() {
  const filters = buildFilterPayload();
  if (!filters) {
    return;
  }
  const exportColumnDefs: ReportPrintColumnDef[] = [
    { field: 'seqNo', title: '序号', align: 'center', widthWeight: 0.5, minWidth: 56 },
    ...tableColumns.value,
  ];
  await runExport({
    ...filters,
    exportColumns: buildExcelExportColumns(exportColumnDefs),
  });
}

/** 翻页。 */
function handleCurrentPageChange(pageNo: number) {
  queryParams.pageNo = pageNo;
  void getList();
}

/** 改页大小。 */
function handlePageSizeChange(pageSize: number) {
  queryParams.pageSize = pageSize;
  queryParams.pageNo = 1;
  void getList();
}

watch(
  () => props.reportScope,
  () => {
    void runInit().then(() => getList());
  },
);

onMounted(async () => {
  try {
    await runInit();
    await getList();
  } catch {
    // init 失败时不自动查询
  }
});
</script>

<template>
  <Page auto-content-height content-class="!overflow-hidden flex h-full min-h-0 flex-col !p-0">
    <ReportListPageLayout>
      <template #query>
        <ReportQueryBar :model="queryBarModel">
          <template #fields>
            <ElFormItem label="结算时间">
              <ElDatePicker
                v-model="businessDateTimeRange"
                type="datetimerange"
                unlink-panels
                :class="[REPORT_QUERY_CONTROL, REPORT_QUERY_CONTROL_DATERANGE]"
                range-separator="至"
                start-placeholder="开始"
                end-placeholder="结束"
                value-format="YYYY-MM-DD HH:mm:ss"
                :clearable="false"
                :shortcuts="dateRangeShortcuts"
                :default-time="dateTimeDefaultTime"
                @change="handleQuery"
              />
            </ElFormItem>
            <ElFormItem label="科室">
              <ElSelect
                v-model="queryParams.organizationIds"
                :class="REPORT_QUERY_CONTROL"
                multiple
                clearable
                collapse-tags
                collapse-tags-tooltip
                filterable
                placeholder="全部"
                @change="handleQuery"
                @clear="handleQuery"
              >
                <ElOption
                  v-for="opt in toSelectOptions(organizationOptions)"
                  :key="opt.value"
                  :label="opt.label"
                  :value="opt.value"
                />
              </ElSelect>
            </ElFormItem>
            <ElFormItem label="医生">
              <ElSelect
                v-model="queryParams.practitionerId"
                :class="REPORT_QUERY_CONTROL"
                clearable
                filterable
                placeholder="全部"
                @change="handleQuery"
                @clear="handleQuery"
              >
                <ElOption
                  v-for="opt in toSelectOptions(practitionerOptions)"
                  :key="opt.value"
                  :label="opt.label"
                  :value="opt.value"
                />
              </ElSelect>
            </ElFormItem>
            <ElFormItem label="费用性质">
              <ElSelect
                v-model="queryParams.contractCategories"
                :class="REPORT_QUERY_CONTROL"
                multiple
                clearable
                collapse-tags
                collapse-tags-tooltip
                filterable
                placeholder="全部"
                @change="handleQuery"
                @clear="handleQuery"
              >
                <ElOption
                  v-for="opt in toSelectOptions(contractCategoryOptions)"
                  :key="opt.value"
                  :label="opt.label"
                  :value="opt.value"
                />
              </ElSelect>
            </ElFormItem>
            <ElFormItem label="人员类别">
              <ElSelect
                v-model="queryParams.insutypeGroups"
                :class="REPORT_QUERY_CONTROL"
                multiple
                clearable
                collapse-tags
                collapse-tags-tooltip
                filterable
                placeholder="全部"
                @change="handleQuery"
                @clear="handleQuery"
              >
                <ElOption
                  v-for="opt in toSelectOptions(insutypeGroupOptions)"
                  :key="opt.value"
                  :label="opt.label"
                  :value="opt.value"
                />
              </ElSelect>
            </ElFormItem>
            <ElFormItem label="患者">
              <ElInput
                v-model="queryParams.patientKeyword"
                :class="REPORT_QUERY_CONTROL"
                clearable
                placeholder="姓名/拼音/门诊住院号"
                @keyup.enter="handleQuery"
                @clear="handleQuery"
              />
            </ElFormItem>
          </template>
          <template #actions>
            <ElButton :icon="Refresh" :disabled="tableLoading" @click="handleReset">重置</ElButton>
          </template>
        </ReportQueryBar>
      </template>

      <template #toolbar>
        <ReportListToolbar :title="pageTitle" :total="total">
          <template #actions>
            <ElButton plain :icon="Download" :loading="exportLoading" @click="handleExport">
              导出
            </ElButton>
          </template>
        </ReportListToolbar>
      </template>

      <template #table>
        <ReportTableScroll ref="tableScrollRef">
          <template #default="{ tableHeight }">
            <ReportElTable
              :data="rows"
              :loading="tableLoading"
              :height="tableHeight"
              :row-key="resolveRowKey"
              :row-class-name="resolveRowClassName"
              border
              stripe
            >
              <ElTableColumn
                prop="seqNo"
                label="序号"
                width="56"
                align="center"
                header-align="center"
              />
              <ElTableColumn
                v-for="col in tableColumns"
                :key="col.field"
                :prop="col.field"
                :label="col.title"
                :align="col.align ?? 'center'"
                header-align="center"
                :min-width="col.minWidth ?? 110"
                show-overflow-tooltip
              >
                <template #default="{ row }">
                  <span v-if="col.align === 'right'">
                    {{ formatAmountCell(row[col.field as keyof SettlementRecordReportRowDto]) }}
                  </span>
                  <span v-else>
                    {{ formatTextCell(row[col.field as keyof SettlementRecordReportRowDto]) }}
                  </span>
                </template>
              </ElTableColumn>
            </ReportElTable>
          </template>
        </ReportTableScroll>
      </template>

      <template #footer>
        <ReportPageFooter
          :summary-items="footerSummaryItems"
          :current-page="queryParams.pageNo"
          :page-size="queryParams.pageSize"
          :total="total"
          @size-change="handlePageSizeChange"
          @current-change="handleCurrentPageChange"
        />
      </template>
    </ReportListPageLayout>
  </Page>
</template>

<style scoped>
:deep(.settlement-record-subtotal-row) {
  color: var(--el-text-color-secondary);
  font-weight: 500;
}
</style>
