<script lang="ts" setup>
/**
 * 药品目录列表（L2）：L2ListShell + L2QueryBar，弹窗编辑与导入导出。
 */
import type { MedicationCatalogInitResponse, MedicationCatalogItem } from '#/api';
import type { MedicationCatalogImportProgressResult } from '#/api';

import { computed, onActivated, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';

import { Page } from '@zxplat/common-ui';
import { formatDateTime } from '@zxplat/utils';

import {
  ElButton,
  ElDialog,
  ElInput,
  ElMessage,
  ElMessageBox,
  ElOption,
  ElProgress,
  ElSelect,
  ElTable,
  ElTableColumn,
  ElTag,
} from 'element-plus';

import {
  deleteMedicationCatalogApi,
  downloadMedicationCatalogImportErrorFileApi,
  downloadMedicationCatalogImportTemplateApi,
  exportMedicationCatalogApi,
  getImportMedicationCatalogProgressApi,
  medicationCatalogInitApi,
  pageMedicationCatalogApi,
  startImportMedicationCatalogApi,
  startMedicationCatalogApi,
  stopMedicationCatalogApi,
} from '#/api';
import CatalogLotPriceDialog from '#/views/basic/catalog/catalog-lot-price-dialog.vue';
import { resolveCatalogRecordNavigation } from '#/views/basic/catalog/catalog-record-nav';
import MedicationCatalogEditDialog from '#/views/basic/medicationcatalog/medication-catalog-edit-dialog.vue';
import { PublicationStatusCode } from '#/constants/domain/publication-status';
import { parsePagedRowsFromApiData } from '#/utils/api/unwrap-paged-response';
import { MEDICATION_CATALOG_EXPORT_COLUMNS } from '#/utils/export/catalog-excel-export-columns';
import { downloadBinaryExportFile } from '#/utils/export/download-binary-export';
import { formatMoneyUnitPriceDisplay } from '#/utils/format/money-scale';

import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import L2QueryBar from '#/views/demo/ui-spec/l2-list/l2-query-bar.vue';
import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';
import {
  ETHNIC_MEDICINE_TYPE_OPTIONS,
  formatEthnicMedicineTypeLabel,
} from './ethnic-medicine-type';
import { medicationCatalogPageConfig } from '#/views/basic/medicationcatalog/medication-catalog-page.config';

defineOptions({ name: 'BasicMedicationCatalogIndex' });

/** 民族药类型：产品默认关，博得院点 override 打开 */
const showEthnicMedicineType = medicationCatalogPageConfig.showEthnicMedicineType;

const route = useRoute();
const router = useRouter();

interface CategoryOptionItem {
  children?: CategoryOptionItem[];
  info?: string;
  label?: string;
  name?: string;
  text?: string;
  value: number | string;
}

interface SelectOption {
  label: string;
  value: string;
}

/** 后端启用接口仅允许 INACTIVE 停用态 */
function isMedicationPublicationActive(row: MedicationCatalogItem): boolean {
  return row.statusEnum === PublicationStatusCode.ACTIVE;
}

/** 是否停用态（可启用） */
function isMedicationPublicationRetired(row: MedicationCatalogItem): boolean {
  return row.statusEnum === PublicationStatusCode.INACTIVE;
}

const queryParams = ref({
  pageNo: 1,
  pageSize: 20,
  keyword: '',
  categoryCode: '',
  keyDrugType: '',
  medicinePropertyCode: '',
  statusEnum: '',
  ybMatchFlag: '',
  ybNo: '',
  /** 民族药类型（博得院点）；空表示不限 */
  ethnicMedicineTypeCode: '',
});

const tableData = ref<MedicationCatalogItem[]>([]);
const loading = ref(false);
const total = ref(0);
const selectedRows = ref<MedicationCatalogItem[]>([]);
const initOptions = ref<MedicationCatalogInitResponse>({} as MedicationCatalogInitResponse);

const catalogEditOpen = ref(false);
const catalogEditMedId = ref('');
const catalogNavLoading = ref(false);

const lotPriceOpen = ref(false);
const lotPriceItemId = ref('');
const lotPriceItemName = ref('');
const lotPriceCategoryCode = ref('');

const importFileInputRef = ref<HTMLInputElement | null>(null);
const importLoading = ref(false);
const exportLoading = ref(false);
const importProgressVisible = ref(false);
const importProgress = ref<MedicationCatalogImportProgressResult | null>(null);

const PROGRESS_POLL_INTERVAL_MS = 500;

/** 当前页药品 id，供编辑弹窗上下翻 */
const catalogNavIds = computed(() =>
  tableData.value.map((row) => String(row.medicationDefId ?? '').trim()).filter(Boolean),
);

/** 将树形分类选项展平为下拉框选项 */
function flattenCategorySelectOptions(
  options: CategoryOptionItem[] | null | undefined,
  depth = 0,
): SelectOption[] {
  if (!options || !Array.isArray(options)) {
    return [];
  }
  const prefix = depth > 0 ? `${'　'.repeat(depth)}` : '';
  const result: SelectOption[] = [];
  for (const item of options) {
    const label = item.label || item.info || item.text || item.name || String(item.value);
    result.push({ label: `${prefix}${label}`, value: String(item.value) });
    if (item.children?.length) {
      result.push(...flattenCategorySelectOptions(item.children, depth + 1));
    }
  }
  return result;
}

const categoryCodeOptions = computed(() =>
  flattenCategorySelectOptions(
    initOptions.value?.medicationCategoryCodeOptions as CategoryOptionItem[] | undefined,
  ),
);

const showOneRetreatTwoAntiFlag =
  medicationCatalogPageConfig.showOneRetreatTwoAntiFlag !== false;

const keyDrugTypeOptions: SelectOption[] = [
  { label: '全部', value: '' },
  { label: '基药', value: 'BASIC' },
  { label: '国家重点监控药品', value: 'NATIONAL_MONITOR' },
  { label: '集采药品', value: 'CENTRAL_PURCHASE' },
  { label: '抗生素', value: 'ANTIBIOTIC' },
  ...(showOneRetreatTwoAntiFlag
    ? [{ label: '一退两抗', value: 'ONE_RETREAT_TWO_ANTI' }]
    : []),
];

const medicinePropertyOptions: SelectOption[] = [
  { label: '全部', value: '' },
  { label: '麻醉药品', value: 'NARCOTIC' },
  { label: '一类精神药品', value: 'PSYCH_ONE' },
  { label: '二类精神药品', value: 'PSYCH_TWO' },
];

const statusOptions: SelectOption[] = [
  { label: '全部', value: '' },
  { label: '已启用', value: PublicationStatusCode.ACTIVE },
  { label: '已停用', value: PublicationStatusCode.INACTIVE },
];

const ybMatchOptions: SelectOption[] = [
  { label: '全部', value: '' },
  { label: '已对码', value: 'true' },
  { label: '未对码', value: 'false' },
];

const importProgressPercent = computed(() => {
  const p = importProgress.value?.percent;
  if (typeof p === 'number' && Number.isFinite(p)) {
    return Math.min(100, Math.max(0, Math.round(p)));
  }
  return 0;
});

const importProgressText = computed(() => {
  const p = importProgress.value;
  if (!p) {
    return '';
  }
  if (p.total != null && p.total > 0 && p.processed != null) {
    return `${p.processed}/${p.total} · ${p.message || '导入中…'}`;
  }
  return p.message || '导入中…';
});

const importProgressBarStatus = computed(() => {
  const status = importProgress.value?.status;
  if (status === 'FAILED') {
    return 'exception';
  }
  if (status === 'SUCCEEDED') {
    return 'success';
  }
  return undefined;
});

/** 空串筛选项不传后端 */
function emptyToUndefined(raw: string): string | undefined {
  const s = String(raw ?? '').trim();
  return s === '' ? undefined : s;
}

/** 医保对码筛选归一 */
function normalizeYbMatchFlagForApi(raw: string): boolean | undefined {
  const s = String(raw ?? '').trim().toLowerCase();
  if (s === '') {
    return undefined;
  }
  if (s === 'true' || s === '1') {
    return true;
  }
  if (s === 'false' || s === '0') {
    return false;
  }
  return undefined;
}

/** 列表「是否对码」文案 */
function formatYbMatchedText(flag: unknown): string {
  if (flag === true || flag === 1 || flag === '1') {
    return '是';
  }
  if (typeof flag === 'string' && flag.trim().toLowerCase() === 'true') {
    return '是';
  }
  return '否';
}

/** 列表创建时间 */
function formatCreatedAt(value: unknown): string {
  if (value === null || value === undefined || value === '') {
    return '--';
  }
  return formatDateTime(value as string) || '--';
}

/** 价格列：金额/单位 */
function formatRetailPriceWithUnit(price: unknown, unitText: unknown): string {
  if (price === null || price === undefined || price === '') {
    return '--';
  }
  const formatted = formatMoneyUnitPriceDisplay(price, 2);
  if (!formatted) {
    return String(price);
  }
  const unit = typeof unitText === 'string' && unitText.trim() ? unitText.trim() : '';
  return unit ? `${formatted}/${unit}` : formatted;
}

/** 状态 Tag 类型 */
function getStatusTagType(statusEnum: unknown): 'danger' | 'info' | 'success' | 'warning' {
  if (statusEnum === PublicationStatusCode.ACTIVE) {
    return 'success';
  }
  if (statusEnum === PublicationStatusCode.INACTIVE) {
    return 'warning';
  }
  if (statusEnum === PublicationStatusCode.DISCARDED) {
    return 'danger';
  }
  return 'info';
}

/** 序号（跨页连续） */
function rowIndexMethod(index: number): number {
  return (queryParams.value.pageNo - 1) * queryParams.value.pageSize + index + 1;
}

function sleep(ms: number) {
  return new Promise<void>((resolve) => {
    setTimeout(resolve, ms);
  });
}

function isTooManyRequestsError(error: unknown): boolean {
  const err = error as { response?: { status?: number }; code?: number };
  return err.response?.status === 429 || err.code === 429;
}

/** File → 纯 base64 */
function readFileAsBase64(file: File): Promise<string> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.addEventListener('load', () => {
      const result = String(reader.result ?? '');
      const comma = result.indexOf(',');
      if (comma >= 0) {
        resolve(result.slice(comma + 1));
        return;
      }
      resolve(result);
    });
    reader.addEventListener('error', () => reject(reader.error ?? new Error('读取文件失败')));
    reader.readAsDataURL(file);
  });
}

