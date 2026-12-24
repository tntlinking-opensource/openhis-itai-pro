<script lang="ts" setup>
/**
 * 手术目录列表（L2）：左树右表 + L2ListShell。
 */
import type { ProcedureCatalogInitResponse, ProcedureCatalogItem } from '#/api';
import type { ClinicalProcV3ImportProgressResult, GeneralOpImportProgressResult } from '#/api';

import { computed, nextTick, ref } from 'vue';

import { Page } from '@zxplat/common-ui';

import { ElButton, ElInput, ElMessage, ElTable, ElTableColumn, ElTree } from 'element-plus';

import {
  batchDisableProcedureCatalogApi,
  batchEnableProcedureCatalogApi,
  deleteProcedureCatalogApi,
  getImportClinicalProcV3CatalogProgressApi,
  getImportGeneralOpCatalogProgressApi,
  initProcedureCatalogApi,
  pageProcedureCatalogApi,
  startImportClinicalProcV3CatalogApi,
  startImportGeneralOpCatalogApi,
} from '#/api';
import StatusEnumTag from '#/components/status-enum-tag.vue';
import { PublicationStatusCode } from '#/constants/domain/publication-status';
import { parsePagedRowsFromApiData } from '#/utils/api/unwrap-paged-response';
import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import L2QueryBar from '#/views/demo/ui-spec/l2-list/l2-query-bar.vue';
import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';

import EditDialog from './edit-dialog.vue';

defineOptions({ name: 'BasicProcedureCatalogIndex' });

/** 国家临床版手术 3.0 目录来源编码 */
const SOURCE_CLINICAL_PROC_V3 = 'clinical_proc_v3';
/** 医保手术与操作目录来源编码 */
const SOURCE_GENERAL_OP = 'general_op';

/** 侧栏「全部」节点 id */
const ALL_NODE_ID = '__ALL__';

interface SideTreeNode {
  id: string;
  label: string;
  value: string;
}

const queryParams = ref({
  pageNo: 1,
  pageSize: 20,
  keyword: '',
  sourceEnum: undefined as string | undefined,
});

const tableData = ref<ProcedureCatalogItem[]>([]);
const loading = ref(false);
const total = ref(0);
const selectedRows = ref<ProcedureCatalogItem[]>([]);
const tableRef = ref<InstanceType<typeof ElTable> | null>(null);
const editDialogVisible = ref(false);
const editFormData = ref<Partial<ProcedureCatalogItem>>({});
const importLoading = ref(false);
const importFileInputRef = ref<HTMLInputElement | null>(null);
const importProgressText = ref('');

const procedureCategoryList = ref<Array<{ label: string; value: number | string }>>([]);
const statusFlagOptions = ref<Array<{ label: string; value: number | string }>>([]);
const treeFilterKeyword = ref('');
const currentTreeKey = ref<string>(ALL_NODE_ID);
const treeRef = ref<InstanceType<typeof ElTree> | null>(null);

const showClinicalProcV3Import = computed(
  () => queryParams.value.sourceEnum === SOURCE_CLINICAL_PROC_V3,
);

const showGeneralOpImport = computed(() => queryParams.value.sourceEnum === SOURCE_GENERAL_OP);

/** 侧栏树（含「全部」） */
const sideTreeData = computed<SideTreeNode[]>(() => {
  const nodes = procedureCategoryList.value.map((item) => ({
    id: String(item.value),
    label: item.label,
    value: String(item.value),
  }));
  return [{ id: ALL_NODE_ID, label: '全部', value: ALL_NODE_ID }, ...nodes];
});

/** 侧栏过滤后的树 */
const filteredSideTreeData = computed(() => {
  const kw = treeFilterKeyword.value.trim().toLowerCase();
  if (!kw) {
    return sideTreeData.value;
  }
  return sideTreeData.value.filter((node) => node.label.toLowerCase().includes(kw));
});

/** File → 纯 base64（去掉 data URL 前缀） */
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

/** 延时工具 */
function sleep(ms: number) {
  return new Promise((resolve) => {
    setTimeout(resolve, ms);
  });
}

