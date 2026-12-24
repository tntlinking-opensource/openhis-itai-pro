<script setup lang="ts">
/**
 * 基础数据 · 术语字典（L2）：左树选字典系统，右表维护概念。
 */
import type { CodeListParams, CodeListResponse } from '#/api/basic/code';

import { computed, onMounted, reactive, ref } from 'vue';

import { Page } from '@zxplat/common-ui';

import {
  ElButton,
  ElDropdown,
  ElDropdownItem,
  ElDropdownMenu,
  ElIcon,
  ElInput,
  ElMessage,
  ElMessageBox,
  ElTabPane,
  ElTabs,
  ElTable,
  ElTableColumn,
  ElTree,
} from 'element-plus';
import { ArrowDown, Refresh } from '@element-plus/icons-vue';

import {
  deleteCodeSystemApi,
  deleteConceptApi,
  getCodeListApi,
  getConceptListApi,
  getEnumConceptListApi,
  getEnumDictListApi,
  refreshConceptCacheApi,
} from '#/api/basic/code';
import {
  isPageNoDeleteDeactivateCodeSystem,
  isPageReadonlyCodeSystem,
} from '#/constants/domain/terminology-code-system';
import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import L2QueryBar from '#/views/demo/ui-spec/l2-list/l2-query-bar.vue';
import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';

import ConceptEditDialog from './concept-edit-dialog.vue';
import EditDialog from './edit-dialog.vue';

/** 系统预置字典不可维护时的统一提示文案。 */
const MSG_READONLY_CODE_SYSTEM = '该字典为系统预置，不允许新增/编辑/删除';

/** 关键字典禁止删除/停用时的统一提示文案。 */
const MSG_NO_DELETE_DEACTIVATE_CODE_SYSTEM = '该字典为系统关键口径，不允许删除或停用';

defineOptions({
  name: 'CodeList',
});

interface TreeNodeData {
  id?: string;
  label?: string;
  name?: string;
  title?: string;
  version?: string;
  status?: string;
  description?: string;
  [key: string]: unknown;
}

interface ConceptItem {
  id?: string;
  name?: string;
  code?: string;
  description?: string;
  display?: string;
  definition?: string;
  sortOrder?: number;
  [key: string]: unknown;
}

const siderData = ref<TreeNodeData[]>([]);
const enumSiderData = ref<TreeNodeData[]>([]);
const sideQueryLoading = ref(false);
/** 左侧树过滤关键词（前端本地过滤）。 */
const treeFilterKeyword = ref('');
const selectedCodeId = ref<string>('');
/** 当前选中编码体系 name（机器可读），用于只读预置字典门禁。 */
const selectedCodeName = ref<string>('');
const selectedEnumName = ref<string>('');
const activeSideTab = ref<'codesystem' | 'enum'>('codesystem');

/** 当前选中的字典系统是否为页面只读预置术语。 */
const isSelectedReadonlyCodeSystem = computed(() =>
  isPageReadonlyCodeSystem(selectedCodeName.value),
);

/** 当前选中的字典系统是否禁止删除/停用概念。 */
const isSelectedNoDeleteDeactivateCodeSystem = computed(() =>
  isPageNoDeleteDeactivateCodeSystem(selectedCodeName.value),
);

const allConceptData = ref<ConceptItem[]>([]);
const tableData = ref<ConceptItem[]>([]);
const loading = ref(false);
const total = ref(0);

const initQueryParams: CodeListParams & { keyword?: string; name?: string } = {
  pageNo: 1,
  pageSize: 20,
  keyword: '',
  name: '',
};
const queryParams = reactive({ ...initQueryParams });

/** 跨页连续序号 */
function rowIndexMethod(index: number) {
  return (queryParams.pageNo - 1) * (queryParams.pageSize || 20) + index + 1;
}

/** 空单元格统一 -- */
function cellText(v: unknown): string {
  if (v === null || v === undefined || String(v).trim() === '') {
    return '--';
  }
  return String(v);
}