/** 重点药类型/民族药类型筛选归一 */
function normalizeKeyDrugTypeForApi(raw: unknown): string | undefined {
  if (raw === undefined || raw === null) {
    return undefined;
  }
  const s = String(raw).trim();
  if (s === '' || s === '全部') {
    return undefined;
  }
  return s;
}

/** 医保编码筛选归一 */
function normalizeYbNoForApi(raw: unknown): string | undefined {
  if (raw === undefined || raw === null) {
    return undefined;
  }
  const s = String(raw).trim();
  return s === '' ? undefined : s;
}

/** 拉取列表 */
async function handleQuery() {
  loading.value = true;
  try {
    const response = await pageMedicationCatalogApi({
      pageNo: queryParams.value.pageNo,
      pageSize: queryParams.value.pageSize,
      keyword: emptyToUndefined(queryParams.value.keyword),
      categoryCode: emptyToUndefined(queryParams.value.categoryCode),
      keyDrugType: emptyToUndefined(queryParams.value.keyDrugType),
      medicinePropertyCode: emptyToUndefined(queryParams.value.medicinePropertyCode),
      statusEnum: emptyToUndefined(queryParams.value.statusEnum),
      ybMatchFlag: normalizeYbMatchFlagForApi(queryParams.value.ybMatchFlag),
      ybNo: normalizeYbNoForApi(queryParams.value.ybNo),
      ethnicMedicineTypeCode: showEthnicMedicineType
        ? normalizeKeyDrugTypeForApi(queryParams.value.ethnicMedicineTypeCode)
        : undefined,
    });
    const parsed = parsePagedRowsFromApiData<MedicationCatalogItem>(response.data);
    tableData.value = parsed.content;
    total.value = parsed.totalCount;
  } catch (error) {
    console.error('查询失败:', error);
    ElMessage.error('查询失败，请稍后重试');
    tableData.value = [];
    total.value = 0;
  } finally {
    loading.value = false;
  }
}