/** 轮询国家临床版手术 3.0 导入进度直至结束 */
async function pollClinicalProcV3ImportUntilSettled(
  jobId: string,
): Promise<ClinicalProcV3ImportProgressResult> {
  const maxAttempts = 600;
  for (let i = 0; i < maxAttempts; i += 1) {
    const progress = await getImportClinicalProcV3CatalogProgressApi(jobId);
    if (progress.status === 'SUCCEEDED' || progress.status === 'FAILED') {
      return progress;
    }
    await sleep(1000);
  }
  throw new Error('导入超时：后台任务仍在执行，请稍后刷新列表确认');
}

/** 轮询医保手术与操作目录导入进度直至结束 */
async function pollGeneralOpImportUntilSettled(
  jobId: string,
): Promise<GeneralOpImportProgressResult> {
  const maxAttempts = 600;
  for (let i = 0; i < maxAttempts; i += 1) {
    const progress = await getImportGeneralOpCatalogProgressApi(jobId);
    if (progress.status === 'SUCCEEDED' || progress.status === 'FAILED') {
      return progress;
    }
    await sleep(1000);
  }
  throw new Error('导入超时：后台任务仍在执行，请稍后刷新列表确认');
}

/** 序号（跨页连续） */
function rowIndexMethod(index: number): number {
  return (queryParams.value.pageNo - 1) * queryParams.value.pageSize + index + 1;
}

/** 清空表格勾选 */
function clearTableSelection() {
  tableRef.value?.clearSelection();
}