/** 编码体系列表转树节点 */
function transformCodeToTreeData(codes: CodeListResponse[]): TreeNodeData[] {
  return codes.map((code) => ({
    id: code.id,
    label: `${code.title}-${code.name}`,
    name: code.name,
    title: code.title,
    version: code.version,
    status: code.status,
    description: code.description,
  }));
}

/** 加载左侧字典系统树 */
async function loadSiderData() {
  sideQueryLoading.value = true;
  try {
    const response = await getCodeListApi({
      pageNo: 1,
      pageSize: 1000,
    });
    const list = Array.isArray(response)
      ? response
      : (response as { content?: CodeListResponse[] })?.content ||
        (response as { data?: { content?: CodeListResponse[] } })?.data?.content ||
        [];
    siderData.value = transformCodeToTreeData(list || []);
  } catch (error) {
    console.error('加载侧边栏数据失败:', error);
    ElMessage.error('加载侧边栏数据失败，请稍后重试');
    siderData.value = [];
  } finally {
    sideQueryLoading.value = false;
  }
}

/** 加载左侧枚举字典树 */
async function loadEnumSiderData() {
  sideQueryLoading.value = true;
  try {
    const response = await getEnumDictListApi();
    const list = Array.isArray(response) ? response : (response as { data?: unknown[] })?.data || [];
    enumSiderData.value = (list || []).map((x: { value?: string; label?: string }) => ({
      id: x.value,
      label: x.label,
      name: x.value,
    }));
  } catch (error) {
    console.error('加载枚举侧边栏数据失败:', error);
    ElMessage.error('加载枚举侧边栏数据失败，请稍后重试');
    enumSiderData.value = [];
  } finally {
    sideQueryLoading.value = false;
  }
}

/** 选中左侧树节点 */
async function handleSideQuery(node: TreeNodeData) {
  if (!node || !node.id || node.id === '__ALL__') {
    tableData.value = [];
    total.value = 0;
    return;
  }
  if (activeSideTab.value === 'codesystem') {
    selectedEnumName.value = '';
    selectedCodeId.value = node.id as string;
    selectedCodeName.value = (node.name as string) || '';
    await loadConceptList(node.id as string);
  } else {
    selectedCodeId.value = '';
    selectedCodeName.value = '';
    selectedEnumName.value = node.id as string;
    await loadEnumConceptList(node.id as string);
  }
}

/** 拉取字典系统下概念列表 */
async function loadConceptList(codeId: string) {
  loading.value = true;
  try {
    const response = await getConceptListApi({ id: codeId });
    allConceptData.value = Array.isArray(response) ? response : response?.data || [];
    applyFilters();
  } catch (error: unknown) {
    console.error('加载概念列表失败:', error);
    const err = error as {
      response?: { data?: { message?: string; msg?: string } };
      message?: string;
    };
    const msg =
      err?.response?.data?.message ||
      err?.response?.data?.msg ||
      err?.message ||
      '加载概念列表失败，请稍后重试';
    ElMessage.error(msg);
    allConceptData.value = [];
    tableData.value = [];
    total.value = 0;
  } finally {
    loading.value = false;
  }
}

/** 拉取枚举字典概念列表 */
async function loadEnumConceptList(enumName: string) {
  loading.value = true;
  try {
    const response = await getEnumConceptListApi({ enumName });
    allConceptData.value = Array.isArray(response) ? response : response?.data || [];
    applyFilters();
  } catch (error) {
    console.error('加载枚举概念列表失败:', error);
    ElMessage.error('加载枚举概念列表失败，请稍后重试');
    allConceptData.value = [];
    tableData.value = [];
    total.value = 0;
  } finally {
    loading.value = false;
  }
}

/** 前端筛选并分页切片 */
function applyFilters() {
  let filtered = [...allConceptData.value];

  if (queryParams.keyword) {
    const keyword = queryParams.keyword.toLowerCase();
    filtered = filtered.filter(
      (item) =>
        (item.display || item.name || '').toLowerCase().includes(keyword) ||
        (item.code || '').toLowerCase().includes(keyword) ||
        (item.definition || item.description || '').toLowerCase().includes(keyword),
    );
  }

  if (queryParams.name) {
    const name = queryParams.name.toLowerCase();
    filtered = filtered.filter((item) =>
      (item.display || item.name || '').toLowerCase().includes(name),
    );
  }

  total.value = filtered.length;
  const start = ((queryParams.pageNo || 1) - 1) * (queryParams.pageSize || 20);
  tableData.value = filtered.slice(start, start + (queryParams.pageSize || 20));
}

