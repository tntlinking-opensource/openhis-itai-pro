<script setup lang="ts">
/**
 * 库房/药房列表（L2）：L2ListShell + L2QueryBar。
 */
import type { Warehouse } from '#/api/basic/warehouse';

import { computed, onMounted, ref } from 'vue';

import { Page } from '@zxplat/common-ui';

import { ElButton, ElInput, ElMessage, ElMessageBox, ElTable, ElTableColumn, ElTag } from 'element-plus';

import {
  deactivateWarehouseApi,
  deleteWarehouseApi,
  enableWarehouseApi,
  getWarehouseApi,
  getWarehouseListApi,
  listWarehouseStoresApi,
  WAREHOUSE_FORM_ENUM,
  WAREHOUSE_STATUS_ENUM,
} from '#/api/basic/warehouse';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';
import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import L2QueryBar from '#/views/demo/ui-spec/l2-list/l2-query-bar.vue';
import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';

import EditDialog from './edit-dialog.vue';
import StoreDialog from './store-dialog.vue';

defineOptions({
  name: 'WarehouseList',
});

/** 树表行：库房下挂货位 children */
type WarehouseTreeRow = Warehouse & {
  children?: WarehouseTreeRow[];
  /** 下级货位数量文案 */
  __subCount?: string;
};

const loading = ref(false);
/** 关键词筛选（名称/编号/类型/状态） */
const keyword = ref('');
/** 库房根节点（不含货位）；货位挂在 children */
const warehouseRoots = ref<WarehouseTreeRow[]>([]);

const dialogVisible = ref(false);
const dialogFormData = ref<Partial<Warehouse>>({});

const storeDialogVisible = ref(false);
const storeDialogWarehouse = ref<null | Warehouse>(null);
const storeDialogStore = ref<null | Warehouse>(null);

/** 空单元格统一 -- */
function cellText(v: unknown): string {
  if (v === null || v === undefined || String(v).trim() === '') {
    return '--';
  }
  return String(v);
}

/** 是否启用态 */
function isActive(row: Warehouse) {
  return row.statusEnum === WAREHOUSE_STATUS_ENUM.ACTIVE;
}

/** 是否货位行 */
function isStoreRow(row: Warehouse) {
  return row.formEnum === WAREHOUSE_FORM_ENUM.STORE;
}

/** 库房/药房/科室药房可挂货位 */
function canManageStores(row: Warehouse) {
  if (!row?.formEnum || isStoreRow(row)) {
    return false;
  }
  return true;
}

/** 层级类型文案 */
function getLevelLabel(formEnum?: string) {
  if (formEnum === WAREHOUSE_FORM_ENUM.WAREHOUSE) return '药库';
  if (formEnum === WAREHOUSE_FORM_ENUM.PHARMACY) return '药房';
  if (formEnum === WAREHOUSE_FORM_ENUM.DEPARTMENT_PHARMACY) return '科室药房';
  if (formEnum === WAREHOUSE_FORM_ENUM.STORE) return '货位';
  return '—';
}

/** 状态 Tag 类型 */
function getStatusTagType(statusEnum?: string) {
  return statusEnum === WAREHOUSE_STATUS_ENUM.ACTIVE ? 'success' : 'warning';
}

/**
 * 归一化库房/货位行：雪花 ID 统一 string，避免树表 row-key 异常。
 *
 * @param item 接口行
 */
function normalizeWarehouseRow(item: Warehouse): WarehouseTreeRow {
  const id = preserveApiIdForRequest(item.id) ?? String(item.id ?? '');
  const organizationId = preserveApiIdForRequest(item.organizationId);
  const parentId = preserveApiIdForRequest(item.parentId);
  return {
    ...item,
    id,
    organizationId: organizationId ?? item.organizationId,
    parentId: parentId ?? item.parentId,
    children: undefined,
  };
}

/**
 * 按关键词过滤库房根节点（不按货位名过滤，避免漏父级）。
 */
const filteredRoots = computed(() => {
  const raw = keyword.value;
  if (raw === null || raw === undefined || String(raw).trim() === '') {
    return warehouseRoots.value;
  }
  const q = String(raw).trim().toLowerCase();
  return warehouseRoots.value.filter((row) => {
    const hay = [
      row.name,
      row.busNo,
      row.formEnumText,
      row.statusEnumText,
      row.organizationName,
    ]
      .map((v) => String(v ?? '').toLowerCase())
      .join(' ');
    return hay.includes(q);
  });
});

/** 树表数据：库房 → 货位（默认收起） */
const treeTableData = computed(() => {
  return filteredRoots.value.map((root) => {
    const stores = root.children ?? [];
    return {
      ...root,
      __subCount: `${stores.length} 个货位`,
      children: stores.map((store) => ({
        ...store,
        __subCount: '—',
      })),
    };
  });
});

/**
 * 并行拉取每个库房下的货位，挂到 children。
 *
 * @param roots 库房根列表
 */
