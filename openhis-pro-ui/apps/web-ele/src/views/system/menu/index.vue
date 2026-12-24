<script lang="ts" setup>
/**
 * 菜单树列表（L2）：服务端分页 + 树表，对齐原树表展开与操作（已弃 TableLayout）。
 */
import type { Menu, PageMenuParams, UpdateMenuParams } from '#/api/core/system/menu.types';

import { onMounted, ref } from 'vue';

import { Page } from '@zxplat/common-ui';
import { useAccessStore } from '@zxplat/stores';
import { IconifyIcon } from '@zxplat/icons';

import {
  ElButton,
  ElInput,
  ElMessage,
  ElMessageBox,
  ElSwitch,
  ElTable,
  ElTableColumn,
  ElTag,
} from 'element-plus';

import {
  deleteMenuApi,
  disableMenuApi,
  enableMenuApi,
  getMenuTreeApi,
  pageMenuApi,
  updateMenuApi,
} from '#/api/core/system/menu';
import { resetAndRefreshAccessRoutes } from '#/router/access-init';
import { router } from '#/router';
import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import L2QueryBar from '#/views/demo/ui-spec/l2-list/l2-query-bar.vue';
import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';

import EditDialog from './edit-dialog.vue';

defineOptions({
  name: 'MenuList',
});

const accessStore = useAccessStore();

const queryParams = ref<PageMenuParams>({
  pageNo: 1,
  pageSize: 20,
  keyword: '',
});

const tableData = ref<Menu[]>([]);
/** 全量菜单树，供编辑弹窗父级选择 */
const allMenus = ref<Menu[]>([]);
const loading = ref(false);
const total = ref(0);

const dialogVisible = ref(false);
const dialogFormData = ref<Partial<Menu>>({});
const hiddenUpdatingIds = ref<Set<string>>(new Set());

/** 空单元格统一 -- */
function cellText(v: unknown): string {
  if (v === null || v === undefined || String(v).trim() === '') {
    return '--';
  }
  return String(v);
}

/** 递归按 sortOrder 排序子树 */
function sortTreeData(data: Menu[]): Menu[] {
  return data
    .map((item) => ({
      ...item,
      children: item.children && item.children.length > 0 ? sortTreeData(item.children) : [],
    }))
    .toSorted((a, b) => {
      const aOrder = a.sortOrder ?? 0;
      const bOrder = b.sortOrder ?? 0;
      return aOrder - bOrder;
    });
}

/** 加载全量菜单树（编辑弹窗父级） */
async function loadAllMenus() {
  try {
    const response = await getMenuTreeApi();
    const data = (response as unknown as { data?: Menu[] }).data || (response as Menu[]);
    allMenus.value = Array.isArray(data) ? data : [];
  } catch (error: unknown) {
    console.error('加载菜单树失败:', error);
    allMenus.value = [];
  }
}

/** 分页拉取菜单树 */
async function loadData() {
  loading.value = true;
  try {
    const response = await pageMenuApi({
      pageNo: queryParams.value.pageNo,
      pageSize: queryParams.value.pageSize,
      keyword: queryParams.value.keyword,
    });
    const content = response.content || [];
    tableData.value = sortTreeData(content);
    total.value = Number(response.totalCount) || 0;
  } catch {
    ElMessage.error('加载数据失败，请稍后重试');
    tableData.value = [];
    total.value = 0;
  } finally {
    loading.value = false;
  }
}

/** 查询（回到第一页） */
function handleSearch() {
  queryParams.value.pageNo = 1;
  void loadData();
}

/** 关键词回车搜索 */
function handleKeywordEnter() {
  handleSearch();
}

/** 重置筛选 */
function handleReset() {
  queryParams.value = {
    pageNo: 1,
    pageSize: 20,
    keyword: '',
  };
  void loadData();
}

/** 底栏分页 */
function handlePagination(payload: { page: number; limit: number }) {
  queryParams.value.pageNo = payload.page;
  queryParams.value.pageSize = payload.limit;
  void loadData();
}