/** 查询（回到第一页） */
function handleSearch() {
  if (activeSideTab.value === 'codesystem' && !selectedCodeId.value) {
    ElMessage.warning('请先选择左侧字典系统');
    return;
  }
  if (activeSideTab.value === 'enum' && !selectedEnumName.value) {
    ElMessage.warning('请先选择左侧枚举字典');
    return;
  }
  queryParams.pageNo = 1;
  applyFilters();
}

/** 关键词回车 */
function handleKeywordEnter() {
  handleSearch();
}

/** 名称输入回车 */
function handleNameEnter() {
  handleSearch();
}

/** 重置筛选 */
function handleReset() {
  Object.assign(queryParams, initQueryParams);
  applyFilters();
}

/** 底栏分页 */
function handlePagination(payload: { page: number; limit: number }) {
  queryParams.pageNo = payload.page;
  queryParams.pageSize = payload.limit;
  applyFilters();
}

const dialogVisible = ref(false);
const dialogFormData = ref<Partial<CodeListResponse>>({});

const conceptDialogVisible = ref(false);
const conceptDialogFormData = ref<Partial<ConceptItem>>({});

/** 新增字典系统 */
function handleAdd() {
  dialogFormData.value = {};
  dialogVisible.value = true;
}

/** 新增概念 */
function handleAddConcept() {
  if (activeSideTab.value === 'enum') {
    ElMessage.warning('枚举字典不支持新增');
    return;
  }
  if (!selectedCodeId.value) {
    ElMessage.warning('请先选择左侧代码系统');
    return;
  }
  if (isSelectedReadonlyCodeSystem.value) {
    ElMessage.warning(MSG_READONLY_CODE_SYSTEM);
    return;
  }
  conceptDialogFormData.value = {};
  conceptDialogVisible.value = true;
}

/** 字典系统弹窗成功 */
function handleDialogSuccess() {
  void loadSiderData();
  if (selectedCodeId.value) {
    void loadConceptList(selectedCodeId.value);
  }
}

/** 概念弹窗成功 */
function handleConceptDialogSuccess() {
  if (selectedCodeId.value) {
    void loadConceptList(selectedCodeId.value);
  }
}

/** 刷新左侧树 */
function handleRefreshSideQuery() {
  if (activeSideTab.value === 'codesystem') {
    void loadSiderData();
  } else {
    void loadEnumSiderData();
  }
}

const cacheRefreshing = ref(false);

/** 清空服务端术语字典缓存 */
async function handleRefreshConceptCache() {
  try {
    await ElMessageBox.confirm(
      '将清空本进程内全部术语字典缓存，后续下拉会重新从数据库加载。是否继续？',
      '刷新术语缓存',
      {
        confirmButtonText: '确定',
        cancelButtonText: '取消',
        type: 'warning',
      },
    );
    cacheRefreshing.value = true;
    await refreshConceptCacheApi();
    ElMessage.success('术语缓存已刷新，请重新打开相关业务页');
    if (activeSideTab.value === 'codesystem' && selectedCodeId.value) {
      await loadConceptList(selectedCodeId.value);
    }
  } catch (error: unknown) {
    if (error !== 'cancel') {
      const err = error as {
        response?: { data?: { msg?: string; message?: string } };
        message?: string;
        msg?: string;
      };
      const errorMessage =
        err?.response?.data?.msg ||
        err?.response?.data?.message ||
        err?.message ||
        err?.msg ||
        '刷新缓存失败，请稍后重试';
      ElMessage.error(errorMessage);
    }
  } finally {
    cacheRefreshing.value = false;
  }
}