async function attachStores(roots: WarehouseTreeRow[]) {
  if (roots.length === 0) {
    return [];
  }
  return Promise.all(
    roots.map(async (root) => {
      const parentId = preserveApiIdForRequest(root.id) ?? root.id;
      try {
        const response = await listWarehouseStoresApi({ id: parentId });
        const stores = (Array.isArray(response) ? response : []).map((item) =>
          normalizeWarehouseRow(item),
        );
        return {
          ...root,
          children: stores,
          __subCount: `${stores.length} 个货位`,
        };
      } catch (error) {
        console.error('加载货位失败:', error);
        return {
          ...root,
          children: [],
          __subCount: '0 个货位',
        };
      }
    }),
  );
}

/** 刷新库房树（库房列表 + 各库货位） */
async function loadData() {
  loading.value = true;
  try {
    const response = await getWarehouseListApi({});
    // 列表接口可能混入历史货位行：树根只保留库房族形态
    const roots = (Array.isArray(response) ? response : [])
      .map((item) => normalizeWarehouseRow(item))
      .filter((row) => canManageStores(row));
    warehouseRoots.value = await attachStores(roots);
  } catch (error) {
    console.error('加载库房失败:', error);
    ElMessage.error('加载数据失败，请稍后重试');
    warehouseRoots.value = [];
  } finally {
    loading.value = false;
  }
}

/** 刷新树数据 */
function handleSearch() {
  void loadData();
}

/** 关键词回车（本地过滤） */
function handleKeywordEnter() {
  // 过滤由 filteredRoots computed 完成
}

/** 清空关键词 */
function handleReset() {
  keyword.value = '';
}

/** 打开新增库房弹窗 */
function handleAddWarehouse() {
  dialogFormData.value = {};
  dialogVisible.value = true;
}

/** 编辑库房/药房 */
async function handleEditWarehouse(row: WarehouseTreeRow) {
  if (!row.id) {
    ElMessage.warning('缺少库房ID');
    return;
  }
  try {
    const response = await getWarehouseApi({ id: row.id });
    dialogFormData.value = response || row;
    dialogVisible.value = true;
  } catch (error) {
    console.error('获取库房详情失败:', error);
    ElMessage.error('获取库房详情失败，请稍后重试');
  }
}

/** 在指定库房下新增货位 */
function handleAddStore(row: WarehouseTreeRow) {
  if (!row.id) {
    ElMessage.warning('缺少库房ID');
    return;
  }
  storeDialogWarehouse.value = row;
  storeDialogStore.value = null;
  storeDialogVisible.value = true;
}

/** 编辑货位名称 */
function handleEditStore(row: WarehouseTreeRow) {
  if (!row.id) {
    ElMessage.warning('缺少货位ID');
    return;
  }
  // 从树根找回父库房，供弹窗展示归属
  const parent =
    warehouseRoots.value.find((root) => String(root.id) === String(row.parentId)) ?? null;
  storeDialogWarehouse.value = parent;
  storeDialogStore.value = row;
  storeDialogVisible.value = true;
}

/** 库房/货位编辑成功后刷新树 */
function handleDialogSuccess() {
  loadData();
}

/** 货位弹窗保存成功 */
function handleStoreDialogSuccess() {
  loadData();
}

/** 删除库房或货位 */
async function handleDelete(row: WarehouseTreeRow) {
  if (!row.id) {
    ElMessage.warning('缺少ID');
    return;
  }
  const levelLabel = getLevelLabel(row.formEnum);
  try {
    await ElMessageBox.confirm(`确定要删除该${levelLabel}「${row.name || ''}」吗？`, '提示', {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      type: 'warning',
    });
  } catch {
    return;
  }
  loading.value = true;
  try {
    await deleteWarehouseApi({ id: row.id });
    ElMessage.success('删除成功');
    await loadData();
  } catch (error) {
    console.error('删除失败:', error);
    ElMessage.error('删除失败，请稍后重试');
  } finally {
    loading.value = false;
  }
}

/** 启用或停用库房/货位 */
async function handleToggleStatus(row: WarehouseTreeRow) {
  if (!row.id) {
    ElMessage.warning('缺少ID');
    return;
  }
  const willEnable = !isActive(row);
  const actionText = willEnable ? '启用' : '停用';
  try {
    await ElMessageBox.confirm(`确定要${actionText}「${row.name || ''}」吗？`, '提示', {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      type: 'warning',
    });
  } catch {
    return;
  }
  loading.value = true;
  try {
    if (willEnable) {
      await enableWarehouseApi({ id: row.id });
    } else {
      await deactivateWarehouseApi({ id: row.id });
    }
    ElMessage.success(`${actionText}成功`);
    await loadData();
  } catch (error) {
    console.error(`${actionText}失败:`, error);
    ElMessage.error(`${actionText}失败，请稍后重试`);
  } finally {
    loading.value = false;
  }
}

onMounted(() => {
  void loadData();
});
</script>