/** 搜索：回第一页再查 */
function handleSearch() {
  queryParams.value.pageNo = 1;
  void handleQuery();
}

/** 重置条件并查询 */
function handleReset() {
  const pageSize = queryParams.value.pageSize;
  queryParams.value = {
    pageNo: 1,
    pageSize,
    keyword: '',
    categoryCode: '',
    keyDrugType: '',
    medicinePropertyCode: '',
    statusEnum: '',
    ybMatchFlag: '',
    ybNo: '',
    ethnicMedicineTypeCode: '',
  };
  void handleQuery();
}

/** 下拉 change 即搜 */
function handleFilterChange() {
  queryParams.value.pageNo = 1;
  void handleQuery();
}

/** 关键词回车搜索 */
function handleKeywordEnter() {
  handleSearch();
}

/** 分页变更 */
function handlePagination(payload: { page: number; limit: number }) {
  queryParams.value.pageNo = payload.page;
  queryParams.value.pageSize = payload.limit;
  void handleQuery();
}

/** 勾选变更 */
function handleSelectionChange(rows: MedicationCatalogItem[]) {
  selectedRows.value = rows;
}

/** 打开新增/编辑弹窗 */
function openCatalogEditor(medicationDefId: string) {
  if (medicationDefId !== 'new' && !medicationDefId) {
    ElMessage.warning('缺少药品ID');
    return;
  }
  catalogEditMedId.value = medicationDefId;
  catalogEditOpen.value = true;
}