/** 编辑字典系统 */
function handleEditCodeSystem(data: TreeNodeData) {
  if (isPageReadonlyCodeSystem(data?.name as string)) {
    ElMessage.warning(MSG_READONLY_CODE_SYSTEM);
    return;
  }
  dialogFormData.value = {
    id: data.id as string,
    name: data.name,
    title: data.title,
    version: data.version,
    description: data.description,
    status: data.status,
  };
  dialogVisible.value = true;
}

/** 删除字典系统 */
async function handleDeleteCodeSystem(data: TreeNodeData) {
  if (!data?.id) {
    ElMessage.warning('无法获取代码系统ID');
    return;
  }
  if (isPageReadonlyCodeSystem(data?.name as string)) {
    ElMessage.warning(MSG_READONLY_CODE_SYSTEM);
    return;
  }
  try {
    await ElMessageBox.confirm('确定要删除该代码系统及其下所有编码吗？', '提示', {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      type: 'warning',
    });
    sideQueryLoading.value = true;
    await deleteCodeSystemApi({ id: data.id as string });
    ElMessage.success('删除成功');

    if (selectedCodeId.value === data.id) {
      selectedCodeId.value = '';
      selectedCodeName.value = '';
      tableData.value = [];
      total.value = 0;
    }

    await loadSiderData();
  } catch (error: unknown) {
    if (error !== 'cancel') {
      const err = error as {
        response?: { data?: { msg?: string; message?: string } };
        message?: string;
        msg?: string;
      };
      const errorMessage =
        err?.response?.data?.msg ||
        err?.response?.data?.message ||
        err?.message ||
        err?.msg ||
        '删除失败，请稍后重试';
      ElMessage.error(errorMessage);
    }
  } finally {
    sideQueryLoading.value = false;
  }
}

/** 侧栏节点下拉菜单 */
function handleSideNodeAction(payload: { command: string; data: TreeNodeData }) {
  const { command, data } = payload;
  if (command === 'edit') {
    handleEditCodeSystem(data);
  } else if (command === 'delete') {
    void handleDeleteCodeSystem(data);
  }
}

/** 编辑概念 */
function handleEdit(row: ConceptItem) {
  if (activeSideTab.value === 'enum') {
    ElMessage.warning('枚举字典不支持编辑');
    return;
  }
  if (isSelectedReadonlyCodeSystem.value) {
    ElMessage.warning(MSG_READONLY_CODE_SYSTEM);
    return;
  }
  conceptDialogFormData.value = { ...row };
  conceptDialogVisible.value = true;
}

/** 删除概念 */
async function handleDelete(row: ConceptItem) {
  if (activeSideTab.value === 'enum') {
    ElMessage.warning('枚举字典不支持删除');
    return;
  }
  if (isSelectedReadonlyCodeSystem.value) {
    ElMessage.warning(MSG_READONLY_CODE_SYSTEM);
    return;
  }
  if (isSelectedNoDeleteDeactivateCodeSystem.value) {
    ElMessage.warning(MSG_NO_DELETE_DEACTIVATE_CODE_SYSTEM);
    return;
  }
  if (!row.id) {
    ElMessage.warning('无法获取数据ID');
    return;
  }
  try {
    await ElMessageBox.confirm('确定要删除这条记录吗？', '提示', {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      type: 'warning',
    });
    loading.value = true;
    await deleteConceptApi({ id: row.id });
    ElMessage.success('删除成功');
    if (selectedCodeId.value) {
      await loadConceptList(selectedCodeId.value);
    }
  } catch (error: unknown) {
    if (error !== 'cancel') {
      const err = error as {
        response?: { data?: { msg?: string; message?: string } };
        message?: string;
        msg?: string;
      };
      const errorMessage =
        err?.response?.data?.msg ||
        err?.response?.data?.message ||
        err?.message ||
        err?.msg ||
        '删除失败，请稍后重试';
      ElMessage.error(errorMessage);
    }
  } finally {
    loading.value = false;
  }
}

/** 当前侧栏树数据（未过滤） */
const activeSiderData = computed(() =>
  activeSideTab.value === 'codesystem' ? siderData.value : enumSiderData.value,
);

