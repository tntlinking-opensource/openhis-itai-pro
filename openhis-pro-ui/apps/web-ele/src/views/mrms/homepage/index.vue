<script setup lang="ts">
/** 病案首页列表（L2 · 跨页勾选导出变体） */
import type { TableInstance } from 'element-plus';

import type { HomepageFormModel } from './homepage-form.types';
import type { HomepageListQuery, HomepageListRow } from './homepage-list.types';
import type {
  HomepageInsActionCode,
  HomepageRowActionCode,
  HomepageSelectOption,
} from './homepage.constants';
import type { MrmsInpatientClinicalKind } from '../components/mrms-inpatient-clinical-host.vue';

import { computed, nextTick, onActivated, onMounted, reactive, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';

import { Page } from '@zxplat/common-ui';
import { useTabs } from '@zxplat/hooks';
import { useUserStore } from '@zxplat/stores';
import { formatDateTime } from '@zxplat/utils';

import {
  ElButton,
  ElDatePicker,
  ElDialog,
  ElInput,
  ElLoading,
  ElMessage,
  ElMessageBox,
  ElOption,
  ElProgress,
  ElSelect,
  ElTable,
  ElTableColumn,
  ElTag,
  ElTooltip,
} from 'element-plus';

import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import L2QueryBar from '#/views/demo/ui-spec/l2-list/l2-query-bar.vue';
import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';

import { httpLoadInpatientRegistrationContext } from '#/api/inpatient-registration';
import {
  exportHqmsCsvApi,
  exportWeistatN041CsvApi,
  loadHomepagePageApi,
  queryCaseRecordPageApi,
  refreshAutoFillApi,
  saveHomepageApi,
  submitHomepageApi,
} from '#/api/mrms';
import {
  modifySettleListStatusApi,
  querySettleList4103Api,
  reportOneClickStepApi,
  upload4401Api,
  uploadEmr4701Api,
  uploadOrder4402Api,
  uploadSettleListApi,
  type OneClickReportResultDto,
  type SettleListQuery4103Dto,
  type UploadResultDto,
} from '#/chs/api/medcas-ops';
import {
  queryAuditFund3604Api,
  queryDipGroup3606Api,
  queryDrgGroup3605Api,
  querySettleQc3607Api,
  querySettleQc4104Api,
  type DrgPlatformQueryResultDto,
} from '#/chs/api/insurance-drg-group-query';
import InsuranceProgressDialog from '#/chs/components/insurance-progress-dialog.vue';
import { useInsuranceProgressDialog } from '#/chs/composables/use-insurance-progress-dialog';
import { ensureInsuranceSignIn } from '#/chs/utils/ensure-insurance-sign-in';
import { useRequest } from '#/hooks/use-request';
import { useAuthStore } from '#/store';
import { parsePagedRowsFromApiData } from '#/utils/api/unwrap-paged-response';
import { downloadBinaryExportFile } from '#/utils/export/download-binary-export';
import {
  preserveApiIdForRequest,
  resolveLoginOrganizationIdForRequest,
  resolveLoginPractitionerIdForRequest,
} from '#/utils/format/preserve-api-id';
import { PRINT_SCENARIO_LABELS } from '#/utils/print/constants/print-scenario-labels';
import { resolveInpatientHomepagePrintScenario } from '#/utils/print/resolve-inpatient-homepage-scenario';
import { validateHomepageProcedureRowTimes } from '#/utils/inpatient/surgery-anesth-time-bounds';
import {
  resolvePrintHospitalName,
  resolvePrintOrgCode,
} from '#/utils/print/resolve-print-hospital-name';
import {
  fetchHiprintPrinterList,
  type HiprintPrinterItem,
} from '#/utils/print/fetch-printer-list';
import { print } from '#/utils/print/runtime';
import { MRMS_HOMEPAGE_4401_UPLOAD_ENABLED } from '#/views/mrms/homepage/homepage-ins-upload.config';
import {
  MRMS_CSV_EXPORT_MAX_RECORDS,
  runMrmsCsvBatchExport,
} from '#/views/mrms/homepage/homepage-csv-batch-export';
import { MRMS_HOMEPAGE_PREVIEW_REQUIRE_SAVE } from '#/views/mrms/homepage/homepage-preview-save.config';
import {
  MRMS_HOMEPAGE_HQMS_EXPORT_ENABLED,
  MRMS_HOMEPAGE_WEISTAT_EXPORT_ENABLED,
} from '#/views/mrms/homepage/homepage-weistat-export.config';

import MrmsDrgPlatformQueryDialog from '../components/mrms-drg-platform-query-dialog.vue';
import MrmsInpatientClinicalHost from '../components/mrms-inpatient-clinical-host.vue';
import MrmsSettleQuery4103Dialog from '../components/mrms-settle-query-4103-dialog.vue';
import { buildMrmsPatientTabTitle } from '../mrms.constants';
import {
  resolveInpatientClinicalEditDenial,
  resolveInpatientNurseSheetEditDenial,
} from '../mrms-clinical-edit-gate';
import { loadManagedWardLocationIds } from '../mrms-managed-ward-ids';
import HomepageEditPanel from './components/homepage-edit-panel.vue';
import HomepageInsUploadActions from './components/homepage-ins-upload-actions.vue';
import HomepageRowActions from './components/homepage-row-actions.vue';
import {
  ALL_OPTION_VALUE,
  DEPT_ALL_OPTION,
  HOMEPAGE_ROW_ACTIONS,
  SETTLE_UPLOAD_STATUS_OPTIONS,
  UPLOAD_STATUS_LABEL,
  UPLOAD_STATUS_OPTIONS,
  YES_NO_DISCHARGE_OPTIONS,
  YES_NO_SETTLE_OPTIONS,
  insActionLabel,
  settleUploadStatusLabel,
  settleUploadStatusTagType,
  uploadStatusTagType,
} from './homepage.constants';
import {
  cloneHomepageForm,
  homepageToFormModel,
  mapListItemToRow,
  mergeCaseRecordIntoFormModel,
  sectionsToRefreshCodes,
  toSaveHomepageParams,
} from './homepage-form.util';
import {
  collectHomepageBusinessFillErrors,
  collectHomepageInpatientFillErrors,
  collectHomepageQltctrlDateErrors,
  collectHomepageSubmitValidationErrors,
  isHomepageSaveCheckInpatient,
  formatHomepageValidationMessage,
  isHomepageSaveCheckProcedure,
} from './homepage-validate';

/**
 * 弹窗 HTML 转义，避免诊断名称等用户输入注入。
 *
 * @param text 原文
 */
function escapeHtml(text: string): string {
  return text
    .replaceAll('&', '&amp;')
    .replaceAll('<', '&lt;')
    .replaceAll('>', '&gt;')
    .replaceAll('"', '&quot;');
}

/**
 * 必填校验失败：多条用弹窗逐条列出，单条用警告条（中文友好）。
 *
 * @param errors 错误列表
 * @param title 弹窗标题
 */
async function showHomepageValidationErrors(errors: string[], title: string) {
  if (errors.length === 0) {
    return;
  }
  const message = formatHomepageValidationMessage(errors);
  if (errors.length === 1) {
    ElMessage.warning(message);
    return;
  }
  // 多行用 pre-line 左对齐列出，避免 toast 一闪而过看不清
  const html = `<div style="white-space:pre-line;text-align:left;line-height:1.65">${escapeHtml(message)}</div>`;
  await ElMessageBox.alert(html, title, {
    type: 'warning',
    confirmButtonText: '知道了',
    dangerouslyUseHTMLString: true,
  });
}

defineOptions({ name: 'MrmsCaseRecordHomepage' });

/**
 * 主类型：T3 列表（无路由主键）+ T4 详情（/mrms/homepage/:caseRecordId 多开）
 */

type ViewMode = 'edit' | 'list';

const route = useRoute();
const router = useRouter();
const { closeCurrentTab, setTabTitle } = useTabs();
const userStore = useUserStore();
const authStore = useAuthStore();
const viewMode = ref<ViewMode>('list');
const tableData = ref<HomepageListRow[]>([]);
const total = ref(0);
const loading = ref(false);
/** 医保「一键上传」等行内操作中的行 id */
const insActingRowId = ref('');
/**
 * 跨页勾选（卫统/HQMS 导出）：key=行 id。
 * 表头全选会拉取当前筛选下全部页已建档行（上限见 MRMS_CSV_EXPORT_MAX_RECORDS）。
 */
const selectedById = ref<Map<string, HomepageListRow>>(new Map());
/** 已勾选可导出条数（有 caseRecordId） */
const selectedExportCount = computed(() => {
  let count = 0;
  for (const row of selectedById.value.values()) {
    if (row.caseRecordId) {
      count += 1;
    }
  }
  return count;
});
/**
 * 表头全选拉全部页进行中：忽略中间 selection-change，
 * 导出按钮转圈并禁用，避免 20→32 间隙误点导出。
 */
const selectingAllPages = ref(false);
/** 卫统 CSV 导出中 */
const weistatExporting = ref(false);
/** HQMS CSV 导出中 */
const hqmsExporting = ref(false);
/** 导出进度弹窗 */
const exportProgressVisible = ref(false);
const exportProgressPercent = ref(0);
const exportProgressText = ref('');
const listTableRef = ref<TableInstance | null>(null);

const exportSelectionEnabled = computed(
  () => MRMS_HOMEPAGE_WEISTAT_EXPORT_ENABLED || MRMS_HOMEPAGE_HQMS_EXPORT_ENABLED,
);

const L2_TABLE_HEADER = {
  background: '#f5f7fa',
  color: '#303133',
  fontWeight: '600',
  borderColor: '#b0b5bf',
} as const;

const L2_TABLE_CELL = { borderColor: '#b0b5bf' } as const;

function rowIndexMethod(index: number) {
  return (queryParams.pageNo - 1) * (queryParams.pageSize || 20) + index + 1;
}

function onTableSelectAll(rows: HomepageListRow[]) {
  if (rows.length === 0) {
    void handleSelectAll({ checked: false });
    return;
  }
  void handleSelectAll({ checked: true });
}

watch(
  () => [tableData.value, loading.value] as const,
  async ([rows, isLoading]) => {
    if (!exportSelectionEnabled.value || isLoading || selectingAllPages.value) {
      return;
    }
    await nextTick();
    const table = listTableRef.value;
    if (!table) {
      return;
    }
    table.clearSelection();
    for (const row of rows) {
      if (row?.id && selectedById.value.has(row.id) && row.caseRecordId) {
        table.toggleRowSelection(row, true);
      }
    }
  },
);

/** 当前登录医务人员主键（临床弹层编辑门禁） */
const loginPractitionerId = computed(() =>
  resolveLoginPractitionerIdForRequest(userStore.userInfo as Record<string, unknown> | null),
);

/** 登录所选/所属科室（同科室门禁） */
const loginOrganizationId = computed(() =>
  resolveLoginOrganizationIdForRequest(
    userStore.userInfo as Record<string, unknown> | null,
    authStore.getSelectedOrganization(),
  ),
);

/** 科室下拉：全部 + 住院登记 organizationOptions（value=科室名，对齐 admCatyName） */
const deptOptions = ref<HomepageSelectOption[]>([DEPT_ALL_OPTION]);

const formModel = ref<HomepageFormModel | null>(null);
/** 打开页/保存成功后的人口学基线；保存时对比出 dirtyFields，避免空壳挤掉款台已填 */
const formBaseline = ref<HomepageFormModel | null>(null);
const editRow = ref<HomepageListRow | null>(null);
const formDirty = ref(false);
const saving = ref(false);
/** 详情页签 loadPage 中（与保存 saving 分离，避免空白闪屏） */
const detailLoading = ref(false);
/**
 * 详情加载世代号：路由切换时递增，过期响应丢弃结果。
 * 同主键 inflight 复用 Promise，避免 onMounted+watch / 双发并发 bootstrap。
 */
let detailLoadSeq = 0;
let detailInflightKey: string | null = null;
let detailInflightPromise: Promise<void> | null = null;
const printing = ref(false);
const editStatusCode = ref('DRAFT');
const returnReason = ref('');
/** 中医信息段：医院 medins_type（loadPage 回填） */
const tcmInfoEnabled = ref(false);

/** 4103 查询结果弹窗 */
const query4103Visible = ref(false);
const query4103Result = ref<SettleListQuery4103Dto | null>(null);

/** 3604–07 / 4104 平台查询结果弹窗 */
const queryDrgVisible = ref(false);
const queryDrgTitle = ref('平台查询结果');
const queryDrgResult = ref<DrgPlatformQueryResultDto | null>(null);

/** 路由病案主键（详情多开） */
const routeCaseRecordId = computed(() => {
  const fromParam = route.params.caseRecordId;
  if (typeof fromParam === 'string' && fromParam.trim()) {
    return fromParam.trim();
  }
  const fromQuery = route.query.caseRecordId;
  if (typeof fromQuery === 'string' && fromQuery.trim()) {
    return fromQuery.trim();
  }
  return '';
});

/** 路由就诊主键（未建档打开详情） */
const routeEncounterId = computed(() => {
  const raw = route.query.encounterId;
  if (typeof raw === 'string' && raw.trim()) {
    return raw.trim();
  }
  return '';
});

/** 当前实例是否为病案详情页签（仅认详情路由名，勿用 query 误判列表） */
const isDetailRoute = computed(() => route.name === 'MrmsCaseRecordHomepageDetail');

const queryParams = reactive<HomepageListQuery>({
  pageNo: 1,
  pageSize: 20,
  keyword: undefined,
  admCatyName: ALL_OPTION_VALUE,
  /** 默认不限入院/出院日，避免在院患者被时间条件滤空 */
  admTimeRange: undefined,
  dscgTimeRange: undefined,
  homepageUploadStatus: ALL_OPTION_VALUE,
  settleUploadStatus: ALL_OPTION_VALUE,
  dischargedCode: ALL_OPTION_VALUE,
  settledCode: ALL_OPTION_VALUE,
});

const clinicalHostRef = ref<InstanceType<typeof MrmsInpatientClinicalHost> | null>(null);

function exportRowSelectable(row: HomepageListRow) {
  return Boolean(row.caseRecordId);
}

/** 草稿、待审、已归档都可改表单并提交；已归档不能单独保存 */
const canEditForm = computed(() => {
  const code = editStatusCode.value;
  return code === 'DRAFT' || code === 'PENDING_ARCHIVE' || code === 'ARCHIVED';
});

/** 首次归档审核通过后不再提供保存，只能重新提交归档 */
const canSaveForm = computed(() => editStatusCode.value !== 'ARCHIVED' && canEditForm.value);

const { run: runPage, loading: pageLoading } = useRequest(queryCaseRecordPageApi, {
  manual: true,
  onSuccess: (data) => {
    const parsed = parsePagedRowsFromApiData(data);
    tableData.value = parsed.content.map(mapListItemToRow);
    total.value = parsed.totalCount;
  },
});

watch(pageLoading, (v) => {
  loading.value = v ?? false;
});

const { run: runSave, loading: saveLoading } = useRequest(saveHomepageApi, {
  manual: true,
  onSuccess: (data) => {
    if (data && formModel.value) {
      const next = homepageToFormModel(data, formModel.value.encounterId);
      // 优先用服务端回传病案号（首次保存刚发号）；旧值仅兜底
      next.medcasno = data.medcasno || formModel.value.medcasno || next.medcasno;
      next.visitTimes = formModel.value.visitTimes ?? next.visitTimes;
      next.encounterId = formModel.value.encounterId || next.encounterId;
      next.organizationId = formModel.value.organizationId || next.organizationId;
      next.patientId = formModel.value.patientId || next.patientId;
      formModel.value = next;
      // 保存成功后刷新基线，下次只标真正再改的人口学
      formBaseline.value = cloneHomepageForm(next);
      if (editRow.value && next.caseRecordId) {
        editRow.value.caseRecordId = next.caseRecordId;
        editRow.value.id = next.caseRecordId;
        editRow.value.medcasno = next.medcasno || editRow.value.medcasno;
      }
    }
    formDirty.value = false;
    ElMessage.success('首页已保存');
    syncDetailTabTitle();
    if (!isDetailRoute.value) {
      getList();
    }
  },
});

watch(saveLoading, (v) => {
  saving.value = v ?? false;
});

/** 时间范围截成 yyyy-MM-dd */
function toDateOnly(v?: string): string | undefined {
  if (!v) {
    return undefined;
  }
  return v.slice(0, 10);
}

/** 组装列表查询入参 */
function buildQueryPayload() {
  const admRange = queryParams.admTimeRange ?? [];
  const dscgRange = queryParams.dscgTimeRange ?? [];
  return {
    pageNo: queryParams.pageNo,
    pageSize: queryParams.pageSize,
    keyword: queryParams.keyword || undefined,
    admCatyName: queryParams.admCatyName || undefined,
    admFrom: toDateOnly(admRange[0]),
    admTo: toDateOnly(admRange[1]),
    dscgFrom: toDateOnly(dscgRange[0]),
    dscgTo: toDateOnly(dscgRange[1]),
    homepageUploadStatus: queryParams.homepageUploadStatus || undefined,
    settleUploadStatus: queryParams.settleUploadStatus || undefined,
    dischargedCode: queryParams.dischargedCode || undefined,
    settledCode: queryParams.settledCode || undefined,
  };
}

/** 拉取列表 */
async function getList() {
  await runPage(buildQueryPayload());
}

/** 清空跨页导出勾选 */
function clearExportSelection() {
  selectedById.value = new Map();
}

/**
 * 同步当前页勾选到跨页 Map（翻页保留其它页勾选）。
 *
 * @param rows 当前页勾选行
 */
function handleSelectionChange(rows: HomepageListRow[]) {
  if (selectingAllPages.value) {
    return;
  }
  const pageIds = new Set(tableData.value.map((row) => row.id));
  const next = new Map(selectedById.value);
  for (const id of pageIds) {
    next.delete(id);
  }
  for (const row of rows ?? []) {
    if (row?.id && row.caseRecordId) {
      next.set(row.id, row);
    }
  }
  selectedById.value = next;
}

/**
 * 表头全选：勾选=拉取当前筛选全部页已建档病案；取消=清空。
 *
 * @param payload vxe checkboxAll
 */
async function handleSelectAll(payload: { checked: boolean }) {
  if (!payload.checked) {
    selectingAllPages.value = false;
    clearExportSelection();
    return;
  }
  // 先转圈并清空中间态（当前页 20），避免按钮先显示不完整数量
  selectingAllPages.value = true;
  clearExportSelection();
  try {
    const rows = await fetchAllExportableRows();
    const next = new Map<string, HomepageListRow>();
    for (const row of rows) {
      next.set(row.id, row);
    }
    selectedById.value = next;
    if (rows.length === 0) {
      ElMessage.warning('当前筛选下没有可导出的已建档病案');
      return;
    }
    const capped = rows.length >= MRMS_CSV_EXPORT_MAX_RECORDS;
    ElMessage.success(
      capped
        ? `已跨页全选前 ${rows.length} 条可导出病案（单次上限）`
        : `已跨页全选 ${rows.length} 条可导出病案`,
    );
  } catch (error: unknown) {
    const msg = error instanceof Error ? error.message : '跨页全选失败';
    ElMessage.error(msg);
  } finally {
    selectingAllPages.value = false;
  }
}

/**
 * 按当前筛选分页拉取全部可导出行（有 caseRecordId），上限 MRMS_CSV_EXPORT_MAX_RECORDS。
 */
async function fetchAllExportableRows(): Promise<HomepageListRow[]> {
  const pageSize = 100;
  let pageNo = 1;
  const collected: HomepageListRow[] = [];
  let totalCount = Number.POSITIVE_INFINITY;
  while (collected.length < MRMS_CSV_EXPORT_MAX_RECORDS && collected.length < totalCount) {
    const data = await queryCaseRecordPageApi({
      ...buildQueryPayload(),
      pageNo,
      pageSize,
    });
    const parsed = parsePagedRowsFromApiData(data);
    totalCount = parsed.totalCount;
    const pageRows = parsed.content.map(mapListItemToRow).filter((row) => Boolean(row.caseRecordId));
    if (pageRows.length === 0) {
      break;
    }
    for (const row of pageRows) {
      collected.push(row);
      if (collected.length >= MRMS_CSV_EXPORT_MAX_RECORDS) {
        break;
      }
    }
    if (pageNo * pageSize >= totalCount) {
      break;
    }
    pageNo += 1;
  }
  return collected;
}

/** 当前勾选的病案主键列表 */
function collectSelectedCaseRecordIds(): string[] {
  const ids: string[] = [];
  for (const row of selectedById.value.values()) {
    const id = row.caseRecordId ? String(row.caseRecordId).trim() : '';
    if (id) {
      ids.push(id);
    }
  }
  return ids;
}

/**
 * 分批导出 CSV（无超时限制 + 进度弹窗），合并为一份文件下载。
 *
 * @param label 文案（卫统/HQMS）
 * @param exporting 按钮 loading
 * @param exportOneBatch 单批 API
 * @param defaultFileName 默认文件名
 */
async function runHomepageCsvExport(
  label: string,
  exporting: { value: boolean },
  exportOneBatch: (caseRecordIds: string[]) => ReturnType<typeof exportWeistatN041CsvApi>,
  defaultFileName: string,
) {
  const ids = collectSelectedCaseRecordIds();
  if (ids.length === 0) {
    ElMessage.warning('请先勾选已建档的病案');
    return;
  }
  if (ids.length > MRMS_CSV_EXPORT_MAX_RECORDS) {
    ElMessage.warning(`单次最多导出 ${MRMS_CSV_EXPORT_MAX_RECORDS} 条病案`);
    return;
  }
  exporting.value = true;
  exportProgressVisible.value = true;
  exportProgressPercent.value = 0;
  exportProgressText.value = `准备导出 ${ids.length} 条${label}，可稍候…`;
  try {
    const result = await runMrmsCsvBatchExport(
      ids,
      (caseRecordIds) => exportOneBatch(caseRecordIds),
      (progress) => {
        exportProgressPercent.value =
          progress.total === 0
            ? 0
            : Math.min(100, Math.round((progress.done / progress.total) * 100));
        exportProgressText.value =
          progress.batchCount > 1
            ? `正在导出${label}：${progress.done}/${progress.total}（第 ${progress.batchIndex}/${progress.batchCount} 批），请勿关闭…`
            : `正在导出${label}：${progress.done}/${progress.total}，请勿关闭…`;
      },
    );
    downloadBinaryExportFile(result, defaultFileName);
    exportProgressPercent.value = 100;
    exportProgressText.value = `已导出 ${result.exportedRowCount ?? ids.length} 条${label}`;
    ElMessage.success(`已导出 ${result.exportedRowCount ?? ids.length} 条${label}`);
  } catch (error: unknown) {
    const msg = error instanceof Error ? error.message : `${label}导出失败`;
    ElMessage.error(msg);
  } finally {
    exporting.value = false;
    exportProgressVisible.value = false;
  }
}

/**
 * 多选导出卫统 N041 CSV（仅已建档病案）。
 */
async function handleExportWeistatN041() {
  await runHomepageCsvExport(
    '卫统 CSV',
    weistatExporting,
    (caseRecordIds) => exportWeistatN041CsvApi({ caseRecordIds }),
    'N041_export.csv',
  );
}

/**
 * 多选导出 HQMS CSV（仅已建档病案）。
 */
async function handleExportHqms() {
  await runHomepageCsvExport(
    'HQMS CSV',
    hqmsExporting,
    (caseRecordIds) => exportHqmsCsvApi({ caseRecordIds }),
    'hqmsts_export.csv',
  );
}

/** 搜索：清空跨页勾选后重查 */
function handleSearch() {
  queryParams.pageNo = 1;
  clearExportSelection();
  void getList();
}

/** 重置筛选 */
function handleReset() {
  queryParams.pageNo = 1;
  queryParams.keyword = undefined;
  queryParams.admCatyName = ALL_OPTION_VALUE;
  queryParams.admTimeRange = undefined;
  queryParams.dscgTimeRange = undefined;
  queryParams.homepageUploadStatus = ALL_OPTION_VALUE;
  queryParams.settleUploadStatus = ALL_OPTION_VALUE;
  queryParams.dischargedCode = ALL_OPTION_VALUE;
  queryParams.settledCode = ALL_OPTION_VALUE;
  clearExportSelection();
  getList();
}

/** 分页变更 */
function handlePagination(pagination: { page: number; limit: number }) {
  queryParams.pageNo = pagination.page;
  queryParams.pageSize = pagination.limit;
  getList();
}

/** 格式化时间列 */
function fmtTime(v?: string): string {
  if (!v) {
    return '--';
  }
  return formatDateTime(v);
}

/** 上传状态展示文案 */
function uploadLabel(code?: string): string {
  if (!code) {
    return UPLOAD_STATUS_LABEL.none;
  }
  return UPLOAD_STATUS_LABEL[code] ?? code;
}

/** 诊断首行预览 */
function diagnosisPreview(text?: string): { first: string; extra: number } {
  const lines = (text ?? '')
    .split('\n')
    .map((s) => s.trim())
    .filter(Boolean);
  if (!lines.length) {
    return { first: '--', extra: 0 };
  }
  return { first: lines[0]!, extra: Math.max(0, lines.length - 1) };
}

/** 解析行操作文案 */
function rowActionLabel(code: HomepageRowActionCode): string {
  return HOMEPAGE_ROW_ACTIONS.find((a) => a.code === code)?.label ?? code;
}

/**
 * 按表单患者刷新详情页签标题。
 */
function syncDetailTabTitle() {
  const form = formModel.value;
  const row = editRow.value;
  void setTabTitle(
    buildMrmsPatientTabTitle(
      '病案详情',
      form?.psnName || row?.patientName,
      form?.iptNo || row?.iptNo,
    ),
  );
}

/**
 * 打开病案详情：独立页签多开（带患者名/住院号标题）。
 *
 * @param row 列表行
 */
function openHomepageForm(row: HomepageListRow) {
  const caseRecordId = (row.caseRecordId ?? '').trim();
  const encounterId = (row.encounterId ?? '').trim();
  if (!caseRecordId && !encounterId) {
    ElMessage.warning('缺少就诊主键，无法打开首页');
    return;
  }
  router.push({
    name: 'MrmsCaseRecordHomepageDetail',
    params: caseRecordId ? { caseRecordId } : {},
    query: caseRecordId ? undefined : { encounterId },
  });
}

/**
 * 按路由主键加载病案详情（详情页签挂载/路由变更时）。
 * 同 caseRecordId|encounterId 并发调用合并为一次 loadPage。
 */
async function loadDetailFromRoute() {
  const caseRecordId = routeCaseRecordId.value;
  const encounterId = routeEncounterId.value;
  if (!caseRecordId && !encounterId) {
    detailLoading.value = false;
    return;
  }
  // 同主键已在飞：等待既有请求，禁止再打 loadPage（防并发建档）
  const loadKey = `${caseRecordId || ''}|${encounterId || ''}`;
  if (detailInflightPromise && detailInflightKey === loadKey) {
    await detailInflightPromise;
    return;
  }
  const seq = ++detailLoadSeq;
  formDirty.value = false;
  detailLoading.value = true;
  detailInflightKey = loadKey;
  detailInflightPromise = (async () => {
    try {
      const page = await loadHomepagePageApi({
        caseRecordId: caseRecordId || undefined,
        encounterId: encounterId || undefined,
      });
      // 过期：用户已切到别的详情，丢弃本响应
      if (seq !== detailLoadSeq) {
        return;
      }
      const homepage = page.homepage;
      // 无首页体：结束 loading，留空壳提示（勿闪回列表）
      if (!homepage) {
        ElMessage.warning('首页数据为空');
        formModel.value = null;
        formBaseline.value = null;
        return;
      }
      let form = homepageToFormModel(homepage, encounterId || undefined);
      form = mergeCaseRecordIntoFormModel(form, page.caseRecord);
      form.medcasno = form.medcasno || page.caseRecord?.medcasno;
      // 路由无就诊时用主档 encounterId（merge 已回填）；供手术行麻醉室医师下拉
      form.encounterId =
        encounterId || form.encounterId || String(page.caseRecord?.encounterId ?? '');
      formModel.value = cloneHomepageForm(form);
      // 基线：打开即冻结，供保存算 dirtyFields（未改人口学不回写主档）
      formBaseline.value = cloneHomepageForm(form);
      editStatusCode.value = page.caseRecord?.statusCode || 'DRAFT';
      returnReason.value = page.caseRecord?.returnReason || '';
      // 中医信息：优先页级开关，回落 homepage 同名字段
      tcmInfoEnabled.value = Boolean(page.tcmInfoEnabled ?? page.homepage?.tcmInfoEnabled);
      const resolvedCaseId = page.caseRecord?.caseRecordId
        ? String(page.caseRecord.caseRecordId)
        : caseRecordId;
      editRow.value = {
        id: resolvedCaseId || encounterId,
        caseRecordId: resolvedCaseId || undefined,
        encounterId: form.encounterId || encounterId || '',
        patientName: form.psnName || '',
        iptNo: form.iptNo || '',
        medcasno: form.medcasno || '',
        patientId: form.patientId,
        organizationId: form.organizationId,
        dischargedCode: '0',
        settledCode: '0',
        homepageUploadStatusCode: 'none',
        settleUploadStatusCode: 'none',
        orderUploadStatusCode: 'none',
      };
      viewMode.value = 'edit';
      syncDetailTabTitle();
    } catch (error: unknown) {
      if (seq !== detailLoadSeq) {
        return;
      }
      const msg = error instanceof Error ? error.message : '加载病案首页失败';
      ElMessage.error(msg);
      formModel.value = null;
      formBaseline.value = null;
    } finally {
      // 仅最新世代清 inflight / loading，避免旧请求 finally 误关新请求
      if (seq === detailLoadSeq) {
        detailLoading.value = false;
        detailInflightKey = null;
        detailInflightPromise = null;
      }
    }
  })();
  await detailInflightPromise;
}

/** 若有未保存改动，确认后再离开编辑 */
async function confirmLeaveEdit(): Promise<boolean> {
  if (!formDirty.value) {
    return true;
  }
  try {
    await ElMessageBox.confirm('当前首页有未保存修改，确认离开？', '提示', {
      type: 'warning',
      confirmButtonText: '离开',
      cancelButtonText: '继续编辑',
    });
    return true;
  } catch {
    return false;
  }
}

/** 关闭当前病案详情页签（列表页签仍保留，可多开） */
async function handleBackToList() {
  const ok = await confirmLeaveEdit();
  if (!ok) {
    return;
  }
  await closeCurrentTab();
}

/** 行操作分发：病案详情进表单；结算清单独立预览；临床宿主弹层 */
async function handleRowAction(payload: { code: HomepageRowActionCode; row: HomepageListRow }) {
  if (payload.code === 'homepage') {
    openHomepageForm(payload.row);
    return;
  }
  if (payload.code === 'settle-list') {
    openSettleListPreview(payload.row);
    return;
  }
  const clinicalKind = toClinicalKind(payload.code);
  if (clinicalKind) {
    const editable = await resolveClinicalEditable(clinicalKind, payload.row);
    await clinicalHostRef.value?.open(clinicalKind, payload.row, { forceReadOnly: !editable });
    return;
  }
  ElMessage({
    type: 'info',
    message: `${rowActionLabel(payload.code)} · 待对接已有页面`,
    duration: 1600,
  });
}

/**
 * 临床弹层是否可写：病历/医嘱按入院科室；体温单/护理记录另放行管辖病区护士。
 *
 * @param kind 临床模块
 * @param row 列表行
 */
async function resolveClinicalEditable(
  kind: MrmsInpatientClinicalKind,
  row: HomepageListRow,
): Promise<boolean> {
  // LIS/PACS 报告仅调阅，无写路径
  if (kind === 'report') {
    return false;
  }
  if (kind === 'temperature' || kind === 'nursing') {
    const managedWardIds = await loadManagedWardLocationIds();
    const denial = resolveInpatientNurseSheetEditDenial(
      loginPractitionerId.value,
      loginOrganizationId.value,
      managedWardIds,
      row,
    );
    return denial === null;
  }
  // 同入院科室可写；否则静默只读（页面无保存入口，不再弹 tip）
  const denial = resolveInpatientClinicalEditDenial(
    loginPractitionerId.value,
    loginOrganizationId.value,
    row,
  );
  return denial === null;
}

/**
 * 打开结算清单独立只读预览页（不进病案详情编辑）。
 *
 * @param row 列表行
 */
function openSettleListPreview(row: HomepageListRow) {
  const caseRecordId = (row.caseRecordId ?? '').trim();
  const encounterId = (row.encounterId ?? '').trim();
  if (!caseRecordId && !encounterId) {
    ElMessage.warning('缺少病案或就诊主键，无法打开结算清单');
    return;
  }
  router.push({
    name: 'MrmsSettleListPreview',
    params: caseRecordId ? { caseRecordId } : {},
    query: caseRecordId ? undefined : { encounterId },
  });
}

/** 行操作 code → 临床宿主 kind */
function toClinicalKind(code: HomepageRowActionCode): MrmsInpatientClinicalKind | null {
  if (code === 'emr') {
    return 'emr';
  }
  if (code === 'order') {
    return 'order';
  }
  if (code === 'report') {
    return 'report';
  }
  if (code === 'temperature') {
    return 'temperature';
  }
  if (code === 'nursing') {
    return 'nursing';
  }
  if (code === 'bill') {
    return 'bill';
  }
  return null;
}

/** 多步上传结果行（弹窗表格用） */
interface UploadStepResultRow {
  /** 步骤显示名，如「4401 病案首页」 */
  label: string;
  /** 后端分步结果；未跑到的为 undefined */
  step?: UploadResultDto;
}

/**
 * 解析单步状态文案与原因（成功/失败/跳过/未执行）。
 *
 * @param step 分步结果
 */
function resolveUploadStepView(step?: UploadResultDto): {
  statusText: string;
  reason: string;
  tone: 'ok' | 'fail' | 'skip' | 'pending';
} {
  if (!step) {
    return { statusText: '未执行', reason: '前序步骤失败或未开通，本步未调用', tone: 'pending' };
  }
  if (step.skipped) {
    return {
      statusText: '已跳过',
      reason: step.errMsg || '此前已成功，本步未重复上传',
      tone: 'skip',
    };
  }
  if (step.statusCode === 'success') {
    return { statusText: '成功', reason: step.errMsg || '—', tone: 'ok' };
  }
  return {
    statusText: '失败',
    reason: step.errMsg || step.infcode || step.statusCode || '未知错误',
    tone: 'fail',
  };
}

/**
 * 格式化单步上报结果文案（单步 toast / 短提示用）。
 *
 * @param label 步骤名
 * @param step 结果
 */
function formatUploadStep(label: string, step?: UploadResultDto): string {
  const view = resolveUploadStepView(step);
  if (view.tone === 'ok') {
    return `${label}：成功`;
  }
  if (view.tone === 'skip') {
    return `${label}：已跳过（${view.reason}）`;
  }
  if (view.tone === 'pending') {
    return `${label}：未执行`;
  }
  return `${label}：失败 ${view.reason}`.trim();
}

/**
 * 多步上传结果弹窗：逐行列出步骤 / 结果 / 原因（博德等多业务必看清成败）。
 *
 * @param title 弹窗标题
 * @param rows 分步行
 * @param allSuccess 是否全部成功（含跳过）
 */
async function showMultiStepUploadResult(
  title: string,
  rows: UploadStepResultRow[],
  allSuccess: boolean,
) {
  // 状态色：成功绿 / 失败红 / 跳过灰 / 未执行橙
  const toneColor: Record<string, string> = {
    ok: 'var(--el-color-success)',
    fail: 'var(--el-color-danger)',
    skip: 'var(--el-text-color-secondary)',
    pending: 'var(--el-color-warning)',
  };
  const bodyRows = rows
    .map((row) => {
      const view = resolveUploadStepView(row.step);
      const color = toneColor[view.tone] || toneColor.pending;
      return `<tr>
<td style="padding:6px 10px;border-bottom:1px solid var(--el-border-color-lighter);white-space:nowrap">${escapeHtml(row.label)}</td>
<td style="padding:6px 10px;border-bottom:1px solid var(--el-border-color-lighter);color:${color};font-weight:600;white-space:nowrap">${escapeHtml(view.statusText)}</td>
<td style="padding:6px 10px;border-bottom:1px solid var(--el-border-color-lighter);word-break:break-word">${escapeHtml(view.reason)}</td>
</tr>`;
    })
    .join('');
  const summary = allSuccess
    ? '<p style="margin:0 0 10px;color:var(--el-color-success)">全部步骤已成功（含跳过）。</p>'
    : '<p style="margin:0 0 10px;color:var(--el-color-danger)">存在失败或未执行步骤，请按「原因」处理后再重试。</p>';
  const html = `${summary}<table style="width:100%;border-collapse:collapse;font-size:13px;text-align:left">
<thead><tr>
<th style="padding:6px 10px;border-bottom:1px solid var(--el-border-color);width:28%">步骤</th>
<th style="padding:6px 10px;border-bottom:1px solid var(--el-border-color);width:14%">结果</th>
<th style="padding:6px 10px;border-bottom:1px solid var(--el-border-color)">原因 / 说明</th>
</tr></thead>
<tbody>${bodyRows}</tbody>
</table>`;
  await ElMessageBox.alert(html, title, {
    type: allSuccess ? 'success' : 'error',
    confirmButtonText: '知道了',
    dangerouslyUseHTMLString: true,
    customClass: 'mrms-one-click-result-box',
  });
}

/**
 * 展示一键上报分步结果（4401→4402→4701→4101A→4102；弹窗逐条）。
 *
 * @param result 分步结果
 */
async function showOneClickResult(result: OneClickReportResultDto) {
  const rows: UploadStepResultRow[] = [
    { label: '4401 病案首页', step: result.homepage4401 },
    { label: '4402 住院医嘱', step: result.order4402 },
    { label: '4701 电子病历', step: result.emr4701 },
    { label: '4101A 结算清单', step: result.settle4101A },
    { label: '4102 提交审核', step: result.commit4102 },
  ];
  const allSuccess = result.allSuccess === true;
  await showMultiStepUploadResult(
    allSuccess ? '一键上传完成' : '一键上传未全部成功',
    rows,
    allSuccess,
  );
}

/** 一键上传进度弹窗（步骤条）。 */
const {
  activeIndex: oneClickProgressActiveIndex,
  detail: oneClickProgressDetail,
  progress: oneClickProgress,
  steps: oneClickProgressSteps,
  title: oneClickProgressTitle,
  visible: oneClickProgressVisible,
} = useInsuranceProgressDialog();

/**
 * 一键上传：前端依次逐步调用（4401→4402→4701→4101A→4102），进度弹窗实时推进，
 * 某步失败不中止后续；结束后汇总成整份分步结果。已成功的步后端自动跳过。
 *
 * @param caseRecordId 病案主键
 * @returns 整份分步结果（含各步成功/失败/跳过及原因）
 */
async function runOneClickWithProgress(caseRecordId: string): Promise<OneClickReportResultDto> {
  const stepDefs: { key: string; label: string }[] = [
    { key: '4401', label: '4401 病案首页' },
    { key: '4402', label: '4402 住院医嘱' },
    { key: '4701', label: '4701 电子病历' },
    { key: '4101A', label: '4101A 结算清单' },
    { key: '4102', label: '4102 提交审核' },
  ];
  oneClickProgress.open('一键上传', stepDefs, '准备上传…');
  const stepResults: Record<string, UploadResultDto> = {};
  for (const [index, def] of stepDefs.entries()) {
    oneClickProgress.setStep(index, `正在上传 ${def.label}…`);
    try {
      stepResults[def.key] = await reportOneClickStepApi({ caseRecordId, step: def.key });
    } catch (error: unknown) {
      // 单步网络/未知异常也落成该步失败，不挡后续步
      const msg = error instanceof Error ? error.message : '请求失败';
      stepResults[def.key] = { statusCode: 'failed', errMsg: `${def.key}：${msg}` };
    }
  }
  oneClickProgress.setStep(stepDefs.length, '上传完成，正在汇总结果…');
  const result: OneClickReportResultDto = {
    homepage4401: stepResults['4401'],
    order4402: stepResults['4402'],
    emr4701: stepResults['4701'],
    settle4101A: stepResults['4101A'],
    commit4102: stepResults['4102'],
  };
  result.allSuccess = stepDefs.every((def) => {
    const step = stepResults[def.key];
    return step?.skipped === true || step?.statusCode === 'success';
  });
  return result;
}

/**
 * 医保业务：一键上传 / 上传分组 / 查询分组。
 *
 * <p>4402 / 4701 真上传；3604–07/4104 直调插件 AppService；提交前须已传清单。</p>
 */
async function handleInsAction(payload: { code: HomepageInsActionCode; row: HomepageListRow }) {
  const caseRecordId = payload.row.caseRecordId;
  if (!caseRecordId) {
    ElMessage.warning('请先打开病案详情完成建档后再上报');
    return;
  }
  if (payload.row.settledCode !== '1') {
    ElMessage.warning('病人确认结算后才能上报');
    return;
  }
  // 提交审核：须已 4101A 上传（标志 1/2）
  if (payload.code === 'settle-submit') {
    const settleFlag = payload.row.settleUploadStatusCode;
    if (settleFlag !== '1' && settleFlag !== '2') {
      ElMessage.warning('请先结算清单上传');
      return;
    }
  }
  // 进行中禁止连点
  if (insActingRowId.value) {
    return;
  }
  const rowKey = payload.row.id || caseRecordId;
  insActingRowId.value = rowKey;
  let loadingText = '上报处理中…';
  if (payload.code === 'settle-upload-commit' || payload.code === 'one-click-report') {
    loadingText = '一键上传中…';
  } else if (payload.code.startsWith('query-')) {
    loadingText = '查询中…';
  }
  // 一键走进度弹窗（自带遮罩），不再叠全局 loading
  let loadingInst: null | ReturnType<typeof ElLoading.service> = null;
  if (payload.code !== 'one-click-report') {
    loadingInst = ElLoading.service({
      lock: true,
      text: loadingText,
      background: 'rgba(0, 0, 0, 0.25)',
    });
  }
  try {
    if (payload.code === 'one-click-report') {
      const result = await runOneClickWithProgress(caseRecordId);
      // 完事后整份结果弹窗逐条看成败与原因，不靠 toast
      await showOneClickResult(result);
      await runPage(buildQueryPayload());
      return;
    }
    if (payload.code === 'upload-homepage') {
      const step = await upload4401Api({ caseRecordId });
      await notifyUploadStep('4401 病案首页', step);
      await runPage(buildQueryPayload());
      return;
    }
    if (payload.code === 'upload-order') {
      const step = await uploadOrder4402Api({ caseRecordId });
      await notifyUploadStep('4402 住院医嘱', step);
      await runPage(buildQueryPayload());
      return;
    }
    if (payload.code === 'upload-emr') {
      const step = await uploadEmr4701Api({ caseRecordId });
      await notifyUploadStep('4701 电子病历', step);
      await runPage(buildQueryPayload());
      return;
    }
    if (payload.code === 'settle-upload-commit') {
      // 院点主入口：清单上传(4101A) → 提交审核(4102)；同样分步弹窗
      const uploadStep = await uploadSettleListApi({ caseRecordId });
      const uploadOk = uploadStep.statusCode === 'success' || uploadStep.skipped === true;
      if (!uploadOk) {
        await showMultiStepUploadResult(
          '一键上传未全部成功',
          [
            { label: '4101A 结算清单', step: uploadStep },
            { label: '4102 提交审核', step: undefined },
          ],
          false,
        );
        await runPage(buildQueryPayload());
        return;
      }
      const commitStep = await modifySettleListStatusApi({
        caseRecordId,
        stasType: '1',
      });
      const commitOk = commitStep.statusCode === 'success' || commitStep.skipped === true;
      await showMultiStepUploadResult(
        commitOk ? '一键上传完成' : '一键上传未全部成功',
        [
          { label: '4101A 结算清单', step: uploadStep },
          { label: '4102 提交审核', step: commitStep },
        ],
        commitOk,
      );
      await runPage(buildQueryPayload());
      return;
    }
    if (payload.code === 'upload-settle') {
      const step = await uploadSettleListApi({ caseRecordId });
      await notifyUploadStep('4101A 结算清单', step);
      await runPage(buildQueryPayload());
      return;
    }
    if (payload.code === 'settle-submit') {
      const step = await modifySettleListStatusApi({ caseRecordId, stasType: '1' });
      await notifyUploadStep('4102 提交审核', step);
      await runPage(buildQueryPayload());
      return;
    }
    if (payload.code === 'settle-pending') {
      const step = await modifySettleListStatusApi({ caseRecordId, stasType: '0' });
      await notifyUploadStep('4102 撤回审核', step);
      await runPage(buildQueryPayload());
      return;
    }
    if (payload.code === 'query-settle') {
      const row = await querySettleList4103Api({ caseRecordId });
      if (row.success) {
        query4103Result.value = row;
        query4103Visible.value = true;
      } else {
        ElMessage.error(row.errMsg || row.platformMsg || '4103 查询失败');
      }
      return;
    }
    // 3604–07 / 4104：行上契约 + 结算键直调
    if (
      payload.code === 'query-3604' ||
      payload.code === 'query-3605' ||
      payload.code === 'query-3606' ||
      payload.code === 'query-3607' ||
      payload.code === 'query-4104'
    ) {
      await runDrgPlatformQuery(payload.code, payload.row);
      return;
    }
    ElMessage.info('未知医保操作');
  } catch (error: unknown) {
    const msg = error instanceof Error ? error.message : '上报失败';
    ElMessage.error(msg);
  } finally {
    if (loadingInst) {
      loadingInst.close();
    }
    oneClickProgress.close();
    insActingRowId.value = '';
  }
}

/**
 * 上传步骤结果 toast（成功/失败按 statusCode）。
 *
 * @param label 步骤名
 * @param step 上传结果
 */
/**
 * 单步上传结果提示；失败用弹窗展示完整原因（避免 toast 截断）。
 *
 * @param label 步骤名
 * @param step 结果
 */
async function notifyUploadStep(label: string, step: UploadResultDto) {
  const text = formatUploadStep(label, step);
  if (step.statusCode === 'success' || step.skipped) {
    ElMessage.success(text);
    return;
  }
  // 单步失败：弹窗看清原因（博德分项上传同口径）
  await showMultiStepUploadResult(`${label}失败`, [{ label, step }], false);
}

/**
 * 行内直调 3604–07 / 4104：签到 → 调插件查询 → 弹结果窗。
 *
 * @param code 查询入口码
 * @param row 列表行（须含 contractBusNo / setlYm 等）
 */
async function runDrgPlatformQuery(code: HomepageInsActionCode, row: HomepageListRow) {
  const contractBusNo = row.contractBusNo?.trim();
  if (!contractBusNo) {
    ElMessage.warning('缺少医保契约，无法查询');
    return;
  }
  await ensureInsuranceSignIn(contractBusNo, { preferServerSignIn: true });
  let result: DrgPlatformQueryResultDto;
  if (code === 'query-3604') {
    if (!row.setlId && !row.psnNo) {
      ElMessage.warning('缺少结算 ID 或人员编号，无法查询 3604');
      return;
    }
    result = await queryAuditFund3604Api({
      contractBusNo,
      setlId: row.setlId,
      psnNo: row.psnNo,
    });
  } else {
    const setlYm = row.setlYm?.trim();
    if (!setlYm) {
      ElMessage.warning('缺少结算年月，无法查询');
      return;
    }
    if (code === 'query-3605') {
      result = await queryDrgGroup3605Api({
        contractBusNo,
        setlYm,
        setlId: row.setlId,
      });
    } else if (code === 'query-3606') {
      result = await queryDipGroup3606Api({
        contractBusNo,
        setlYm,
        setlId: row.setlId,
      });
    } else if (code === 'query-3607') {
      result = await querySettleQc3607Api({
        contractBusNo,
        setlYm,
        setlId: row.setlId,
      });
    } else {
      // query-4104
      result = await querySettleQc4104Api({
        contractBusNo,
        setlYm,
        setlId: row.setlId,
        psnNo: row.psnNo,
      });
    }
  }
  if (!result.success) {
    ElMessage.error(result.errMsg || `${insActionLabel(code)}失败`);
    return;
  }
  queryDrgTitle.value = `${insActionLabel(code)}（${result.infno || code}）`;
  queryDrgResult.value = result;
  queryDrgVisible.value = true;
}

/** 标记表单脏 */
function handleFormDirty() {
  formDirty.value = true;
}

/**
 * 保存首页（分章校验；仍整页落库）。
 *
 * <p>顶栏保存/空章=诊断+手术+住院信息；诊断章只校诊断；手术章只校手术；
 * 住院信息章校 Wave1+4101A 同源必填；附页/重症/输血不校诊断手术。
 * 提交归档另走全量预检。</p>
 *
 * @param section 保存章；默认 all
 * @returns true 已落库；false 被必填/时间窗/接口失败拦住
 */
async function handleSave(section: string = 'all'): Promise<boolean> {
  if (!formModel.value) {
    return false;
  }
  const saveSection = String(section || 'all').trim() || 'all';
  // 第一关：质控日期不得早于出院日（两侧皆填才校；任意章）
  const qltctrlErrors = collectHomepageQltctrlDateErrors(formModel.value);
  if (qltctrlErrors.length > 0) {
    await showHomepageValidationErrors(qltctrlErrors, '保存前请修正质控日期');
    return false;
  }
  // 第二关：住院信息章/顶栏全量——Wave1+4101A 首页同源（BR-MRMS-HP-INP-001）
  if (isHomepageSaveCheckInpatient(saveSection)) {
    const inpatientErrors = collectHomepageInpatientFillErrors(formModel.value);
    if (inpatientErrors.length > 0) {
      await showHomepageValidationErrors(inpatientErrors, '保存前请补全住院信息必填项');
      return false;
    }
  }
  // 第三关：按章诊断/手术业务必填（与后端 assertBusinessFillForSave 对齐；西医院强制门急诊西医）
  const fillErrors = collectHomepageBusinessFillErrors(
    formModel.value,
    saveSection,
    tcmInfoEnabled.value,
  );
  if (fillErrors.length > 0) {
    await showHomepageValidationErrors(fillErrors, '保存前请补全本章必填项');
    return false;
  }
  // 第四关：仅手术章/全量校手术麻醉时间窗
  if (isHomepageSaveCheckProcedure(saveSection)) {
    const procedures = formModel.value.procedures ?? [];
    const stayBounds = {
      admissionTime: formModel.value.admTime,
      dischargeTime: formModel.value.dscgTime,
    };
    for (const row of procedures) {
      const timeError = validateHomepageProcedureRowTimes(row, stayBounds);
      if (timeError) {
        ElMessage.warning(timeError);
        return false;
      }
    }
  }
  try {
    await runSave(toSaveHomepageParams(formModel.value, saveSection, formBaseline.value));
    return true;
  } catch {
    // 接口失败已由 useRequest 弹错；调用方（打印/提交）据此中止
    return false;
  }
}

/**
 * 打印/导出 PDF 前强制整页保存：先落库再出纸，避免「只打不存」丢失出院诊断等。
 *
 * @returns true 可继续打印；false 保存失败或已归档脏数据，应中止
 */
async function ensureHomepageSavedBeforePrint(): Promise<boolean> {
  if (!formModel.value) {
    ElMessage.warning('请先打开病案详情');
    return false;
  }
  // 已归档不能单独保存：有未落库改动则禁止打印/预览，避免纸面与库不一致
  if (!canSaveForm.value) {
    if (formDirty.value) {
      ElMessage.warning('已归档首页有未保存修改，请重新提交归档后再打印或预览');
      return false;
    }
    return true;
  }
  // 不论是否脏数据，一律走顶栏「保存全部」口径（诊断+手术必填）
  const saved = await handleSave('all');
  if (!saved) {
    return false;
  }
  return true;
}

/** 全部导入（强制覆盖 auto 字段，便于补齐业务表新带出项） */
async function handleImportAll() {
  if (!formModel.value?.caseRecordId) {
    return;
  }
  saving.value = true;
  try {
    const data = await refreshAutoFillApi({
      caseRecordId: formModel.value.caseRecordId!,
      sections: ['all'],
      forceOverwrite: true,
    });
    const next = homepageToFormModel(data, formModel.value.encounterId);
    next.medcasno = formModel.value.medcasno || next.medcasno;
    next.visitTimes = formModel.value.visitTimes ?? next.visitTimes;
    next.organizationId = formModel.value.organizationId || next.organizationId;
    next.patientId = formModel.value.patientId || next.patientId;
    formModel.value = next;
    formDirty.value = true;
    ElMessage.success('已导入全部章节');
  } finally {
    saving.value = false;
  }
}

/** 导入单章（费用章=重新统计：落库快照覆盖，不标脏；手术章强制刷最新执行完成术式） */
async function handleImportSection(section: string) {
  if (!formModel.value?.caseRecordId) {
    return;
  }
  saving.value = true;
  try {
    // 手术章「导入本章」= 刷新带入最新版（含关联麻醉抬头），须 force 才能越过空表误标的 manual
    const forceOverwrite = section === 'procedure';
    const data = await refreshAutoFillApi({
      caseRecordId: formModel.value.caseRecordId!,
      // 住院信息章含人口学+入出院，须一次刷 basic+inpatient
      sections: sectionsToRefreshCodes(section),
      forceOverwrite,
    });
    const next = homepageToFormModel(data, formModel.value.encounterId);
    next.medcasno = formModel.value.medcasno || next.medcasno;
    next.visitTimes = formModel.value.visitTimes ?? next.visitTimes;
    next.organizationId = formModel.value.organizationId || next.organizationId;
    next.patientId = formModel.value.patientId || next.patientId;
    formModel.value = next;
    // 费用只读快照：重新统计才落库覆盖，不得标脏误导用户去保存费用
    if (section === 'fee') {
      ElMessage.success('已重新统计费用');
    } else {
      formDirty.value = true;
      ElMessage.success(`已导入章节：${section}`);
    }
  } finally {
    saving.value = false;
  }
}

/** 打印或预览住院病案首页（按 medins_type→tcmInfoEnabled 选中医/西医模板） */
async function handlePrint(payload: { preview: boolean }) {
  if (!formModel.value) {
    ElMessage.warning('请先打开病案详情');
    return;
  }
  // 正式打印一律先整页保存；院点预览同口径（开关见 preview-save.config）
  const requireSave =
    !payload.preview || MRMS_HOMEPAGE_PREVIEW_REQUIRE_SAVE;
  if (requireSave) {
    const ready = await ensureHomepageSavedBeforePrint();
    if (!ready || !formModel.value) {
      return;
    }
  }
  printing.value = true;
  try {
    const scenarioCode = resolveInpatientHomepagePrintScenario(tcmInfoEnabled.value);
    const variant = tcmInfoEnabled.value ? 'tcm' : 'wm';
    // 保存后取 form；主线未开预览强制保存时仍用当前表单；预览内「打印」仍整页保存
    await print({
      scenarioCode,
      scenarioLabel: PRINT_SCENARIO_LABELS[scenarioCode],
      source: {
        form: formModel.value,
        hospitalName: resolvePrintHospitalName(),
        orgCode: resolvePrintOrgCode(),
        variant,
      },
      preview: payload.preview,
      beforePreviewPrint: payload.preview
        ? () => ensureHomepageSavedBeforePrint()
        : undefined,
      bizRef: {
        caseRecordId: formModel.value.caseRecordId,
        encounterId: formModel.value.encounterId,
      },
    });
  } finally {
    printing.value = false;
  }
}

/** 写死走「Microsoft Print to PDF」；本机没有则提示，不走截图拼 PDF */
const MICROSOFT_PRINT_TO_PDF = 'Microsoft Print to PDF';

/**
 * 导出 PDF：先整页保存，再指定「Microsoft Print to PDF」出纸。
 */
async function handleExportPdf() {
  // Pre：与打印同口径，先整页保存再走虚拟打印机
  const ready = await ensureHomepageSavedBeforePrint();
  if (!ready || !formModel.value) {
    return;
  }
  printing.value = true;
  try {
    let printers: HiprintPrinterItem[];
    try {
      printers = await fetchHiprintPrinterList();
    } catch (error) {
      const message =
        error instanceof Error ? error.message : '无法连接打印客户端，请确认 Zxplat.Win 已启动';
      ElMessage.warning(message);
      return;
    }
    const target = MICROSOFT_PRINT_TO_PDF.toLowerCase();
    const pdfPrinter = printers.find(
      (item) =>
        item.name.trim().toLowerCase() === target ||
        item.displayName.trim().toLowerCase() === target,
    );
    if (!pdfPrinter) {
      ElMessage.warning(
        '本机未安装「Microsoft Print to PDF」。请在 Windows「设置 → 蓝牙和设备 → 打印机和扫描仪」中启用该打印机后再导出。',
      );
      return;
    }
    const scenarioCode = resolveInpatientHomepagePrintScenario(tcmInfoEnabled.value);
    const variant = tcmInfoEnabled.value ? 'tcm' : 'wm';
    await print({
      scenarioCode,
      scenarioLabel: PRINT_SCENARIO_LABELS[scenarioCode],
      source: {
        form: formModel.value,
        hospitalName: resolvePrintHospitalName(),
        orgCode: resolvePrintOrgCode(),
        variant,
      },
      printer: pdfPrinter.name,
      selectPrinter: 'never',
      preview: false,
      bizRef: {
        caseRecordId: formModel.value.caseRecordId,
        encounterId: formModel.value.encounterId,
      },
    });
  } finally {
    printing.value = false;
  }
}

/** 提交首页归档（全量必填：住院信息+附页+诊断+手术） */
async function handleSubmit() {
  if (!formModel.value) {
    return;
  }
  // 提交前全量预检（中文提示；与后端 assertReadyToSubmit 对齐；西医院强制门急诊西医）
  const submitErrors = collectHomepageSubmitValidationErrors(
    formModel.value,
    tcmInfoEnabled.value,
  );
  if (submitErrors.length > 0) {
    await showHomepageValidationErrors(submitErrors, '提交归档前请补全必填项');
    return;
  }
  // 脏数据先保存（顶栏全校；提交全量已在上面拦过）
  if (formDirty.value) {
    const saved = await handleSave('all');
    // 保存被必填/接口拦住则中止提交
    if (!saved) {
      return;
    }
  }
  try {
    const resubmit = editStatusCode.value !== 'DRAFT';
    await ElMessageBox.confirm(
      resubmit
        ? '确认重新提交病案首页归档？提交后进入待审。'
        : '确认提交病案首页归档？提交后进入归档审批，仍可继续修改并再次提交。',
      resubmit ? '重新提交归档' : '提交归档',
      {
        type: 'warning',
      },
    );
  } catch {
    return;
  }
  saving.value = true;
  try {
    const detail = await submitHomepageApi(formModel.value.caseRecordId!);
    editStatusCode.value = detail.statusCode || 'PENDING_ARCHIVE';
    formDirty.value = false;
    ElMessage.success('已提交归档');
  } finally {
    saving.value = false;
  }
}

/** 拉取住院科室下拉（登记上下文；失败不阻塞列表） */
async function loadDeptOptions() {
  try {
    const context = await httpLoadInpatientRegistrationContext({});
    // 筛选用科室名精确匹配后端 admCatyName / organizationName
    const fromApi: HomepageSelectOption[] = (context.organizationOptions ?? []).map((item) => ({
      label: item.label,
      value: item.label,
    }));
    deptOptions.value = [DEPT_ALL_OPTION, ...fromApi];
  } catch {
    deptOptions.value = [DEPT_ALL_OPTION];
  }
}

onMounted(() => {
  // 详情：loading/edit 由下方 watch(immediate) 统一拉数，此处不再打 loadPage
  if (isDetailRoute.value) {
    detailLoading.value = true;
    viewMode.value = 'edit';
    return;
  }
  void loadDeptOptions();
  getList();
});

/**
 * KeepAlive 切回列表时恢复菜单标题，避免沿用「结算清单-患者」等脏标题。
 */
onActivated(() => {
  if (isDetailRoute.value) {
    return;
  }
  const menuTitle = typeof route.meta?.title === 'string' ? route.meta.title.trim() : '';
  if (menuTitle) {
    void setTabTitle(menuTitle);
  }
});

/**
 * 详情页签：immediate 首载 + 主键变化补载；与同主键 inflight 去重（见 loadDetailFromRoute）。
 */
watch(
  () => [isDetailRoute.value, routeCaseRecordId.value, routeEncounterId.value] as const,
  ([detail, caseId, encId], prev) => {
    if (!detail) {
      viewMode.value = 'list';
      return;
    }
    const prevDetail = prev?.[0];
    const prevCaseId = prev?.[1];
    const prevEncId = prev?.[2];
    const identityChanged = !prevDetail || caseId !== prevCaseId || encId !== prevEncId;
    const needRecover = viewMode.value !== 'edit' || !formModel.value;
    if (!identityChanged && !needRecover) {
      return;
    }
    // 已在加载且主键未变：不重复入队（同主键由 loadDetailFromRoute inflight 再挡一层）
    if (detailLoading.value && !identityChanged) {
      return;
    }
    detailLoading.value = true;
    viewMode.value = 'edit';
    void loadDetailFromRoute();
  },
  { immediate: true },
);
</script>

<template>
  <Page
    auto-content-height
    :content-class="
      isDetailRoute
        ? 'mrms-homepage-page relative flex h-full min-h-0 flex-col overflow-hidden'
        : 'mrms-homepage-page relative flex h-full min-h-0 flex-col overflow-hidden !bg-white !p-0'
    "
  >
    <!-- 详情路由：绝不渲染列表，避免 viewMode 未切 edit 时落到 TableLayout -->
    <div
      v-if="isDetailRoute && (detailLoading || !formModel)"
      v-loading="detailLoading"
      class="hp-detail-loading"
      element-loading-text="正在加载病案首页…"
    >
      <div v-if="!detailLoading && !formModel" class="hp-detail-loading__empty">
        <p>未能加载病案首页</p>
        <ElButton type="primary" @click="handleBackToList">关闭</ElButton>
      </div>
    </div>

    <HomepageEditPanel
      v-else-if="isDetailRoute && formModel"
      :form-model="formModel"
      :status-code="editStatusCode"
      :medcasno="editRow?.medcasno"
      :return-reason="returnReason"
      :readonly="!canEditForm"
      :can-save="canSaveForm"
      :can-import="canEditForm"
      :can-submit="canEditForm"
      :saving="saving"
      :printing="printing"
      :tcm-info-enabled="tcmInfoEnabled"
      @back="handleBackToList"
      @dirty="handleFormDirty"
      @save="handleSave"
      @submit="handleSubmit"
      @import-all="handleImportAll"
      @import-section="handleImportSection"
      @print="handlePrint"
      @export-pdf="handleExportPdf"
    />

    <L2ListShell
      v-else-if="!isDetailRoute"
      class="mrms-homepage-table h-full min-h-0"
      :total="total"
      :page-no="queryParams.pageNo"
      :page-size="queryParams.pageSize"
      :page-sizes="[10, 20, 50]"
      @pagination="handlePagination"
    >
      <template #query>
        <L2QueryBar :searching="loading" @search="handleSearch" @reset="handleReset">
          <!-- 短筛选项在前；日期区间置末（style-baseline 08 §5：宽日期放 fields 末尾） -->
          <L2QueryField label="条件">
            <ElInput
              v-model="queryParams.keyword"
              clearable
              placeholder="住院号 / 病案号 / 姓名 / 身份证 / 疾病"
              @keyup.enter="handleSearch"
              @clear="handleSearch"
            />
          </L2QueryField>
          <L2QueryField label="科室">
            <ElSelect
              v-model="queryParams.admCatyName"
              clearable
              filterable
              placeholder="全部"
              @change="handleSearch"
            >
              <ElOption
                v-for="opt in deptOptions"
                :key="String(opt.value)"
                :label="opt.label"
                :value="opt.value"
              />
            </ElSelect>
          </L2QueryField>
          <L2QueryField v-if="MRMS_HOMEPAGE_4401_UPLOAD_ENABLED" label="首页上传">
            <ElSelect
              v-model="queryParams.homepageUploadStatus"
              clearable
              placeholder="全部"
              @change="handleSearch"
            >
              <ElOption
                v-for="opt in UPLOAD_STATUS_OPTIONS"
                :key="String(opt.value)"
                :label="opt.label"
                :value="opt.value"
              />
            </ElSelect>
          </L2QueryField>
          <L2QueryField label="结算上传">
            <ElSelect
              v-model="queryParams.settleUploadStatus"
              clearable
              placeholder="全部"
              @change="handleSearch"
            >
              <ElOption
                v-for="opt in SETTLE_UPLOAD_STATUS_OPTIONS"
                :key="String(opt.value)"
                :label="opt.label"
                :value="opt.value"
              />
            </ElSelect>
          </L2QueryField>
          <L2QueryField label="是否出院">
            <ElSelect
              v-model="queryParams.dischargedCode"
              clearable
              placeholder="全部"
              @change="handleSearch"
            >
              <ElOption
                v-for="opt in YES_NO_DISCHARGE_OPTIONS"
                :key="String(opt.value)"
                :label="opt.label"
                :value="opt.value"
              />
            </ElSelect>
          </L2QueryField>
          <L2QueryField label="是否结算">
            <ElSelect
              v-model="queryParams.settledCode"
              clearable
              placeholder="全部"
              @change="handleSearch"
            >
              <ElOption
                v-for="opt in YES_NO_SETTLE_OPTIONS"
                :key="String(opt.value)"
                :label="opt.label"
                :value="opt.value"
              />
            </ElSelect>
          </L2QueryField>
          <!-- 宽日期沉 fields 末尾（08 §5 / §12.2） -->
          <L2QueryField label="入院时间" wide>
            <ElDatePicker
              v-model="queryParams.admTimeRange"
              type="daterange"
              value-format="YYYY-MM-DD"
              range-separator="至"
              start-placeholder="开始"
              end-placeholder="结束"
              clearable
              @change="handleSearch"
            />
          </L2QueryField>
          <L2QueryField label="出院时间" wide>
            <ElDatePicker
              v-model="queryParams.dscgTimeRange"
              type="daterange"
              value-format="YYYY-MM-DD"
              range-separator="至"
              start-placeholder="开始"
              end-placeholder="结束"
              clearable
              @change="handleSearch"
            />
          </L2QueryField>
        </L2QueryBar>
      </template>
      <template
        v-if="MRMS_HOMEPAGE_WEISTAT_EXPORT_ENABLED || MRMS_HOMEPAGE_HQMS_EXPORT_ENABLED"
        #toolbar
      >
        <!-- 导出属次要工具：plain default，同区不堆 primary（08 §12.3 / 10） -->
        <ElButton
          v-if="MRMS_HOMEPAGE_WEISTAT_EXPORT_ENABLED"
          plain
          :loading="weistatExporting || selectingAllPages"
          :disabled="selectingAllPages || selectedExportCount === 0"
          @click="handleExportWeistatN041"
        >
          {{
            selectingAllPages
              ? '跨页全选中…'
              : `导出卫统CSV${selectedExportCount > 0 ? `（${selectedExportCount}）` : ''}`
          }}
        </ElButton>
        <ElButton
          v-if="MRMS_HOMEPAGE_HQMS_EXPORT_ENABLED"
          plain
          :loading="hqmsExporting || selectingAllPages"
          :disabled="selectingAllPages || selectedExportCount === 0"
          @click="handleExportHqms"
        >
          {{
            selectingAllPages
              ? '跨页全选中…'
              : `导出HQMS CSV${selectedExportCount > 0 ? `（${selectedExportCount}）` : ''}`
          }}
        </ElButton>
      </template>
      <ElTable
        ref="listTableRef"
        v-loading="loading"
        class="mrms-homepage-table__grid h-full"
        height="100%"
        :data="tableData"
        border
        stripe
        row-key="id"
        :header-cell-style="L2_TABLE_HEADER"
        :cell-style="L2_TABLE_CELL"
        @selection-change="handleSelectionChange"
        @select-all="onTableSelectAll"
      >
        <ElTableColumn
          v-if="exportSelectionEnabled"
          type="selection"
          width="48"
          align="center"
          fixed="left"
          :selectable="exportRowSelectable"
        />
        <ElTableColumn
          prop="patientName"
          label="患者"
          width="120"
          align="center"
          header-align="center"
          fixed="left"
        >
          <template #default="{ row }">
            <div class="hp-patient">
              <span class="hp-patient__name">{{ row.patientName || '--' }}</span>
              <span class="hp-patient__ipt">{{ row.iptNo || '--' }}</span>
            </div>
          </template>
        </ElTableColumn>
        <ElTableColumn prop="medcasno" label="病案号" width="130" align="center" header-align="center">
          <template #default="{ row }">{{ row.medcasno || '--' }}</template>
        </ElTableColumn>
        <ElTableColumn prop="admDeptName" label="科室" width="88" align="center" header-align="center">
          <template #default="{ row }">{{ row.admDeptName || '--' }}</template>
        </ElTableColumn>
        <ElTableColumn prop="insuranceTypeText" label="医保" width="148" align="center" header-align="center">
          <template #default="{ row }">{{ row.insuranceTypeText || '--' }}</template>
        </ElTableColumn>
        <ElTableColumn prop="admTime" label="入院" width="156" align="center" header-align="center">
          <template #default="{ row }">
            <span class="hp-time">{{ fmtTime(row.admTime) }}</span>
          </template>
        </ElTableColumn>
        <ElTableColumn prop="dscgTime" label="出院" width="156" align="center" header-align="center">
          <template #default="{ row }">
            <span class="hp-time">{{ fmtTime(row.dscgTime) }}</span>
          </template>
        </ElTableColumn>
        <ElTableColumn
          prop="admissionDiagnosisText"
          label="入院诊断"
          min-width="200"
          align="left"
          header-align="center"
        >
          <template #default="{ row }">
            <ElTooltip
              :content="row.admissionDiagnosisText || '--'"
              placement="top"
              :disabled="!row.admissionDiagnosisText"
            >
              <div class="hp-diagnosis">
                <span class="hp-diagnosis__first">
                  {{ diagnosisPreview(row.admissionDiagnosisText).first }}
                </span>
                <span
                  v-if="diagnosisPreview(row.admissionDiagnosisText).extra > 0"
                  class="hp-diagnosis__more"
                >
                  +{{ diagnosisPreview(row.admissionDiagnosisText).extra }}
                </span>
              </div>
            </ElTooltip>
          </template>
        </ElTableColumn>
        <ElTableColumn
          prop="dischargeDiagnosisText"
          label="出院诊断"
          min-width="200"
          align="left"
          header-align="center"
        >
          <template #default="{ row }">
            <ElTooltip
              :content="row.dischargeDiagnosisText || '--'"
              placement="top"
              :disabled="!row.dischargeDiagnosisText"
            >
              <div class="hp-diagnosis">
                <span class="hp-diagnosis__first">
                  {{ diagnosisPreview(row.dischargeDiagnosisText).first }}
                </span>
                <span
                  v-if="diagnosisPreview(row.dischargeDiagnosisText).extra > 0"
                  class="hp-diagnosis__more"
                >
                  +{{ diagnosisPreview(row.dischargeDiagnosisText).extra }}
                </span>
              </div>
            </ElTooltip>
          </template>
        </ElTableColumn>
        <ElTableColumn prop="dischargedCode" label="出院" width="84" align="center" header-align="center">
          <template #default="{ row }">
            <ElTag effect="light" :type="row.dischargedCode === '1' ? 'success' : 'info'">
              {{ row.dischargedCode === '1' ? '已出院' : '未出院' }}
            </ElTag>
          </template>
        </ElTableColumn>
        <ElTableColumn prop="settledCode" label="结算" width="84" align="center" header-align="center">
          <template #default="{ row }">
            <ElTag effect="light" :type="row.settledCode === '1' ? 'success' : 'warning'">
              {{ row.settledCode === '1' ? '已结算' : '未结算' }}
            </ElTag>
          </template>
        </ElTableColumn>
        <ElTableColumn
          v-if="MRMS_HOMEPAGE_4401_UPLOAD_ENABLED"
          prop="homepageUploadStatusCode"
          label="首页上传"
          width="96"
          align="center"
          header-align="center"
        >
          <template #default="{ row }">
            <ElTag effect="light" :type="uploadStatusTagType(row.homepageUploadStatusCode)">
              {{ uploadLabel(row.homepageUploadStatusCode) }}
            </ElTag>
          </template>
        </ElTableColumn>
        <ElTableColumn
          prop="settleUploadStatusCode"
          label="结算上传"
          width="96"
          align="center"
          header-align="center"
        >
          <template #default="{ row }">
            <ElTag effect="light" :type="settleUploadStatusTagType(row.settleUploadStatusCode)">
              {{ settleUploadStatusLabel(row.settleUploadStatusCode) }}
            </ElTag>
          </template>
        </ElTableColumn>
        <ElTableColumn
          prop="psnNo"
          label="证件/医保"
          width="280"
          min-width="280"
          align="left"
          header-align="left"
        >
          <template #default="{ row }">
            <div class="hp-id-ins">
              <div class="hp-id-ins__row" :title="row.certno || ''">
                <span class="hp-id-ins__label">证</span>
                <span class="hp-id-ins__value">{{ row.certno || '--' }}</span>
              </div>
              <div class="hp-id-ins__row" :title="row.psnNo || ''">
                <span class="hp-id-ins__label">psn</span>
                <span class="hp-id-ins__value">{{ row.psnNo || '--' }}</span>
              </div>
              <div class="hp-id-ins__row" :title="row.setlId || ''">
                <span class="hp-id-ins__label">setl</span>
                <span class="hp-id-ins__value">{{ row.setlId || '--' }}</span>
              </div>
            </div>
          </template>
        </ElTableColumn>
        <ElTableColumn label="医保业务" width="128" align="center" header-align="center" fixed="right">
          <template #default="{ row }">
            <HomepageInsUploadActions
              :row="row"
              :loading="insActingRowId === row.id"
              @action="handleInsAction"
            />
          </template>
        </ElTableColumn>
        <ElTableColumn label="操作" width="248" align="center" header-align="center" fixed="right">
          <template #default="{ row }">
            <HomepageRowActions :row="row" @action="handleRowAction" />
          </template>
        </ElTableColumn>
      </ElTable>
    </L2ListShell>

    <MrmsInpatientClinicalHost ref="clinicalHostRef" />
    <InsuranceProgressDialog
      v-model="oneClickProgressVisible"
      :title="oneClickProgressTitle"
      :steps="oneClickProgressSteps"
      :active-index="oneClickProgressActiveIndex"
      :detail="oneClickProgressDetail"
    />
    <MrmsSettleQuery4103Dialog v-model="query4103Visible" :result="query4103Result" />
    <MrmsDrgPlatformQueryDialog
      v-model="queryDrgVisible"
      :title="queryDrgTitle"
      :result="queryDrgResult"
    />

    <ElDialog
      v-model="exportProgressVisible"
      title="病案 CSV 导出"
      width="420px"
      :close-on-click-modal="false"
      :close-on-press-escape="false"
      :show-close="false"
      append-to-body
    >
      <div class="space-y-3 py-1">
        <ElProgress
          :percentage="exportProgressPercent"
          :stroke-width="16"
          striped
          striped-flow
          :status="exportProgressPercent >= 100 ? 'success' : undefined"
        />
        <p class="text-sm text-[var(--el-text-color-regular)]">{{ exportProgressText }}</p>
      </div>
    </ElDialog>
  </Page>
</template>

<style scoped>
.mrms-homepage-page {
  display: flex;
  flex-direction: column;
  min-height: 0;
}

/* 详情页签加载占位：占满可视高度，避免空白闪屏 */
.hp-detail-loading {
  position: relative;
  flex: 1;
  min-height: 320px;
  background: var(--el-bg-color);
  border-radius: 6px;
}

.hp-detail-loading__empty {
  display: flex;
  flex-direction: column;
  gap: 12px;
  align-items: center;
  justify-content: center;
  height: 100%;
  min-height: 320px;
  color: var(--el-text-color-regular);
}

.hp-patient {
  display: flex;
  flex-direction: column;
  gap: 2px;
  align-items: center;
  line-height: 1.35;
}

.hp-patient__name {
  color: var(--el-text-color-primary);
  font-size: 14px;
  font-weight: 600;
}

.hp-patient__ipt {
  color: var(--el-text-color-primary);
  font-size: 13px;
  font-weight: 400;
}

/* 证件/医保：辅文 ≥13，空值 --（02 / 08 §12.4） */
.hp-id-ins {
  display: flex;
  flex-direction: column;
  gap: 2px;
  width: 100%;
  min-width: 0;
  font-variant-numeric: tabular-nums;
}

.hp-id-ins__row {
  display: flex;
  gap: 6px;
  align-items: center;
  min-width: 0;
  overflow: hidden;
  line-height: 20px;
  white-space: nowrap;
}

.hp-id-ins__label {
  flex-shrink: 0;
  width: 32px;
  color: var(--el-text-color-regular);
  font-size: 13px;
}

.hp-id-ins__value {
  min-width: 0;
  overflow: hidden;
  color: var(--el-text-color-primary);
  font-size: 14px;
  text-overflow: ellipsis;
}

.hp-time {
  color: var(--el-text-color-primary);
  font-variant-numeric: tabular-nums;
}

.hp-diagnosis {
  display: flex;
  gap: 6px;
  align-items: baseline;
  min-width: 0;
}

.hp-diagnosis__first {
  overflow: hidden;
  color: var(--el-text-color-primary);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.hp-diagnosis__more {
  flex-shrink: 0;
  color: var(--el-text-color-regular);
  font-size: 13px;
}
</style>