/** 弹窗上一个/下一个 */
async function handleCatalogNavigate(direction: -1 | 1) {
  const plan = resolveCatalogRecordNavigation({
    recordIds: catalogNavIds.value,
    currentId: catalogEditMedId.value,
    direction,
    pageNo: queryParams.value.pageNo,
    pageSize: queryParams.value.pageSize,
    listTotal: total.value,
  });
  if (plan.kind === 'none') {
    return;
  }
  if (plan.kind === 'same-page') {
    openCatalogEditor(plan.id);
    return;
  }
  catalogNavLoading.value = true;
  try {
    queryParams.value.pageNo = plan.targetPageNo;
    await handleQuery();
    const ids = catalogNavIds.value;
    const targetId = plan.pick === 'first' ? ids[0] : ids[ids.length - 1];
    if (!targetId) {
      ElMessage.warning(direction === 1 ? '下一页没有可编辑记录' : '上一页没有可编辑记录');
      return;
    }
    openCatalogEditor(targetId);
  } finally {
    catalogNavLoading.value = false;
  }
}

function handleAdd() {
  openCatalogEditor('new');
}

function handleRowClick(row: MedicationCatalogItem) {
  openCatalogEditor(String(row.medicationDefId || ''));
}

function handleCatalogFormSuccess() {
  void handleQuery();
}

function handleViewLotPrices(row: MedicationCatalogItem) {
  const id = String(row.medicationDefId || '');
  if (!id) {
    ElMessage.warning('缺少药品ID');
    return;
  }
  lotPriceItemId.value = id;
  lotPriceItemName.value = typeof row.name === 'string' ? row.name : '';
  lotPriceCategoryCode.value = String(row.categoryCode ?? '').trim();
  lotPriceOpen.value = true;
}

/** 下载药品目录导入模板（v1.2） */
async function handleDownloadImportTemplate() {
  try {
    const data = await downloadMedicationCatalogImportTemplateApi();
    if (!data?.fileBytes?.trim()) {
      ElMessage.warning('模板内容为空，请稍后重试');
      return;
    }
    downloadBinaryExportFile(data, data.fileName ?? '药品目录导入模板_v1.2.xlsx');
    ElMessage.success('模板已下载');
  } catch (error) {
    console.error('下载导入模板失败:', error);
    ElMessage.error('下载导入模板失败，请稍后重试');
  }
}

async function handleExportCatalog() {
  exportLoading.value = true;
  try {
    const result = await exportMedicationCatalogApi({
      keyword: emptyToUndefined(queryParams.value.keyword),
      categoryCode: emptyToUndefined(queryParams.value.categoryCode),
      keyDrugType: emptyToUndefined(queryParams.value.keyDrugType),
      medicinePropertyCode: emptyToUndefined(queryParams.value.medicinePropertyCode),
      statusEnum: emptyToUndefined(queryParams.value.statusEnum),
      ybMatchFlag: normalizeYbMatchFlagForApi(queryParams.value.ybMatchFlag),
      ybNo: emptyToUndefined(queryParams.value.ybNo),
      exportColumns: MEDICATION_CATALOG_EXPORT_COLUMNS,
    });
    if (!result?.fileBytes?.trim()) {
      ElMessage.warning('导出内容为空');
      return;
    }
    downloadBinaryExportFile(result, result.fileName ?? '药品目录导出.xlsx');
    if (result.truncated) {
      ElMessage.warning(
        `已导出 ${result.exportedRowCount ?? 0} 条（已达上限，结果已截断，请缩小筛选后再导）`,
      );
      return;
    }
    ElMessage.success(`已导出 ${result.exportedRowCount ?? 0} 条`);
  } catch (error) {
    console.error('导出药品目录失败:', error);
    ElMessage.error('导出失败，请稍后重试');
  } finally {
    exportLoading.value = false;
  }
}

function handleImportClick() {
  importFileInputRef.value?.click();
}

async function pollImportUntilSettled(
  jobId: string,
): Promise<MedicationCatalogImportProgressResult> {
  const maxRounds = 3600;
  for (let i = 0; i < maxRounds; i += 1) {
    try {
      const progress = await getImportMedicationCatalogProgressApi(jobId);
      importProgress.value = progress;
      const status = progress.status || '';
      if (status === 'SUCCEEDED' || status === 'FAILED') {
        return progress;
      }
    } catch (error) {
      if (isTooManyRequestsError(error)) {
        await sleep(PROGRESS_POLL_INTERVAL_MS * 2);
        continue;
      }
      throw error;
    }
    await sleep(PROGRESS_POLL_INTERVAL_MS);
  }
  throw new Error('导入超时，请稍后刷新列表确认是否已写入');
}