/** 侧栏过滤后的树：按 label / name / title 本地匹配 */
const filteredActiveSiderData = computed(() => {
  const kw = treeFilterKeyword.value.trim().toLowerCase();
  if (!kw) {
    return activeSiderData.value;
  }
  return activeSiderData.value.filter((node) => {
    const label = String(node.label || '').toLowerCase();
    const name = String(node.name || '').toLowerCase();
    const title = String(node.title || '').toLowerCase();
    return label.includes(kw) || name.includes(kw) || title.includes(kw);
  });
});

onMounted(() => {
  void loadSiderData();
  void loadEnumSiderData();
});
</script>

<template>
  <Page
    auto-content-height
    content-class="relative flex h-full min-h-0 flex-col overflow-hidden !bg-white !p-0"
  >
    <div class="l2-code-layout">
      <aside class="l2-code-sider">
        <div class="l2-code-sider__head">
          <ElTabs v-model="activeSideTab" class="l2-code-sider__tabs">
            <ElTabPane label="字典系统" name="codesystem" />
          </ElTabs>
          <div class="l2-code-sider__head-actions">
            <ElButton type="primary" @click="handleAdd">新增</ElButton>
            <ElButton circle :loading="sideQueryLoading" @click="handleRefreshSideQuery">
              <ElIcon><Refresh /></ElIcon>
            </ElButton>
          </div>
        </div>
        <div class="l2-code-sider__filter">
          <ElInput
            v-model="treeFilterKeyword"
            clearable
            placeholder="搜索字典系统"
          />
        </div>
        <div v-loading="sideQueryLoading" class="l2-code-sider__tree">
          <ElTree
            :data="filteredActiveSiderData"
            node-key="id"
            highlight-current
            :props="{ label: 'label', children: 'children' }"
            @node-click="handleSideQuery"
          >
            <template #default="{ data }">
              <div class="l2-code-sider__node">
                <span class="l2-code-sider__node-label">{{ data.label }}</span>
                <ElDropdown
                  v-if="activeSideTab === 'codesystem'"
                  trigger="click"
                  @command="(cmd: string) => handleSideNodeAction({ command: cmd, data })"
                  @click.stop
                >
                  <ElButton link type="primary" class="l2-code-sider__node-more">
                    <ElIcon><ArrowDown /></ElIcon>
                  </ElButton>
                  <template #dropdown>
                    <ElDropdownMenu>
                      <ElDropdownItem command="edit">编辑</ElDropdownItem>
                      <ElDropdownItem command="delete" divided>删除</ElDropdownItem>
                    </ElDropdownMenu>
                  </template>
                </ElDropdown>
              </div>
            </template>
          </ElTree>
        </div>
      </aside>

      <L2ListShell
        class="l2-code-main"
        :total="total"
        :page-no="queryParams.pageNo || 1"
        :page-size="queryParams.pageSize || 20"
        :page-sizes="[10, 20, 50]"
        @pagination="handlePagination"
      >
        <template #query>
          <L2QueryBar :searching="loading" @search="handleSearch" @reset="handleReset">
            <L2QueryField label="关键词">
              <ElInput
                v-model="queryParams.keyword"
                clearable
                placeholder="请输入关键词"
                @keyup.enter="handleKeywordEnter"
                @clear="handleSearch"
              />
            </L2QueryField>
            <L2QueryField label="名称">
              <ElInput
                v-model="queryParams.name"
                clearable
                placeholder="请输入名称"
                @keyup.enter="handleNameEnter"
                @clear="handleSearch"
              />
            </L2QueryField>
          </L2QueryBar>
        </template>

        <template #toolbar>
          <ElButton plain :loading="cacheRefreshing" @click="handleRefreshConceptCache">
            刷新缓存
          </ElButton>
          <ElButton
            v-if="activeSideTab === 'codesystem' && !isSelectedReadonlyCodeSystem"
            type="primary"
            @click="handleAddConcept"
          >
            新增
          </ElButton>
        </template>

        <ElTable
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
        >
          <ElTableColumn
            type="index"
            label="序号"
            width="56"
            align="center"
            :index="rowIndexMethod"
          />
          <ElTableColumn prop="display" label="名称" width="200" align="center" show-overflow-tooltip>
            <template #default="{ row }">
              {{ cellText(row.display || row.name) }}
            </template>
          </ElTableColumn>
          <ElTableColumn prop="code" label="代码" width="200" align="center" show-overflow-tooltip>
            <template #default="{ row }">
              {{ cellText(row.code) }}
            </template>
          </ElTableColumn>
          <ElTableColumn prop="sortOrder" label="排序" width="100" align="center">
            <template #default="{ row }">
              {{ row.sortOrder ?? '--' }}
            </template>
          </ElTableColumn>
          <ElTableColumn
            prop="definition"
            label="描述"
            min-width="200"
            align="center"
            show-overflow-tooltip
          >
            <template #default="{ row }">
              {{ cellText(row.definition || row.description) }}
            </template>
          </ElTableColumn>
          <ElTableColumn label="操作" width="160" align="center" fixed="right">
            <template #default="{ row }">
              <template v-if="isSelectedReadonlyCodeSystem">
                <span class="readonly-tip">只读</span>
              </template>
              <template v-else>
                <ElButton type="primary" link @click.stop="handleEdit(row)">编辑</ElButton>
                <ElButton
                  v-if="!isSelectedNoDeleteDeactivateCodeSystem"
                  type="danger"
                  link
                  @click.stop="handleDelete(row)"
                >
                  删除
                </ElButton>
                <span v-else class="readonly-tip">不可删除</span>
              </template>
            </template>
          </ElTableColumn>
        </ElTable>
      </L2ListShell>
    </div>

    <EditDialog
      v-model:visible="dialogVisible"
      :form-data="dialogFormData"
      @success="handleDialogSuccess"
    />

    <ConceptEditDialog
      v-model:visible="conceptDialogVisible"
      :form-data="conceptDialogFormData"
      :code-system-id="selectedCodeId"
      @success="handleConceptDialogSuccess"
    />
  </Page>
