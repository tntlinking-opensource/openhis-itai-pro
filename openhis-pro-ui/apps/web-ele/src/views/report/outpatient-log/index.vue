<!--
  报表中心 · 门诊日志（AS-RPT-016）：日期/科室/医生/姓名(拼音)/证号/初复诊筛选、分页、导出；列按院点显隐。
-->
<script setup lang="ts">
import type {
  LoadOutpatientLogReportPageInitResponse,
  OutpatientLogReportRowDto,
} from '#/api/report/outpatient-log';
import type { ApiOptionItem } from '#/types/api-response';
import type { ReportPrintColumnDef } from '#/utils/print/print-report-list';

import { computed, nextTick, onMounted, reactive, ref } from 'vue';

import { Page } from '@zxplat/common-ui';

import { Download, Refresh, Search } from '@element-plus/icons-vue';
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
  exportOutpatientLogReportApi,
  loadOutpatientLogReportPageInitApi,
  pageOutpatientLogReportApi,
} from '#/api/report/outpatient-log';
import { useRequest } from '#/hooks/use-request';
import { buildExcelExportColumns } from '#/utils/export/build-excel-export-columns';
import { downloadBinaryExportFile } from '#/utils/export/download-binary-export';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';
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
  buildReportDateRangeShortcuts,
  normalizeReportDateRangeYmd,
} from '#/views/report/shared/report-date-range-shortcuts';
import { optionDtosToSelectItems } from '#/views/report/shared/report-format';
import { resolveOutpatientLogReportColumns } from '#/views/outpatient/doctor-station/outpatient-log/outpatient-log-fields.config';

defineOptions({ name: 'OutpatientLogReportPage' });

interface QueryFormState {
  pageNo: number;
  pageSize: number;
  dateFrom: string;
  dateTo: string;
  organizationId?: string;
  practitionerId?: string;
  patientNameKeyword?: string;
  idCardLike?: string;
  /** 初复诊：1=初诊 / 0=复诊；空=全部 */
  firstEnum?: string;
}

/** 初复诊下拉（与 EncounterConstants.FIRST_ENUM_* 一致） */
const FIRST_ENUM_OPTIONS = [
  { label: '初诊', value: '1' },
  { label: '复诊', value: '0' },
] as const;

const PAGE_TITLE = '门诊日志';

const organizationOptions = ref<ApiOptionItem[]>([]);
const practitionerOptions = ref<ApiOptionItem[]>([]);
const tableData = ref<OutpatientLogReportRowDto[]>([]);
const total = ref(0);
const tableScrollRef = ref<InstanceType<typeof ReportTableScroll> | null>(null);

const queryParams = reactive<QueryFormState>({
  pageNo: 1,
  pageSize: 20,
  dateFrom: '',
  dateTo: '',
});

/** 须 `#/` 导入字段 config，院点 overrides 才能生效 */
const visibleColumns = computed(() => resolveOutpatientLogReportColumns());

const exportColumnCatalog = computed<ReportPrintColumnDef[]>(() =>
  visibleColumns.value.map((c) => ({
    field: c.field,
    title: c.title,
    align: c.align,
  })),
);

const dateRangeShortcuts = buildReportDateRangeShortcuts();