<template>
  <Page
    auto-content-height
    content-class="relative flex h-full min-h-0 flex-col overflow-hidden !bg-white !p-0"
  >
    <L2ListShell :total="treeTableData.length" :show-pagination="false">
      <template #query>
        <L2QueryBar :searching="loading" @search="handleSearch" @reset="handleReset">
          <L2QueryField label="关键词">
            <ElInput
              v-model="keyword"
              clearable
              placeholder="名称、编号、类型或状态"
              @keyup.enter="handleKeywordEnter"
              @clear="handleReset"
            />
          </L2QueryField>
        </L2QueryBar>
      </template>

      <template #toolbar>
        <ElButton @click="handleSearch">刷新</ElButton>
        <ElButton type="primary" @click="handleAddWarehouse">新增库房</ElButton>
      </template>

      <ElTable
        v-loading="loading"
        class="h-full"
        height="100%"
        :data="treeTableData"
        border
        stripe
        row-key="id"
        :tree-props="{ children: 'children' }"
        :header-cell-style="{
          background: '#f5f7fa',
          color: '#303133',
          fontWeight: '600',
          borderColor: '#b0b5bf',
        }"
        :cell-style="{ borderColor: '#b0b5bf' }"
      >
        <ElTableColumn prop="name" label="名称" min-width="200" align="left" show-overflow-tooltip />
        <ElTableColumn
          prop="busNo"
          label="编号"
          min-width="140"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ cellText(row.busNo) }}
          </template>
        </ElTableColumn>
        <ElTableColumn label="类型" width="110" align="center">
          <template #default="{ row }">
            {{ getLevelLabel(row.formEnum) }}
          </template>
        </ElTableColumn>
        <ElTableColumn label="上级科室" min-width="160" align="center" show-overflow-tooltip>
          <template #default="{ row }">
            {{ isStoreRow(row) ? '—' : cellText(row.organizationName) }}
          </template>
        </ElTableColumn>
        <ElTableColumn label="下级数量" width="120" align="center">
          <template #default="{ row }">
            {{ row.__subCount || '—' }}
          </template>
        </ElTableColumn>
        <ElTableColumn label="状态" width="100" align="center">
          <template #default="{ row }">
            <ElTag :type="getStatusTagType(row.statusEnum)" effect="plain">
              {{ cellText(row.statusEnumText) }}
            </ElTag>
          </template>
        </ElTableColumn>
        <ElTableColumn label="操作" width="300" align="center" fixed="right">
          <template #default="{ row }">
            <template v-if="canManageStores(row)">
              <ElButton type="primary" link @click.stop="handleAddStore(row)">新增货位</ElButton>
              <ElButton type="primary" link @click.stop="handleEditWarehouse(row)">编辑</ElButton>
              <ElButton
                v-if="!isActive(row)"
                type="success"
                link
                @click.stop="handleToggleStatus(row)"
              >
                启用
              </ElButton>
              <ElButton v-else type="warning" link @click.stop="handleToggleStatus(row)">
                停用
              </ElButton>
              <ElButton type="danger" link @click.stop="handleDelete(row)">删除</ElButton>
            </template>
            <template v-else>
              <ElButton type="primary" link @click.stop="handleEditStore(row)">编辑</ElButton>
              <ElButton
                v-if="!isActive(row)"
                type="success"
                link
                @click.stop="handleToggleStatus(row)"
              >
                启用
              </ElButton>
              <ElButton v-else type="warning" link @click.stop="handleToggleStatus(row)">
                停用
              </ElButton>
              <ElButton type="danger" link @click.stop="handleDelete(row)">删除</ElButton>
            </template>
          </template>
        </ElTableColumn>
        <template #empty>
          <div class="py-6 text-center text-[var(--el-text-color-secondary)]">
            <span>{{
              keyword.trim() ? '没有匹配的库房' : '暂无库房，请点击「新增库房」'
            }}</span>
            <div v-if="!keyword.trim()" class="mt-2">
              <ElButton type="primary" link @click="handleAddWarehouse">新增库房</ElButton>
            </div>
          </div>
        </template>
      </ElTable>
    </L2ListShell>

    <EditDialog
      v-model:visible="dialogVisible"
      :form-data="dialogFormData"
      @success="handleDialogSuccess"
    />
    <StoreDialog
      v-model:visible="storeDialogVisible"
      :warehouse="storeDialogWarehouse"
      :store="storeDialogStore"
      @success="handleStoreDialogSuccess"
    />
  </Page>
</template>

<style scoped>
.warehouse-list {
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 0;
}

.warehouse-list__toolbar {
  display: flex;
  flex-shrink: 0;
  flex-wrap: wrap;
  gap: 10px;
  align-items: center;
  margin-bottom: 12px;
}

.warehouse-list__label {
  font-size: 14px;
  color: var(--el-text-color-regular);
}

.warehouse-list__keyword {
  width: 260px;
}

.warehouse-list__table {
  flex: 1;
  min-height: 0;
}

.warehouse-list__empty {
  display: flex;
  flex-direction: column;
  gap: 8px;
  align-items: center;
  padding: 24px 0;
  color: var(--el-text-color-secondary);
}
</style>