</template>

<style scoped>
.l2-code-layout {
  display: flex;
  gap: 8px;
  width: 100%;
  height: 100%;
  min-height: 0;
  min-width: 0;
}

.l2-code-sider {
  box-sizing: border-box;
  display: flex;
  flex: 0 0 280px;
  flex-direction: column;
  width: 280px;
  min-height: 0;
  overflow: hidden;
  border: 1px solid #b0b5bf;
  border-radius: 6px;
  background: #fff;
}

.l2-code-sider__head {
  flex-shrink: 0;
  padding: 8px 12px 0;
  border-bottom: 1px solid #b0b5bf;
}

.l2-code-sider__tabs :deep(.el-tabs__header) {
  margin-bottom: 8px;
}

.l2-code-sider__head-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  padding-bottom: 10px;
}

.l2-code-sider__filter {
  box-sizing: border-box;
  flex-shrink: 0;
  padding: 8px 12px;
  border-bottom: 1px solid #b0b5bf;
}

.l2-code-sider__filter :deep(.el-input) {
  width: 100%;
}

.l2-code-sider__filter :deep(.el-input__wrapper) {
  box-shadow: 0 0 0 1px #b0b5bf inset !important;
}

.l2-code-sider__filter :deep(.el-input__wrapper.is-focus) {
  box-shadow: 0 0 0 1px var(--el-color-primary) inset !important;
}

.l2-code-sider__tree {
  flex: 1 1 auto;
  min-height: 0;
  padding: 8px 4px;
  overflow: auto;
}

.l2-code-sider__tree :deep(.el-tree-node__content) {
  height: auto;
  min-height: 32px;
  border-radius: 4px;
}

.l2-code-sider__node {
  display: flex;
  flex: 1;
  align-items: flex-start;
  justify-content: space-between;
  gap: 4px;
  min-width: 0;
  padding-right: 4px;
}

.l2-code-sider__node-label {
  flex: 1;
  min-width: 0;
  line-height: 1.4;
  white-space: normal;
  word-break: break-all;
}

.l2-code-sider__node-more {
  flex-shrink: 0;
}

.l2-code-main {
  flex: 1 1 auto;
  min-width: 0;
  min-height: 0;
}

.readonly-tip {
  color: var(--el-text-color-secondary);
  font-size: 13px;
}
</style>
