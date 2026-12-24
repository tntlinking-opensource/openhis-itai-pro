<!--
  报表中心 · 皮试记录（AS-RPT-017）：门诊/住院、阴阳性、皮试时间窗、患者关键字；查询与导出。
  路由：/report/skin-test-record · 菜单文案「皮试记录」
-->
<script setup lang="ts">
import type {
  LoadSkinTestRecordReportPageInitResponse,
  SkinTestRecordReportRowDto,
} from '#/api/report/skin-test-record';
import type { ApiOptionItem } from '#/types/api-response';
import type { ReportPrintColumnDef } from '#/utils/print/print-report-list';

import { computed, nextTick, onMounted, reactive, ref } from 'vue';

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
  CLINICAL_STATUS_ALL,
  ENCOUNTER_SCOPE_ALL,
  exportSkinTestRecordReportApi,
  loadSkinTestRecordReportPageInitApi,
  pageSkinTestRecordReportApi,
} from '#/api/report/skin-test-record';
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

defineOptions({ name: 'SkinTestRecordReport' });

/**
 * 默认皮试时间窗：近一个月（今日往前 1 自然月 00:00:00～今日 23:59:59）。
 * 日期筛选以前端为准，不读后端 init 的 defaultDate*。
 */
function buildDefaultDateWindow(): { dateFrom: string; dateTo: string } {
  const today = dayjs();
  return {
    dateFrom: today.subtract(1, 'month').startOf('day').format('YYYY-MM-DD HH:mm:ss'),
    dateTo: today.endOf('day').format('YYYY-MM-DD HH:mm:ss'),
  };
}

interface QueryState {
  pageNo: number;
  pageSize: number;
  dateFrom: string;
  dateTo: string;
  encounterScope: string;
  clinicalStatusCode: string;
  patientKeyword?: string;
}

const PAGE_TITLE = '皮试记录';

interface SkinTestColumnDef extends ReportPrintColumnDef {
  /** 列最小宽度（px）；药品名加宽避免截断。 */
  minWidth?: number;
}

const TABLE_COLUMNS: SkinTestColumnDef[] = [
  { field: 'encounterBusNo', title: '门诊住院号', align: 'center', widthWeight: 1.2, minWidth: 140 },
  { field: 'organizationName', title: '科室', align: 'center', widthWeight: 1, minWidth: 100 },
  { field: 'patientName', title: '姓名', align: 'center', widthWeight: 0.9, minWidth: 88 },
  { field: 'genderText', title: '性别', align: 'center', widthWeight: 0.6, minWidth: 56 },
  { field: 'ageText', title: '年龄', align: 'center', widthWeight: 0.7, minWidth: 64 },
  { field: 'medicationName', title: '药品', align: 'center', widthWeight: 2.4, minWidth: 280 },
  { field: 'lotNumber', title: '批号', align: 'center', widthWeight: 0.9, minWidth: 100 },
  { field: 'clinicalStatusText', title: '临床结果', align: 'center', widthWeight: 0.8, minWidth: 88 },
  { field: 'practitionerName', title: '执行护士', align: 'center', widthWeight: 0.9, minWidth: 88 },
  { field: 'checkPractitionerName', title: '核对护士', align: 'center', widthWeight: 0.9, minWidth: 88 },
  { field: 'recordedDate', title: '开始时间', align: 'center', widthWeight: 1.2, minWidth: 160 },
  { field: 'lastReactionOccurrence', title: '结束时间', align: 'center', widthWeight: 1.2, minWidth: 160 },
  { field: 'description', title: '反应描述', align: 'center', widthWeight: 1.4, minWidth: 160 },
];

const encounterScopeOptions = ref<ApiOptionItem[]>([]);
const clinicalStatusOptions = ref<ApiOptionItem[]>([]);
const rows = ref<SkinTestRecordReportRowDto[]>([]);
const total = ref(0);
const tableScrollRef = ref<InstanceType<typeof ReportTableScroll> | null>(null);

const queryParams = reactive<QueryState>({
  pageNo: 1,
  pageSize: 20,
  dateFrom: '',
  dateTo: '',
  encounterScope: ENCOUNTER_SCOPE_ALL,
  clinicalStatusCode: CLINICAL_STATUS_ALL,
});

const dateRangeShortcuts = buildReportDateTimeRangeShortcuts();

const businessDateTimeRange = computed({
  get() {
    const start = normalizeReportDateTime(queryParams.dateFrom, 'start');
    const end = normalizeReportDateTime(queryParams.dateTo, 'end');
    if (start && end) {
      return [start, end] as [string, string];
    }
    return null;
  },
  set(value: [string, string] | null) {
    queryParams.dateFrom = value?.[0] ?? '';
    queryParams.dateTo = value?.[1] ?? '';
  },
});

const queryBarModel = computed(() => queryParams as Record<string, unknown>);