/** 打开新增根菜单 */
function handleAdd() {
  dialogFormData.value = {};
  dialogVisible.value = true;
}

/** 打开新增子菜单 */
function handleAddChild(row: Menu) {
  dialogFormData.value = {
    parentId: row.id,
  };
  dialogVisible.value = true;
}

/** 打开编辑 */
function handleEdit(row: Menu) {
  dialogFormData.value = { ...row };
  dialogVisible.value = true;
}

/** 菜单变更后刷新动态路由 */
async function refreshRoutesAfterMenuChange() {
  if (!accessStore.accessToken) {
    return;
  }
  try {
    await resetAndRefreshAccessRoutes(router);
  } catch (error: unknown) {
    console.error('[MenuList] refresh routes after menu change failed', error);
  }
}

/** 启用菜单 */
async function handleEnable(row: Menu) {
  if (!row.id) {
    ElMessage.warning('缺少菜单ID');
    return;
  }

  try {
    await ElMessageBox.confirm('确定要启用该菜单吗？', '提示', {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      type: 'warning',
    });
    await enableMenuApi({ id: row.id });
    ElMessage.success('启用成功');
    void loadData();
  } catch (error: unknown) {
    if (error !== 'cancel') {
      const err = error as {
        message?: string;
        msg?: string;
        response?: { data?: { message?: string; msg?: string } };
      };
      const errorMessage =
        err.response?.data?.msg ||
        err.response?.data?.message ||
        err.message ||
        err.msg ||
        '启用失败，请稍后重试';
      ElMessage.error(errorMessage);
    }
  }
}

/** 切换是否隐藏 */
async function handleToggleHidden(row: Menu, value: boolean) {
  if (!row.id) {
    ElMessage.warning('缺少菜单ID');
    return;
  }
  if (hiddenUpdatingIds.value.has(row.id)) {
    return;
  }

  const previous = row.isHidden;
  row.isHidden = value;
  hiddenUpdatingIds.value.add(row.id);

  try {
    await updateMenuApi({
      id: row.id,
      request: {
        isHidden: String(value),
      } as UpdateMenuParams['request'],
    });
    ElMessage.success(value ? '已隐藏' : '已取消隐藏');
    await refreshRoutesAfterMenuChange();
  } catch (error: unknown) {
    row.isHidden = previous;
    const err = error as {
      message?: string;
      msg?: string;
      response?: { data?: { message?: string; msg?: string } };
    };
    const errorMessage =
      err.response?.data?.msg ||
      err.response?.data?.message ||
      err.message ||
      err.msg ||
      '更新隐藏状态失败，请稍后重试';
    ElMessage.error(errorMessage);
  } finally {
    hiddenUpdatingIds.value.delete(row.id);
  }
}

/** 停用菜单 */
async function handleDisable(row: Menu) {
  if (!row.id) {
    ElMessage.warning('缺少菜单ID');
    return;
  }

  try {
    await ElMessageBox.confirm('确定要停用该菜单吗？', '提示', {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      type: 'warning',
    });
    await disableMenuApi({ id: row.id });
    ElMessage.success('停用成功');
    void loadData();
  } catch (error: unknown) {
    if (error !== 'cancel') {
      const err = error as {
        message?: string;
        msg?: string;
        response?: { data?: { message?: string; msg?: string } };
      };
      const errorMessage =
        err.response?.data?.msg ||
        err.response?.data?.message ||
        err.message ||
        err.msg ||
        '停用失败，请稍后重试';
      ElMessage.error(errorMessage);
    }
  }
}