async function handleImportFailure(progress: MedicationCatalogImportProgressResult) {
  const message = progress.message || '导入失败';
  const token = progress.errorFileToken;
  if (token) {
    try {
      await ElMessageBox.confirm(
        `${message}\n可下载带「错误说明」列的原表，修改后整文件重传。`,
        '导入失败',
        {
          confirmButtonText: '下载错误标注表',
          cancelButtonText: '关闭',
          type: 'warning',
        },
      );
      const fileResult = await downloadMedicationCatalogImportErrorFileApi(token);
      if (!fileResult?.fileBytes?.trim()) {
        ElMessage.warning('错误标注文件为空或已过期');
        return;
      }
      downloadBinaryExportFile(fileResult, fileResult.fileName ?? '药品目录导入_错误标注.xlsx');
    } catch (boxError) {
      if (boxError !== 'cancel') {
        console.error('下载错误标注表失败:', boxError);
      }
    }
    return;
  }
  ElMessage.error(message);
}

async function handleImportFileChange(event: Event) {
  const input = event.target as HTMLInputElement;
  const file = input.files?.[0];
  input.value = '';
  if (!file) {
    return;
  }
  const lowerName = file.name.toLowerCase();
  if (!lowerName.endsWith('.xlsx')) {
    ElMessage.warning('请上传 .xlsx 格式的导入模板');
    return;
  }
  importLoading.value = true;
  importProgressVisible.value = true;
  importProgress.value = { status: 'PENDING', percent: 0, message: '准备上传…' };
  try {
    const fileBytes = await readFileAsBase64(file);
    const started = await startImportMedicationCatalogApi({
      fileBytes,
      fileName: file.name,
    });
    const jobId = started?.jobId;
    if (!jobId) {
      throw new Error('启动导入失败：未返回任务号');
    }
    const progress = await pollImportUntilSettled(String(jobId));
    if (progress.status === 'SUCCEEDED') {
      ElMessage.success(`导入成功 ${progress.successCount ?? 0} 条`);
      await handleQuery();
      importProgressVisible.value = false;
      return;
    }
    await handleImportFailure(progress);
  } catch (error: unknown) {
    console.error('导入失败:', error);
    const err = error as { message?: string };
    ElMessage.error(err.message || '导入失败，请稍后重试');
  } finally {
    importLoading.value = false;
    if (importProgress.value?.status === 'SUCCEEDED') {
      importProgress.value = null;
    }
  }
}

async function handleStart(row: MedicationCatalogItem) {
  if (!row.medicationDefId) {
    ElMessage.warning('缺少药品ID');
    return;
  }
  try {
    await startMedicationCatalogApi([String(row.medicationDefId)]);
    ElMessage.success('启用成功');
    void handleQuery();
  } catch (error) {
    console.error('启用失败:', error);
    ElMessage.error('启用失败，请稍后重试');
  }
}

async function handleStop(row: MedicationCatalogItem) {
  if (!row.medicationDefId) {
    ElMessage.warning('缺少药品ID');
    return;
  }
  try {
    await stopMedicationCatalogApi([String(row.medicationDefId)]);
    ElMessage.success('停用成功');
    void handleQuery();
  } catch (error) {
    console.error('停用失败:', error);
    ElMessage.error('停用失败，请稍后重试');
  }
}

async function handleBatchStart() {
  if (selectedRows.value.length === 0) {
    ElMessage.warning('请先选择要启用的药品');
    return;
  }
  const ids = selectedRows.value
    .filter((row) => isMedicationPublicationRetired(row) && row.medicationDefId)
    .map((row) => String(row.medicationDefId));
  if (ids.length === 0) {
    ElMessage.warning('所选药品中没有处于「停用」状态的可启用项');
    return;
  }
  try {
    await startMedicationCatalogApi(ids);
    ElMessage.success(`成功启用 ${ids.length} 个药品`);
    selectedRows.value = [];
    void handleQuery();
  } catch (error) {
    console.error('批量启用失败:', error);
    ElMessage.error('批量启用失败，请稍后重试');
  }
}

async function handleBatchStop() {
  if (selectedRows.value.length === 0) {
    ElMessage.warning('请先选择要停用的药品');
    return;
  }
  const ids = selectedRows.value
    .filter((row) => isMedicationPublicationActive(row) && row.medicationDefId)
    .map((row) => String(row.medicationDefId));
  if (ids.length === 0) {
    ElMessage.warning('所选药品中没有处于「已启用」状态的可停用项');
    return;
  }
  try {
    await stopMedicationCatalogApi(ids);
    ElMessage.success(`成功停用 ${ids.length} 个药品`);
    selectedRows.value = [];
    void handleQuery();
  } catch (error) {
    console.error('批量停用失败:', error);
    ElMessage.error('批量停用失败，请稍后重试');
  }
}