const { run: runInit, loading: initLoading } = useRequest(loadSkinTestRecordReportPageInitApi, {
  manual: true,
  onSuccess: (data: LoadSkinTestRecordReportPageInitResponse) => {
    encounterScopeOptions.value = optionDtosToSelectItems(data?.encounterScopeOptions);
    clinicalStatusOptions.value = optionDtosToSelectItems(data?.clinicalStatusOptions);
    // 默认时间窗只由前端组装，忽略 init.defaultDateFrom/To
    const window = buildDefaultDateWindow();
    queryParams.dateFrom = window.dateFrom;
    queryParams.dateTo = window.dateTo;
    if (data?.defaultPageSize && data.defaultPageSize > 0) {
      queryParams.pageSize = data.defaultPageSize;
    }
    const defaultScope = String(data?.defaultEncounterScope ?? ENCOUNTER_SCOPE_ALL).trim();
    if (defaultScope) {
      queryParams.encounterScope = defaultScope;
    }
    const defaultClinical = String(data?.defaultClinicalStatusCode ?? CLINICAL_STATUS_ALL).trim();
    if (defaultClinical) {
      queryParams.clinicalStatusCode = defaultClinical;
    }
  },
});

const { run: runPage, loading: pageLoading } = useRequest(pageSkinTestRecordReportApi, {
  manual: true,
  onSuccess: (data) => {
    rows.value = data?.content ?? [];
    total.value = Number(data?.totalCount ?? 0);
  },
});

const { run: runExport, loading: exportLoading } = useRequest(exportSkinTestRecordReportApi, {
  manual: true,
  onSuccess: (data) => {
    downloadBinaryExportFile(data, '皮试记录.xlsx');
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

/** 表格行主键：优先过敏记录 id。 */
function resolveRowKey(row: SkinTestRecordReportRowDto) {
  return String(row.allergyRecordId ?? `${row.encounterBusNo ?? ''}|${row.recordedDate ?? ''}`);
}

/** 组装查询/导出共用筛选体；校验失败返回 null。 */
function buildFilterPayload() {
  const range = toReportApiDateTimeRangePrecise(queryParams.dateFrom, queryParams.dateTo);
  if (!range.start || !range.end) {
    ElMessage.warning('请选择皮试开始时间范围');
    return null;
  }
  const encounterScope = String(queryParams.encounterScope ?? '').trim();
  if (!encounterScope) {
    ElMessage.warning('请选择门诊住院范围');
    return null;
  }
  const clinicalStatusCode =
    String(queryParams.clinicalStatusCode ?? CLINICAL_STATUS_ALL).trim() || CLINICAL_STATUS_ALL;
  const patientKeyword = String(queryParams.patientKeyword ?? '').trim() || undefined;
  return {
    dateFrom: range.start,
    dateTo: range.end,
    encounterScope,
    clinicalStatusCode,
    patientKeyword,
  };
}

/** 按当前筛选拉取明细分页。 */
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

/** 筛选变更：回到第 1 页再拉数。 */
function handleQuery() {
  queryParams.pageNo = 1;
  void getList();
}

/** 重置：清空关键字，前端回填近一个月后再查。 */
function handleReset() {
  queryParams.patientKeyword = undefined;
  const window = buildDefaultDateWindow();
  queryParams.dateFrom = window.dateFrom;
  queryParams.dateTo = window.dateTo;
  queryParams.encounterScope = ENCOUNTER_SCOPE_ALL;
  queryParams.clinicalStatusCode = CLINICAL_STATUS_ALL;
  queryParams.pageNo = 1;
  void getList();
}

/** 导出当前筛选 Excel。 */
async function handleExport() {
  const filters = buildFilterPayload();
  if (!filters) {
    return;
  }
  await runExport({
    ...filters,
    exportColumns: buildExcelExportColumns(TABLE_COLUMNS),
  });
}

/** 翻页。 */
function handleCurrentPageChange(pageNo: number) {
  queryParams.pageNo = pageNo;
  void getList();
}

/** 改页大小并回到第 1 页。 */
function handlePageSizeChange(pageSize: number) {
  queryParams.pageSize = pageSize;
  queryParams.pageNo = 1;
  void getList();
}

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
            <ElFormItem label="门诊/住院">
              <ElSelect
                v-model="queryParams.encounterScope"
                :class="REPORT_QUERY_CONTROL"
                placeholder="全部"
                @change="handleQuery"
              >
                <ElOption
                  v-for="opt in toSelectOptions(encounterScopeOptions)"
                  :key="opt.value"
                  :label="opt.label"
                  :value="opt.value"
                />
              </ElSelect>
            </ElFormItem>
            <ElFormItem label="阴阳性">
              <ElSelect
                v-model="queryParams.clinicalStatusCode"
                :class="REPORT_QUERY_CONTROL"
                placeholder="全部"
                @change="handleQuery"
              >
                <ElOption
                  v-for="opt in toSelectOptions(clinicalStatusOptions)"
                  :key="opt.value"
                  :label="opt.label"
                  :value="opt.value"
                />
              </ElSelect>
            </ElFormItem>
            <ElFormItem label="皮试时间">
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
                @change="handleQuery"
              />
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
        <ReportListToolbar :title="PAGE_TITLE" :total="total">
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
              border
              stripe
            >
              <ElTableColumn
                type="index"
                label="序号"
                width="56"
                align="center"
                header-align="center"
              />
              <ElTableColumn
                v-for="col in TABLE_COLUMNS"
                :key="col.field"
                :prop="col.field"
                :label="col.title"
                :align="col.align ?? 'center'"
                header-align="center"
                :min-width="col.minWidth ?? 110"
                show-overflow-tooltip
              >
                <template #default="{ row }">
                  {{ formatTextCell(row[col.field as keyof SkinTestRecordReportRowDto]) }}
                </template>
              </ElTableColumn>
            </ReportElTable>
          </template>
        </ReportTableScroll>
      </template>

      <template #footer>
        <ReportPageFooter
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