/** 删除菜单 */
async function handleDelete(row: Menu) {
  if (!row.id) {
    ElMessage.warning('缺少菜单ID');
    return;
  }

  try {
    await ElMessageBox.confirm('确定要删除该菜单吗？删除后无法恢复！', '提示', {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      type: 'warning',
    });
    await deleteMenuApi({ id: row.id });
    ElMessage.success('删除成功');
    void loadData();
  } catch (error: unknown) {
    if (error !== 'cancel') {
      const err = error as {
        message?: string;
        msg?: string;
        response?: { data?: { message?: string; msg?: string } };
      };
      const errorMessage =
        err.response?.data?.msg ||
        err.response?.data?.message ||
        err.message ||
        err.msg ||
        '删除失败，请稍后重试';
      ElMessage.error(errorMessage);
    }
  }
}

/** 弹窗保存成功后刷新 */
async function handleDialogSuccess() {
  void loadData();
  void loadAllMenus();
  await refreshRoutesAfterMenuChange();
}

onMounted(() => {
  void loadAllMenus();
  void loadData();
});
</script>

<template>
  <Page
    auto-content-height
    content-class="relative flex h-full min-h-0 flex-col overflow-hidden !bg-white !p-0"
  >
    <L2ListShell
      :total="total"
      :page-no="queryParams.pageNo"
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
              placeholder="请输入菜单名称或路径"
              @keyup.enter="handleKeywordEnter"
              @clear="handleSearch"
            />
          </L2QueryField>
        </L2QueryBar>
      </template>

      <template #toolbar>
        <ElButton type="primary" @click="handleAdd">新增</ElButton>
      </template>

      <ElTable
        v-loading="loading"
        class="h-full"
        height="100%"
        :data="tableData"
        border
        stripe
        row-key="id"
        default-expand-all
        :tree-props="{ children: 'children', hasChildren: 'hasChildren' }"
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
          prop="name"
          label="菜单名称"
          width="200"
          align="left"
          header-align="left"
          show-overflow-tooltip
        />
        <ElTableColumn
          prop="displayName"
          label="显示名称"
          width="200"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ cellText(row.displayName) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="icon" label="图标" width="80" align="center">
          <template #default="{ row }">
            <IconifyIcon v-if="row.icon" :icon="row.icon" class="mx-auto size-5" />
            <span v-else class="text-gray-400">--</span>
          </template>
        </ElTableColumn>
        <ElTableColumn
          prop="path"
          label="路由路径"
          width="200"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ cellText(row.path) }}
          </template>
        </ElTableColumn>
        <ElTableColumn
          prop="component"
          label="组件路径"
          min-width="160"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ cellText(row.component) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="sortOrder" label="排序" width="80" align="center">
          <template #default="{ row }">
            {{ row.sortOrder ?? '--' }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="isHidden" label="是否隐藏" width="100" align="center">
          <template #default="{ row }">
            <ElSwitch
              :model-value="row.isHidden"
              :disabled="hiddenUpdatingIds.has(row.id)"
              @click.stop
              @change="(value) => handleToggleHidden(row, value === true)"
            />
          </template>
        </ElTableColumn>
        <ElTableColumn prop="isEnabled" label="状态" width="100" align="center">
          <template #default="{ row }">
            <ElTag :type="row.isEnabled ? 'success' : 'warning'" effect="plain">
              {{ row.isEnabled ? '启用' : '停用' }}
            </ElTag>
          </template>
        </ElTableColumn>
        <ElTableColumn label="操作" width="250" align="center" fixed="right">
          <template #default="{ row }">
            <ElButton type="primary" link @click.stop="handleEdit(row)">编辑</ElButton>
            <ElButton type="success" link @click.stop="handleAddChild(row)">新增</ElButton>
            <ElButton v-if="!row.isEnabled" type="success" link @click.stop="handleEnable(row)">
              启用
            </ElButton>
            <ElButton v-if="row.isEnabled" type="warning" link @click.stop="handleDisable(row)">
              停用
            </ElButton>
            <ElButton type="danger" link @click.stop="handleDelete(row)">删除</ElButton>
          </template>
        </ElTableColumn>
      </ElTable>
    </L2ListShell>

    <EditDialog
      v-model:visible="dialogVisible"
      :form-data="dialogFormData"
      :all-menus="allMenus"
      @success="handleDialogSuccess"
    />
  </Page>
</template>