async function doDeleteByIds(ids: string[]) {
  if (ids.length === 0) {
    ElMessage.warning('请先选择要删除的药品');
    return;
  }
  await ElMessageBox.confirm(`确定要删除选中的 ${ids.length} 条药品吗？删除后无法恢复！`, '提示', {
    confirmButtonText: '确定',
    cancelButtonText: '取消',
    type: 'warning',
  });
  await deleteMedicationCatalogApi(ids);
  ElMessage.success('删除成功');
  selectedRows.value = [];
  await handleQuery();
}

async function handleDelete() {
  const ids = selectedRows.value
    .map((row) => row.medicationDefId)
    .filter(Boolean)
    .map(String);
  try {
    await doDeleteByIds(ids);
  } catch (error: unknown) {
    if (error !== 'cancel') {
      console.error('删除失败:', error);
      const err = error as { msg?: string; message?: string };
      ElMessage.error(err.msg || err.message || '删除失败，请稍后重试');
    }
  }
}

async function handleRowDelete(row: MedicationCatalogItem) {
  if (!row.medicationDefId) {
    ElMessage.warning('缺少药品ID');
    return;
  }
  try {
    await doDeleteByIds([String(row.medicationDefId)]);
  } catch (error: unknown) {
    if (error !== 'cancel') {
      console.error('删除失败:', error);
      const err = error as { msg?: string; message?: string };
      ElMessage.error(err.msg || err.message || '删除失败，请稍后重试');
    }
  }
}

/** 目录检查等引导跳转：按 openId 打开编辑，或按 keyword 预填检索 */
async function applyRouteDeepLink() {
  const openId = String(route.query.openId ?? '').trim();
  const keyword = String(route.query.keyword ?? '').trim();
  if (keyword) {
    queryParams.value.keyword = keyword;
  }
  if (openId) {
    openCatalogEditor(openId);
  }
  if (openId || keyword) {
    const nextQuery = { ...route.query };
    delete nextQuery.openId;
    delete nextQuery.keyword;
    void router.replace({ path: route.path, query: nextQuery });
  }
  if (keyword && !openId) {
    void handleQuery();
  }
}

/** 初始化选项并首查 */
async function initPage() {
  try {
    const response = await medicationCatalogInitApi();
    initOptions.value = response.data || ({} as MedicationCatalogInitResponse);
  } catch (error) {
    console.error('初始化失败:', error);
  }
  await handleQuery();
}

onActivated(() => {
  const needRefresh = sessionStorage.getItem('medicationCatalogRefresh');
  if (needRefresh === 'true') {
    sessionStorage.removeItem('medicationCatalogRefresh');
    void handleQuery();
  }
});

watch(
  () => [route.query.openId, route.query.keyword],
  () => {
    if (String(route.query.openId ?? '').trim() || String(route.query.keyword ?? '').trim()) {
      void applyRouteDeepLink();
    }
  },
);

void initPage();
void applyRouteDeepLink();
</script>

