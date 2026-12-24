<script lang="ts" setup>
/**
 * 权限树列表（L2）：前端关键词过滤，无分页；树表对齐原权限树行为（已弃 TableLayout）。
 */
import type { PermissionInfo } from '#/api/user/permission';

import { onMounted, ref } from 'vue';

import { Page } from '@zxplat/common-ui';

import {
  ElButton,
  ElInput,
  ElMessage,
  ElMessageBox,
  ElTable,
  ElTableColumn,
} from 'element-plus';

import { deletePermissionApi, getPermissionListApi } from '#/api/user/permission';
import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import L2QueryBar from '#/views/demo/ui-spec/l2-list/l2-query-bar.vue';
import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';

import EditDialog from './edit-dialog.vue';

defineOptions({
  name: 'PermissionList',
});

const queryParams = ref<{
  keyword?: string;
}>({
  keyword: '',
});

const tableData = ref<PermissionInfo[]>([]);
/** 全量权限树，供编辑弹窗父级选择 */
const allPermissions = ref<PermissionInfo[]>([]);
const loading = ref(false);
const total = ref(0);

const dialogVisible = ref(false);
const dialogFormData = ref<Partial<PermissionInfo>>({});

/** 空单元格统一 -- */
function cellText(v: unknown): string {
  if (v === null || v === undefined || String(v).trim() === '') {
    return '--';
  }
  return String(v);
}

/** 解析接口返回的权限树数组 */
function parsePermissionListResponse(
  response: unknown,
): PermissionInfo[] {
  const data =
    (response as { data?: PermissionInfo[] }).data || (response as PermissionInfo[]);
  return Array.isArray(data) ? data : [];
}

/** 按关键词过滤树（保留匹配节点及其祖先链） */
function filterTree(nodes: PermissionInfo[], keyword: string): PermissionInfo[] {
  const lower = keyword.toLowerCase();
  const result: PermissionInfo[] = [];
  for (const node of nodes) {
    const matchesKeyword =
      node.name?.toLowerCase().includes(lower) ||
      node.displayName?.toLowerCase().includes(lower);
    const filteredChildren = node.children ? filterTree(node.children, keyword) : [];

    if (matchesKeyword || filteredChildren.length > 0) {
      result.push({
        ...node,
        children: filteredChildren.length > 0 ? filteredChildren : node.children,
      });
    }
  }
  return result;
}

/** 统计树节点总数（含子节点） */
function countNodes(nodes: PermissionInfo[]): number {
  return nodes.reduce((count, node) => {
    return count + 1 + (node.children ? countNodes(node.children) : 0);
  }, 0);
}

/** 加载全量权限树（编辑弹窗父级） */
async function loadAllPermissions() {
  try {
    const response = await getPermissionListApi();
    allPermissions.value = parsePermissionListResponse(response);
  } catch (error: unknown) {
    console.error('加载权限树失败:', error);
    allPermissions.value = [];
  }
}

/** 加载列表（含前端关键词过滤） */
async function loadData() {
  loading.value = true;
  try {
    const response = await getPermissionListApi();
    let allData = parsePermissionListResponse(response);

    const keyword = (queryParams.value.keyword || '').trim();
    if (keyword) {
      allData = filterTree(allData, keyword);
    }

    tableData.value = allData;
    total.value = countNodes(allData);
  } catch {
    ElMessage.error('加载数据失败，请稍后重试');
    tableData.value = [];
    total.value = 0;
  } finally {
    loading.value = false;
  }
}

/** 查询 */
function handleSearch() {
  void loadData();
}

/** 关键词回车搜索 */
function handleKeywordEnter() {
  handleSearch();
}

/** 重置 */
function handleReset() {
  queryParams.value = {
    keyword: '',
  };
  void loadData();
}

/** 打开新增 */
function handleAdd() {
  dialogFormData.value = {};
  dialogVisible.value = true;
}

/** 打开编辑 */
function handleEdit(row: PermissionInfo) {
  dialogFormData.value = { ...row };
  dialogVisible.value = true;
}

/** 弹窗保存成功后刷新 */
function handleDialogSuccess() {
  void loadAllPermissions();
  void loadData();
}

/** 删除权限 */
async function handleDelete(row: PermissionInfo) {
  if (!row.id) {
    ElMessage.warning('缺少权限ID');
    return;
  }

  try {
    await ElMessageBox.confirm('确定要删除该权限吗？删除后无法恢复！', '提示', {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      type: 'warning',
    });
    await deletePermissionApi({ id: row.id });
    ElMessage.success('删除成功');
    void loadAllPermissions();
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

onMounted(() => {
  void loadAllPermissions();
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
      :show-pagination="false"
    >
      <template #query>
        <L2QueryBar :searching="loading" @search="handleSearch" @reset="handleReset">
          <L2QueryField label="关键词">
            <ElInput
              v-model="queryParams.keyword"
              clearable
              placeholder="请输入权限名称或显示名称"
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
          label="权限名称"
          width="220"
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
        <ElTableColumn
          prop="description"
          label="描述"
          min-width="200"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ cellText(row.description) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="providerName" label="提供者名称" width="150" align="center">
          <template #default="{ row }">
            {{ cellText(row.providerName) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="providerKey" label="提供者键" width="150" align="center">
          <template #default="{ row }">
            {{ cellText(row.providerKey) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="createdBy" label="创建人" width="120" align="center">
          <template #default="{ row }">
            {{ cellText(row.createdBy) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="createdAt" label="创建时间" width="180" align="center">
          <template #default="{ row }">
            {{ cellText(row.createdAt) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="updatedBy" label="更新人" width="120" align="center">
          <template #default="{ row }">
            {{ cellText(row.updatedBy) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="updatedAt" label="更新时间" width="180" align="center">
          <template #default="{ row }">
            {{ cellText(row.updatedAt) }}
          </template>
        </ElTableColumn>
        <ElTableColumn label="操作" width="150" align="center" fixed="right">
          <template #default="{ row }">
            <ElButton type="primary" link @click.stop="handleEdit(row)">编辑</ElButton>
            <ElButton type="danger" link @click.stop="handleDelete(row)">删除</ElButton>
          </template>
        </ElTableColumn>
      </ElTable>
    </L2ListShell>

    <EditDialog
      v-model:visible="dialogVisible"
      :form-data="dialogFormData"
      :all-permissions="allPermissions"
      @success="handleDialogSuccess"
    />
  </Page>
</template>