/** 拉取列表 */
async function handleQuery() {
  loading.value = true;
  try {
    const response = await pageProcedureCatalogApi({
      pageNo: queryParams.value.pageNo,
      pageSize: queryParams.value.pageSize,
      keyword: queryParams.value.keyword || undefined,
      sourceEnum: queryParams.value.sourceEnum || undefined,
    });

    const parsed = parsePagedRowsFromApiData<ProcedureCatalogItem>(response.data);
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

/** 重置查询条件（保留侧栏来源与每页条数） */
function handleReset() {
  const pageSize = queryParams.value.pageSize;
  const sourceEnum = queryParams.value.sourceEnum;
  queryParams.value = {
    pageNo: 1,
    pageSize,
    keyword: '',
    sourceEnum,
  };
  void handleQuery();
}

/** 关键词回车即搜 */
function handleKeywordEnter() {
  handleSearch();
}

/** 分页切换 */
function handlePagination(pagination: { limit: number; page: number }) {
  queryParams.value.pageNo = pagination.page;
  queryParams.value.pageSize = pagination.limit;
  void handleQuery();
}

/** 侧栏树节点点击：按手术来源分类（sourceEnum）筛选列表 */
function handleTreeNodeClick(data: SideTreeNode) {
  currentTreeKey.value = data.id;
  if (!data || data.id === ALL_NODE_ID) {
    queryParams.value.sourceEnum = undefined;
  } else {
    queryParams.value.sourceEnum = data.value || undefined;
  }
  queryParams.value.pageNo = 1;
  void handleQuery();
}

/** 表格多选变更 */
function handleSelectionChange(selection: ProcedureCatalogItem[]) {
  selectedRows.value = selection;
}

/** 打开新增弹窗 */
function handleAdd() {
  const source = queryParams.value.sourceEnum;
  editFormData.value = source ? { sourceEnum: source } : {};
  editDialogVisible.value = true;
}

/** 打开编辑弹窗 */
function handleEdit(row: ProcedureCatalogItem) {
  editFormData.value = { ...row };
  editDialogVisible.value = true;
}

/** 删除单条或批量删除 */
async function handleDelete(row?: ProcedureCatalogItem) {
  const ids = row && row.id ? [row.id] : selectedRows.value.map((item) => item.id).filter(Boolean);

  if (ids.length === 0) {
    ElMessage.warning('请先选择要删除的数据');
    return;
  }

  try {
    await Promise.all(ids.map((id) => deleteProcedureCatalogApi(String(id))));
    ElMessage.success('删除成功');
    selectedRows.value = [];
    await handleQuery();
    await nextTick();
    clearTableSelection();
  } catch (error) {
    console.error('删除失败:', error);
    ElMessage.error('删除失败，请稍后重试');
  }
}

/** 批量启用 */
async function handleEnable() {
  const ids = selectedRows.value.map((item) => item.id).filter(Boolean);
  if (ids.length === 0) {
    ElMessage.warning('请先选择要启用的数据');
    return;
  }
  try {
    await batchEnableProcedureCatalogApi(ids.map(String));
    ElMessage.success('启用成功');
    selectedRows.value = [];
    await handleQuery();
    await nextTick();
    clearTableSelection();
  } catch (error) {
    console.error('启用失败:', error);
    ElMessage.error('启用失败，请稍后重试');
  }
}

/** 批量停用 */
async function handleDisable() {
  const ids = selectedRows.value.map((item) => item.id).filter(Boolean);
  if (ids.length === 0) {
    ElMessage.warning('请先选择要停用的数据');
    return;
  }
  try {
    await batchDisableProcedureCatalogApi(ids.map(String));
    ElMessage.success('停用成功');
    selectedRows.value = [];
    await handleQuery();
    await nextTick();
    clearTableSelection();
  } catch (error) {
    console.error('停用失败:', error);
    ElMessage.error('停用失败，请稍后重试');
  }
}

/** 单行启用 */
async function handleStart(row: ProcedureCatalogItem) {
  if (!row.id) {
    ElMessage.warning('缺少ID');
    return;
  }
  try {
    await batchEnableProcedureCatalogApi([String(row.id)]);
    ElMessage.success('启用成功');
    await handleQuery();
  } catch (error) {
    console.error('启用失败:', error);
    ElMessage.error('启用失败，请稍后重试');
  }
}

/** 单行停用 */
async function handleStop(row: ProcedureCatalogItem) {
  if (!row.id) {
    ElMessage.warning('缺少ID');
    return;
  }
  try {
    await batchDisableProcedureCatalogApi([String(row.id)]);
    ElMessage.success('停用成功');
    await handleQuery();
  } catch (error) {
    console.error('停用失败:', error);
    ElMessage.error('停用失败，请稍后重试');
  }
}

/** 编辑保存成功后刷新列表 */
function handleEditSuccess() {
  void handleQuery();
}

/** 触发国临手术 3.0 文件选择 */
function handleImportClinicalProcV3Click() {
  importFileInputRef.value?.click();
}

/** 从医保导入手术与操作目录 */
async function handleImportGeneralOpClick() {
  importLoading.value = true;
  importProgressText.value = '正在启动…';
  try {
    const started = await startImportGeneralOpCatalogApi();
    const jobId = started?.jobId;
    if (!jobId) {
      throw new Error('启动导入失败：未返回任务号');
    }
    importProgressText.value = '后台导入中…';
    const progress = await pollGeneralOpImportUntilSettled(String(jobId));
    importProgressText.value = progress.message || '';
    if (progress.status === 'SUCCEEDED') {
      ElMessage.success(progress.message || `导入成功：共写入 ${progress.successCount ?? 0} 条`);
      await handleQuery();
      return;
    }
    ElMessage.error(progress.message || '导入失败');
  } catch (error: unknown) {
    console.error('从医保导入手术与操作失败:', error);
    const err = error as { message?: string };
    ElMessage.error(err.message || '导入失败，请稍后重试');
  } finally {
    importLoading.value = false;
    importProgressText.value = '';
  }
}

/** 上传并导入国家临床版手术 3.0 文件 */
async function handleImportClinicalProcV3File(event: Event) {
  const input = event.target as HTMLInputElement;
  const file = input.files?.[0];
  input.value = '';
  if (!file) {
    return;
  }
  const lowerName = file.name.toLowerCase();
  if (!lowerName.endsWith('.xls') && !lowerName.endsWith('.xlsx')) {
    ElMessage.warning('请上传 .xlsx（或 .xls） 格式的国家临床版手术3.0文件');
    return;
  }
  importLoading.value = true;
  importProgressText.value = '正在上传…';
  try {
    const fileBytes = await readFileAsBase64(file);
    const started = await startImportClinicalProcV3CatalogApi({
      fileBytes,
      fileName: file.name,
    });
    const jobId = started?.jobId;
    if (!jobId) {
      throw new Error('启动导入失败：未返回任务号');
    }
    importProgressText.value = '后台导入中…';
    const progress = await pollClinicalProcV3ImportUntilSettled(String(jobId));
    importProgressText.value = progress.message || '';
    if (progress.status === 'SUCCEEDED') {
      ElMessage.success(progress.message || `导入成功：共写入 ${progress.successCount ?? 0} 条`);
      await handleQuery();
      return;
    }
    ElMessage.error(progress.message || '导入失败');
  } catch (error: unknown) {
    console.error('导入国家临床版手术3.0失败:', error);
    const err = error as { message?: string };
    ElMessage.error(err.message || '导入失败，请稍后重试');
  } finally {
    importLoading.value = false;
    importProgressText.value = '';
  }
}

/** 页面初始化：分类树与首次查询 */
async function initPage() {
  try {
    const res = await initProcedureCatalogApi();
    const data: ProcedureCatalogInitResponse = res.data || ({} as ProcedureCatalogInitResponse);
    procedureCategoryList.value =
      (data.procedureCategoryList as Array<{ label: string; value: number | string }>) || [];
    statusFlagOptions.value =
      (data.statusFlagOptions as Array<{ label: string; value: number | string }>) || [];
  } catch (error) {
    console.error('初始化失败:', error);
  }
  await handleQuery();
  await nextTick();
  treeRef.value?.setCurrentKey(ALL_NODE_ID);
}

void initPage();
</script>

<template>
  <Page
    auto-content-height
    content-class="relative flex h-full min-h-0 flex-col overflow-hidden !bg-white !p-0"
  >
    <div class="l2-procedure-layout">
      <aside class="l2-procedure-sider">
        <div class="l2-procedure-sider__filter">
          <ElInput v-model="treeFilterKeyword" clearable placeholder="搜索分类" />
        </div>
        <div class="l2-procedure-sider__tree">
          <ElTree
            ref="treeRef"
            :data="filteredSideTreeData"
            node-key="id"
            highlight-current
            :current-node-key="currentTreeKey"
            :props="{ label: 'label', children: 'children' }"
            default-expand-all
            @node-click="handleTreeNodeClick"
          />
        </div>
      </aside>

      <L2ListShell
        class="l2-procedure-main"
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
                placeholder="请输入手术名称或编码"
                @keyup.enter="handleKeywordEnter"
                @clear="handleSearch"
              />
            </L2QueryField>
          </L2QueryBar>
        </template>

        <template #toolbar>
          <ElButton type="primary" @click="handleAdd">新增</ElButton>
          <ElButton @click="handleEnable">批量启用</ElButton>
          <ElButton @click="handleDisable">批量停用</ElButton>
          <ElButton
            v-if="showClinicalProcV3Import"
            type="primary"
            plain
            :loading="importLoading"
            @click="handleImportClinicalProcV3Click"
          >
            {{ importLoading ? importProgressText || '导入中…' : '导入国临手术3.0' }}
          </ElButton>
          <ElButton
            v-if="showGeneralOpImport"
            type="primary"
            plain
            :loading="importLoading"
            @click="handleImportGeneralOpClick"
          >
            {{ importLoading ? importProgressText || '导入中…' : '从医保导入' }}
          </ElButton>
          <input
            ref="importFileInputRef"
            type="file"
            accept=".xls,.xlsx,application/vnd.ms-excel,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            class="sr-only"
            tabindex="-1"
            aria-hidden="true"
            @change="handleImportClinicalProcV3File"
          />
        </template>

        <ElTable
          ref="tableRef"
          v-loading="loading"
          class="h-full"
          height="100%"
          :data="tableData"
          border
          stripe
          row-key="id"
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
            prop="procedureCode"
            label="编码"
            width="150"
            align="center"
            show-overflow-tooltip
          >
            <template #default="{ row }">
              {{ row.procedureCode || '--' }}
            </template>
          </ElTableColumn>
          <ElTableColumn
            prop="name"
            label="手术名称"
            min-width="180"
            align="center"
            show-overflow-tooltip
          >
            <template #default="{ row }">
              <a
                href="javascript:void(0)"
                class="text-primary cursor-pointer hover:underline"
                @click="handleEdit(row)"
              >
                {{ row.name || '--' }}
              </a>
            </template>
          </ElTableColumn>
          <ElTableColumn
            prop="clinicCode"
            label="国临码"
            width="140"
            align="center"
            show-overflow-tooltip
          >
            <template #default="{ row }">
              {{ row.clinicCode || '--' }}
            </template>
          </ElTableColumn>
          <ElTableColumn
            prop="ybNo"
            label="医保编码"
            width="140"
            align="center"
            show-overflow-tooltip
          >
            <template #default="{ row }">
              {{ row.ybNo || '--' }}
            </template>
          </ElTableColumn>
          <ElTableColumn prop="statusEnum" label="状态" width="90" align="center">
            <template #default="{ row }">
              <StatusEnumTag :status-enum="row.statusEnum" :status-text="row.statusEnum_enumText" />
            </template>
          </ElTableColumn>
          <ElTableColumn
            prop="description"
            label="说明"
            min-width="140"
            align="center"
            show-overflow-tooltip
          >
            <template #default="{ row }">
              {{ row.description || '--' }}
            </template>
          </ElTableColumn>
          <ElTableColumn label="操作" width="168" align="center" fixed="right">
            <template #default="{ row }">
              <ElButton type="primary" link @click="handleEdit(row)">编辑</ElButton>
              <ElButton
                v-if="row.statusEnum !== PublicationStatusCode.ACTIVE"
                type="success"
                link
                @click="handleStart(row)"
              >
                启用
              </ElButton>
              <ElButton v-else type="warning" link @click="handleStop(row)">停用</ElButton>
              <ElButton type="danger" link @click="handleDelete(row)">删除</ElButton>
            </template>
          </ElTableColumn>
        </ElTable>
      </L2ListShell>
    </div>

    <EditDialog
      v-model:visible="editDialogVisible"
      :form-data="editFormData"
      @success="handleEditSuccess"
    />
  </Page>
</template>

<style scoped>
/**
 * 左树右表：左右顶栏（侧栏过滤 / 右查询）同高同垫，控件垂直居中对齐。
 */
.l2-procedure-layout {
  --l2-procedure-topband-pad: 12px 12px 10px;
  --l2-procedure-topband-min-height: 54px;

  display: flex;
  gap: 8px;
  width: 100%;
  height: 100%;
  min-height: 0;
  min-width: 0;
}

.l2-procedure-sider {
  box-sizing: border-box;
  display: flex;
  flex: 0 0 240px;
  flex-direction: column;
  width: 240px;
  min-height: 0;
  overflow: hidden;
  border: 1px solid #b0b5bf;
  border-radius: 6px;
  background: #fff;
}

.l2-procedure-sider__filter {
  box-sizing: border-box;
  display: flex;
  flex-shrink: 0;
  align-items: center;
  min-height: var(--l2-procedure-topband-min-height);
  padding: var(--l2-procedure-topband-pad);
  border-bottom: 1px solid #b0b5bf;
}

.l2-procedure-sider__filter :deep(.el-input) {
  width: 100%;
}

.l2-procedure-sider__filter :deep(.el-input__wrapper) {
  box-shadow: 0 0 0 1px #b0b5bf inset !important;
}

.l2-procedure-sider__filter :deep(.el-input__wrapper.is-focus) {
  box-shadow: 0 0 0 1px var(--el-color-primary) inset !important;
}

.l2-procedure-sider__tree {
  flex: 1 1 auto;
  min-height: 0;
  padding: 8px 4px;
  overflow: auto;
}

.l2-procedure-sider__tree :deep(.el-tree-node__content) {
  height: 32px;
  border-radius: 4px;
}

.l2-procedure-sider__tree :deep(.el-tree-node.is-current > .el-tree-node__content) {
  background-color: color-mix(in srgb, var(--el-color-primary) 12%, #fff);
  color: var(--el-color-primary);
  font-weight: 600;
}

.l2-procedure-main {
  flex: 1 1 auto;
  min-width: 0;
  min-height: 0;
}

.l2-procedure-main :deep(.l2-list-shell__query) {
  box-sizing: border-box;
  display: flex;
  align-items: center;
  min-height: var(--l2-procedure-topband-min-height);
  padding: var(--l2-procedure-topband-pad);
}
</style>