<template>
  <Page
    auto-content-height
    content-class="relative flex h-full min-h-0 flex-col overflow-hidden !bg-white !p-0"
  >
    <L2ListShell
      :total="total"
      :page-no="queryParams.pageNo"
      :page-size="queryParams.pageSize"
      :page-sizes="[10, 20, 50]"
      @pagination="handlePagination"
    >
      <template #query>
        <L2QueryBar :searching="loading" @search="handleSearch" @reset="handleReset">
          <L2QueryField label="关键词">
            <ElInput
              v-model="queryParams.keyword"
              clearable
              placeholder="药品名称或编码"
              @keyup.enter="handleKeywordEnter"
              @clear="handleSearch"
            />
          </L2QueryField>
          <L2QueryField label="药品分类">
            <ElSelect
              v-model="queryParams.categoryCode"
              clearable
              filterable
              placeholder="全部"
              @change="handleFilterChange"
            >
              <ElOption
                v-for="opt in categoryCodeOptions"
                :key="opt.value"
                :label="opt.label"
                :value="opt.value"
              />
            </ElSelect>
          </L2QueryField>
          <L2QueryField v-if="showEthnicMedicineType" label="民族药类型">
            <ElSelect
              v-model="queryParams.ethnicMedicineTypeCode"
              clearable
              placeholder="全部"
              @change="handleFilterChange"
            >
              <ElOption
                v-for="opt in ETHNIC_MEDICINE_TYPE_OPTIONS"
                :key="opt.value || 'all'"
                :label="opt.label"
                :value="opt.value"
              />
            </ElSelect>
          </L2QueryField>
          <L2QueryField label="重点药">
            <ElSelect
              v-model="queryParams.keyDrugType"
              clearable
              placeholder="全部"
              @change="handleFilterChange"
            >
              <ElOption
                v-for="opt in keyDrugTypeOptions"
                :key="opt.value || 'all'"
                :label="opt.label"
                :value="opt.value"
              />
            </ElSelect>
          </L2QueryField>
          <L2QueryField label="药品性质">
            <ElSelect
              v-model="queryParams.medicinePropertyCode"
              clearable
              placeholder="全部"
              @change="handleFilterChange"
            >
              <ElOption
                v-for="opt in medicinePropertyOptions"
                :key="opt.value || 'all'"
                :label="opt.label"
                :value="opt.value"
              />
            </ElSelect>
          </L2QueryField>
          <L2QueryField label="启用状态">
            <ElSelect
              v-model="queryParams.statusEnum"
              clearable
              placeholder="全部"
              @change="handleFilterChange"
            >
              <ElOption
                v-for="opt in statusOptions"
                :key="opt.value || 'all'"
                :label="opt.label"
                :value="opt.value"
              />
            </ElSelect>
          </L2QueryField>
          <L2QueryField label="医保对码">
            <ElSelect
              v-model="queryParams.ybMatchFlag"
              clearable
              placeholder="全部"
              @change="handleFilterChange"
            >
              <ElOption
                v-for="opt in ybMatchOptions"
                :key="opt.value || 'all'"
                :label="opt.label"
                :value="opt.value"
              />
            </ElSelect>
          </L2QueryField>
          <L2QueryField label="医保编码">
            <ElInput
              v-model="queryParams.ybNo"
              clearable
              placeholder="请输入医保编码"
              @keyup.enter="handleKeywordEnter"
              @clear="handleSearch"
            />
          </L2QueryField>
        </L2QueryBar>
      </template>

      <template #toolbar>
        <ElButton type="primary" @click="handleAdd">新增</ElButton>
        <ElButton :loading="importLoading" @click="handleDownloadImportTemplate">
          下载导入模板
        </ElButton>
        <ElButton :loading="importLoading" @click="handleImportClick">导入</ElButton>
        <ElButton :loading="exportLoading" @click="handleExportCatalog">导出</ElButton>
        <ElButton @click="handleBatchStart">批量启用</ElButton>
        <ElButton @click="handleBatchStop">批量停用</ElButton>
        <ElButton type="danger" plain @click="handleDelete">删除</ElButton>
        <input
          ref="importFileInputRef"
          type="file"
          accept=".xlsx,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
          class="sr-only"
          tabindex="-1"
          aria-hidden="true"
          @change="handleImportFileChange"
        />
      </template>

      <ElTable
        v-loading="loading"
        class="l2-med-table h-full"
        height="100%"
        :data="tableData"
        border
        stripe
        row-key="medicationDefId"
        highlight-current-row
        :header-cell-style="{
          background: '#f5f7fa',
          color: '#303133',
          fontWeight: '600',
          borderColor: '#b0b5bf',
        }"
        :cell-style="{ borderColor: '#b0b5bf' }"
        @selection-change="handleSelectionChange"
      >
        <ElTableColumn type="selection" width="48" align="center" fixed="left" />
        <ElTableColumn
          type="index"
          label="序号"
          width="56"
          align="center"
          :index="rowIndexMethod"
        />
        <ElTableColumn
          prop="busNo"
          label="编码"
          width="140"
          align="center"
          show-overflow-tooltip
        />
        <ElTableColumn prop="name" label="项目名" min-width="160" align="center">
          <template #default="{ row }">
            <a
              href="javascript:void(0)"
              class="text-primary cursor-pointer hover:underline"
              @click="handleRowClick(row)"
            >
              {{ row.name || '--' }}
            </a>
          </template>
        </ElTableColumn>
        <ElTableColumn
          prop="specification"
          label="规格"
          width="120"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ row.specification || '--' }}
          </template>
        </ElTableColumn>
        <ElTableColumn
          prop="purchaseUnitRatio"
          label="采购拆零比例"
          width="110"
          align="right"
          header-align="right"
        >
          <template #default="{ row }">
            {{ row.purchaseUnitRatio ?? '--' }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="statusEnum" label="状态" width="88" align="center">
          <template #default="{ row }">
            <ElTag :type="getStatusTagType(row.statusEnum)" effect="plain">
              {{ row.statusEnum_enumText || '未知' }}
            </ElTag>
          </template>
        </ElTableColumn>
        <ElTableColumn
          prop="categoryCode_dictText"
          label="分类"
          width="100"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ row.categoryCode_dictText || '--' }}
          </template>
        </ElTableColumn>
        <ElTableColumn
          v-if="showEthnicMedicineType"
          prop="ethnicMedicineTypeCode"
          label="民族药类型"
          width="100"
          align="center"
        >
          <template #default="{ row }">
            {{ formatEthnicMedicineTypeLabel(row.ethnicMedicineTypeCode) }}
          </template>
        </ElTableColumn>
        <ElTableColumn
          prop="manufacturerText"
          label="生产厂家"
          min-width="140"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ row.manufacturerText || '--' }}
          </template>
        </ElTableColumn>
        <ElTableColumn
          prop="retailPrice"
          label="价格"
          width="110"
          align="right"
          header-align="right"
        >
          <template #default="{ row }">
            {{ formatRetailPriceWithUnit(row.retailPrice, row.packageUnitCode_dictText) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="ybMatchFlag" label="是否对码" width="88" align="center">
          <template #default="{ row }">
            {{ formatYbMatchedText(row.ybMatchFlag) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="createdAt" label="创建时间" width="160" align="center">
          <template #default="{ row }">
            {{ formatCreatedAt(row.createdAt) }}
          </template>
        </ElTableColumn>
        <ElTableColumn label="操作" width="200" align="center" fixed="right">
          <template #default="{ row }">
            <div class="flex items-center justify-center gap-1">
              <ElButton type="primary" link @click="handleRowClick(row)">编辑</ElButton>
              <ElButton type="primary" link @click="handleViewLotPrices(row)">价格</ElButton>
              <ElButton
                v-if="isMedicationPublicationActive(row)"
                type="warning"
                link
                @click="handleStop(row)"
              >
                停用
              </ElButton>
              <ElButton
                v-else-if="isMedicationPublicationRetired(row)"
                type="success"
                link
                @click="handleStart(row)"
              >
                启用
              </ElButton>
              <ElButton type="danger" link @click="handleRowDelete(row)">删除</ElButton>
            </div>
          </template>
        </ElTableColumn>
      </ElTable>
    </L2ListShell>

    <MedicationCatalogEditDialog
      v-model="catalogEditOpen"
      :medication-def-id="catalogEditMedId"
      :init-options-source="initOptions"
      :record-ids="catalogNavIds"
      :page-no="queryParams.pageNo"
      :page-size="queryParams.pageSize"
      :list-total="total"
      :navigating="catalogNavLoading"
      @navigate="handleCatalogNavigate"
      @success="handleCatalogFormSuccess"
    />

    <CatalogLotPriceDialog
      v-model="lotPriceOpen"
      catalog-type="medication"
      :item-id="lotPriceItemId"
      :item-name="lotPriceItemName"
      :category-code="lotPriceCategoryCode"
    />

    <ElDialog
      v-model="importProgressVisible"
      title="药品目录导入"
      width="480px"
      :close-on-click-modal="false"
      :close-on-press-escape="false"
      :show-close="!importLoading"
    >
      <div class="space-y-3">
        <ElProgress
          :percentage="importProgressPercent"
          :status="importProgressBarStatus"
          :stroke-width="16"
          striped
          striped-flow
        />
        <p class="text-sm text-[var(--el-text-color-regular)]">{{ importProgressText }}</p>
        <ul
          v-if="importProgress?.errorMessages?.length"
          class="max-h-40 overflow-y-auto text-sm text-[var(--el-color-danger)]"
        >
          <li v-for="(line, idx) in importProgress.errorMessages" :key="idx">
            {{ line }}
          </li>
        </ul>
      </div>
      <template #footer>
        <ElButton v-if="!importLoading" type="primary" @click="importProgressVisible = false">
          关闭
        </ElButton>
      </template>
    </ElDialog>
  </Page>
</template>

<style scoped>
/*
 * 查询区收紧：Filter 默认 4 列 1fr 会把控件拉满；此处改密密列 + 控件上限宽。
 * 不走 SFC scoped 丢失风险：原子类在根上，关键规则写在本页 scoped 覆盖 Filter。
 */
.medication-catalog-page :deep(.table-layout-filter__form) {
  grid-template-columns: repeat(auto-fill, minmax(240px, 1fr));
  gap: 8px 12px;
}

.medication-catalog-page :deep(.table-layout-filter__form .el-form-item__content > .el-input),
.medication-catalog-page :deep(.table-layout-filter__form .el-form-item__content > .el-select) {
  width: 160px !important;
  max-width: 160px;
}

.medication-catalog-page :deep(.table-layout-filter__actions) {
  grid-column: auto;
}
</style>