const businessDateRange = computed({
  get() {
    const start = normalizeReportDateRangeYmd(queryParams.dateFrom);
    const end = normalizeReportDateRangeYmd(queryParams.dateTo);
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

const { run: runInit, loading: initLoading } = useRequest(loadOutpatientLogReportPageInitApi, {
  manual: true,
  onSuccess: (data: LoadOutpatientLogReportPageInitResponse) => {
    organizationOptions.value = optionDtosToSelectItems(data?.organizationOptions);
    practitionerOptions.value = optionDtosToSelectItems(data?.practitionerOptions);
    queryParams.dateFrom =
      normalizeReportDateRangeYmd(data?.defaultDateFrom) || queryParams.dateFrom;
    queryParams.dateTo = normalizeReportDateRangeYmd(data?.defaultDateTo) || queryParams.dateTo;
    if (data?.defaultPageSize && data.defaultPageSize > 0) {
      queryParams.pageSize = data.defaultPageSize;
    }
  },
});

const { run: runPage, loading: pageLoading } = useRequest(pageOutpatientLogReportApi, {
  manual: true,
  onSuccess: (data) => {
    tableData.value = data?.content ?? [];
    total.value = Number(data?.totalCount ?? 0);
  },
});

const { run: runExport, loading: exportLoading } = useRequest(exportOutpatientLogReportApi, {
  manual: true,
  onSuccess: (data) => {
    const base64 = (data.body ?? data.fileBytes ?? data.content)?.trim();
    if (!base64) {
      ElMessage.error('导出失败：未返回文件内容');
      return;
    }
    downloadBinaryExportFile(data, '门诊日志.xlsx');
    const rowCount = data.rowCount ?? data.exportedRowCount ?? 0;
    if (data.truncated) {
      ElMessage.warning(`导出已截断，仅导出前 ${rowCount} 行（已达上限）`);
      return;
    }
    ElMessage.success(`导出成功，共 ${rowCount} 行`);
  },
});

const tableLoading = computed(() => initLoading.value || pageLoading.value || exportLoading.value);

/** ApiOption → ElSelect options（雪花 ID 保持 string） */
function toSelectOptions(items: ApiOptionItem[]) {
  return items.map((item) => ({
    label: String(item.label ?? ''),
    value: String(item.value ?? ''),
  }));
}

/** 校验日期并组装筛选（Long 主键保持 string） */
function buildFilterPayload() {
  const dateFrom = normalizeReportDateRangeYmd(queryParams.dateFrom);
  const dateTo = normalizeReportDateRangeYmd(queryParams.dateTo);
  if (!dateFrom || !dateTo) {
    ElMessage.warning('请选择就诊业务日期');
    return null;
  }
  const patientNameKeyword = String(queryParams.patientNameKeyword ?? '').trim() || undefined;
  const idCardLike = String(queryParams.idCardLike ?? '').trim() || undefined;
  const firstEnum = String(queryParams.firstEnum ?? '').trim() || undefined;
  return {
    dateFrom,
    dateTo,
    organizationId: preserveApiIdForRequest(queryParams.organizationId),
    practitionerId: preserveApiIdForRequest(queryParams.practitionerId),
    patientNameKeyword,
    idCardLike,
    firstEnum,
  };
}

/** 按当前筛选拉明细分页并刷新表高 */
async function getList() {
  const filters = buildFilterPayload();
  if (!filters) return;
  await runPage({
    ...filters,
    pageNo: queryParams.pageNo,
    pageSize: queryParams.pageSize,
  });
  await nextTick();
  tableScrollRef.value?.updateTableHeight?.();
}

/** 查询：回到第 1 页再拉列表 */
function handleQuery() {
  queryParams.pageNo = 1;
  void getList();
}

/** 导出当前筛选（列裁剪走院点可见列） */
async function handleExport() {
  const filters = buildFilterPayload();
  if (!filters) return;
  const exportColumns = buildExcelExportColumns(exportColumnCatalog.value);
  await runExport({
    ...filters,
    exportColumns,
  });
}

/** 重置科室/医生/姓名/证号/初复诊并重新 init + 查询 */
async function handleReset() {
  queryParams.pageNo = 1;
  queryParams.organizationId = undefined;
  queryParams.practitionerId = undefined;
  queryParams.patientNameKeyword = undefined;
  queryParams.idCardLike = undefined;
  queryParams.firstEnum = undefined;
  await runInit();
  void getList();
}

/** 改页大小：回第 1 页 */
function handlePageSizeChange(size: number) {
  queryParams.pageSize = size;
  queryParams.pageNo = 1;
  void getList();
}

/** 翻页 */
function handleCurrentPageChange(page: number) {
  queryParams.pageNo = page;
  void getList();
}

/** 行 key：优先 encounterId，否则拼展示字段 */
function resolveRowKey(row: OutpatientLogReportRowDto, index: number) {
  const id = String(row.encounterId ?? '').trim();
  if (id) return id;
  return `${row.visitDate ?? ''}|${row.patientName ?? ''}|${row.idCard ?? ''}|${index}`;
}

/** 空单元格展示为 — */
function cellText(value: unknown) {
  const text = String(value ?? '').trim();
  return text || '—';
}

/** 按动态列 field 取值并做空展示 */
function rowField(row: OutpatientLogReportRowDto, field: string) {
  return cellText((row as Record<string, unknown>)[field]);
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
            <ElFormItem label="科室">
              <ElSelect
                v-model="queryParams.organizationId"
                clearable
                filterable
                placeholder="全部"
                :class="REPORT_QUERY_CONTROL"
                @change="handleQuery"
              >
                <ElOption
                  v-for="item in toSelectOptions(organizationOptions)"
                  :key="item.value"
                  :label="item.label"
                  :value="item.value"
                />
              </ElSelect>
            </ElFormItem>
            <ElFormItem label="医生">
              <ElSelect
                v-model="queryParams.practitionerId"
                clearable
                filterable
                placeholder="全部"
                :class="REPORT_QUERY_CONTROL"
                @change="handleQuery"
              >
                <ElOption
                  v-for="item in toSelectOptions(practitionerOptions)"
                  :key="item.value"
                  :label="item.label"
                  :value="item.value"
                />
              </ElSelect>
            </ElFormItem>
            <ElFormItem label="姓名">
              <ElInput
                v-model="queryParams.patientNameKeyword"
                clearable
                placeholder="姓名/拼音"
                :class="REPORT_QUERY_CONTROL"
                @keyup.enter="handleQuery"
                @clear="handleQuery"
              />
            </ElFormItem>
            <ElFormItem label="身份证号">
              <ElInput
                v-model="queryParams.idCardLike"
                clearable
                placeholder="身份证号"
                :class="REPORT_QUERY_CONTROL"
                @keyup.enter="handleQuery"
                @clear="handleQuery"
              />
            </ElFormItem>
            <ElFormItem label="初复诊">
              <ElSelect
                v-model="queryParams.firstEnum"
                clearable
                placeholder="全部"
                :class="REPORT_QUERY_CONTROL"
                @change="handleQuery"
              >
                <ElOption
                  v-for="item in FIRST_ENUM_OPTIONS"
                  :key="item.value"
                  :label="item.label"
                  :value="item.value"
                />
              </ElSelect>
            </ElFormItem>
            <!-- 宽日期沉 fields 末尾（08 §5 / §13.2） -->
            <ElFormItem label="就诊日期">
              <ElDatePicker
                v-model="businessDateRange"
                type="daterange"
                unlink-panels
                value-format="YYYY-MM-DD"
                range-separator="至"
                start-placeholder="开始"
                end-placeholder="结束"
                :clearable="false"
                :shortcuts="dateRangeShortcuts"
                :class="[REPORT_QUERY_CONTROL, REPORT_QUERY_CONTROL_DATERANGE]"
                @change="handleQuery"
              />
            </ElFormItem>
          </template>
          <template #actions>
            <ElButton type="primary" :icon="Search" :loading="tableLoading" @click="handleQuery">
              搜索
            </ElButton>
            <ElButton :icon="Refresh" :loading="tableLoading" @click="handleReset">重置</ElButton>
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
              :data="tableData"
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
                v-for="col in visibleColumns"
                :key="col.field"
                :prop="col.field"
                :label="col.title"
                :min-width="col.minWidth"
                align="center"
                header-align="center"
                show-overflow-tooltip
              >
                <template #default="{ row }">
                  {{ rowField(row, col.field) }}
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
