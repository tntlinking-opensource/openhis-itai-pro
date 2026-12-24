<script lang="ts" setup>
/**
 * 检验设备列表（L2）：L2ListShell + 多条件分页查询。
 */
import type { LabDeviceItem, PageLabDeviceParams } from '#/api/basic/lab-device';
import type { ApiOptionItem, ApiResponse, PageApiResponse } from '#/types/api-response';

import { onMounted, ref } from 'vue';

import { Page } from '@zxplat/common-ui';
import { formatDateTime } from '@zxplat/utils';

import { ElButton, ElInput, ElMessage, ElMessageBox, ElOption, ElSelect, ElTable, ElTableColumn, ElTag } from 'element-plus';

import {
  deleteLabDeviceApi,
  disableLabDeviceApi,
  enableLabDeviceApi,
  getLabDeviceApi,
  initLabDeviceApi,
  LAB_DEVICE_STATUS_ENUM,
  pageLabDeviceApi,
} from '#/api/basic/lab-device';
import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import L2QueryBar from '#/views/demo/ui-spec/l2-list/l2-query-bar.vue';
import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';

import EditDialog from './edit-dialog.vue';

defineOptions({ name: 'BasicLabDeviceIndex' });

const queryParams = ref<PageLabDeviceParams>({
  pageNo: 1,
  pageSize: 20,
  keyword: '',
  statusEnum: undefined,
  categoryCode: undefined,
  orgId: undefined,
});

const tableData = ref<LabDeviceItem[]>([]);
const loading = ref(false);
const total = ref(0);

const categoryCodeOptions = ref<ApiOptionItem[]>([]);
const statusEnumOptions = ref<ApiOptionItem[]>([]);
const organizationOptions = ref<ApiOptionItem[]>([]);

/** 跨页连续序号 */
function rowIndexMethod(index: number) {
  return (queryParams.value.pageNo - 1) * (queryParams.value.pageSize || 20) + index + 1;
}

/** 空单元格统一 -- */
function cellText(v: unknown): string {
  if (v === null || v === undefined || String(v).trim() === '') {
    return '--';
  }
  return String(v);
}

/** 判断检验设备是否为启用态 */
function isLabDeviceActive(row: LabDeviceItem): boolean {
  return row.statusEnum === LAB_DEVICE_STATUS_ENUM.ACTIVE;
}

/** 状态列 Tag 类型映射 */
function statusTagType(statusEnum?: string): 'danger' | 'info' | 'success' | 'warning' {
  switch (statusEnum) {
    case LAB_DEVICE_STATUS_ENUM.ACTIVE: {
      return 'success';
    }
    case LAB_DEVICE_STATUS_ENUM.INACTIVE: {
      return 'warning';
    }
    case LAB_DEVICE_STATUS_ENUM.DISCARDED: {
      return 'danger';
    }
    default: {
      return 'info';
    }
  }
}

/** 格式化列表中的更新时间 */
function formatUpdatedAt(value?: string): string {
  if (!value) {
    return '--';
  }
  return formatDateTime(value) || value;
}

/** 加载维护页下拉选项 */
async function loadInitOptions() {
  try {
    const res = await initLabDeviceApi();
    const data =
      res && typeof res === 'object' && 'data' in res
        ? (
            res as ApiResponse<{
              categoryCodeOptions?: ApiOptionItem[];
              organizationOptions?: ApiOptionItem[];
              statusEnumOptions?: ApiOptionItem[];
            }>
          ).data
        : (res as {
            categoryCodeOptions?: ApiOptionItem[];
            organizationOptions?: ApiOptionItem[];
            statusEnumOptions?: ApiOptionItem[];
          });
    categoryCodeOptions.value = data?.categoryCodeOptions ?? [];
    statusEnumOptions.value = data?.statusEnumOptions ?? [];
    organizationOptions.value = data?.organizationOptions ?? [];
  } catch {
    categoryCodeOptions.value = [];
    statusEnumOptions.value = [];
    organizationOptions.value = [];
  }
}

/** 按当前分页与筛选条件拉取列表 */
async function loadData() {
  loading.value = true;
  try {
    const res = await pageLabDeviceApi(queryParams.value);
    const data: PageApiResponse<LabDeviceItem> | undefined =
      (res as ApiResponse<PageApiResponse<LabDeviceItem>>)?.data ??
      (res as PageApiResponse<LabDeviceItem>);
    tableData.value = data?.content ?? [];
    total.value = data?.totalCount ?? data?.totalElements ?? 0;
  } catch {
    ElMessage.error('查询失败，请稍后重试');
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

/** 下拉筛选变更即搜 */
function handleFilterChange() {
  handleSearch();
}

/** 重置筛选条件并刷新列表 */
function handleReset() {
  queryParams.value = {
    pageNo: 1,
    pageSize: queryParams.value.pageSize || 20,
    keyword: '',
    statusEnum: undefined,
    categoryCode: undefined,
    orgId: undefined,
  };
  void loadData();
}

/** 分页变更后重新查询 */
function handlePagination(payload: { limit: number; page: number }) {
  queryParams.value.pageNo = payload.page;
  queryParams.value.pageSize = payload.limit;
  void loadData();
}

const dialogVisible = ref(false);
const dialogFormData = ref<Partial<LabDeviceItem>>({});

/** 打开新增弹窗 */
function handleAdd() {
  dialogFormData.value = {};
  dialogVisible.value = true;
}

/** 编辑前拉取详情 */
async function handleEdit(row: LabDeviceItem) {
  const id = row.id !== null && row.id !== undefined ? String(row.id) : undefined;
  if (!id) {
    ElMessage.warning('缺少设备ID');
    return;
  }
  try {
    const detail = await getLabDeviceApi(id);
    dialogFormData.value = detail ?? { ...row, id };
    dialogVisible.value = true;
  } catch {
    ElMessage.error('获取设备详情失败，请稍后重试');
  }
}

/** 保存成功后刷新列表 */
function handleDialogSuccess() {
  void loadData();
}

/** 启用检验设备 */
async function handleEnable(row: LabDeviceItem) {
  const id = row.id !== null && row.id !== undefined ? String(row.id) : undefined;
  if (!id) {
    ElMessage.warning('缺少设备ID');
    return;
  }
  try {
    await enableLabDeviceApi(id);
    ElMessage.success('已启用');
    void loadData();
  } catch {
    ElMessage.error('启用失败，请稍后重试');
  }
}

/** 停用检验设备 */
async function handleDisable(row: LabDeviceItem) {
  const id = row.id !== null && row.id !== undefined ? String(row.id) : undefined;
  if (!id) {
    ElMessage.warning('缺少设备ID');
    return;
  }
  try {
    await ElMessageBox.confirm(
      '停用后该设备将不再出现在合管配置等业务选品中，历史记录仍可查看。确定停用吗？',
      '停用设备',
      { confirmButtonText: '确定', cancelButtonText: '取消', type: 'warning' },
    );
    await disableLabDeviceApi(id);
    ElMessage.success('已停用');
    void loadData();
  } catch (error) {
    if (error !== 'cancel') {
      ElMessage.error('停用失败，请稍后重试');
    }
  }
}

/** 逻辑删除检验设备 */
async function handleDelete(row: LabDeviceItem) {
  const id = row.id !== null && row.id !== undefined ? String(row.id) : undefined;
  if (!id) {
    ElMessage.warning('缺少设备ID');
    return;
  }
  try {
    await ElMessageBox.confirm(
      '建议优先使用「停用」而非删除。删除后该设备将不再出现在列表中（逻辑删除），确定继续吗？',
      '删除设备',
      { confirmButtonText: '确定删除', cancelButtonText: '取消', type: 'warning' },
    );
    loading.value = true;
    await deleteLabDeviceApi(id);
    ElMessage.success('删除成功');
    void loadData();
  } catch (error) {
    if (error !== 'cancel') {
      ElMessage.error('删除失败，请稍后重试');
    }
  } finally {
    loading.value = false;
  }
}

onMounted(async () => {
  await loadInitOptions();
  await loadData();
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
              placeholder="名称 | 编码 | 拼音 | 五笔"
              @keyup.enter="handleKeywordEnter"
              @clear="handleSearch"
            />
          </L2QueryField>
          <L2QueryField label="设备分类">
            <ElSelect
              v-model="queryParams.categoryCode"
              clearable
              placeholder="全部"
              @change="handleFilterChange"
            >
              <ElOption
                v-for="item in categoryCodeOptions"
                :key="String(item.value)"
                :label="item.label"
                :value="item.value"
              />
            </ElSelect>
          </L2QueryField>
          <L2QueryField label="归属科室">
            <ElSelect
              v-model="queryParams.orgId"
              clearable
              filterable
              placeholder="全部"
              @change="handleFilterChange"
            >
              <ElOption
                v-for="item in organizationOptions"
                :key="String(item.value)"
                :label="item.label"
                :value="item.value"
              />
            </ElSelect>
          </L2QueryField>
          <L2QueryField label="状态">
            <ElSelect
              v-model="queryParams.statusEnum"
              clearable
              placeholder="全部"
              @change="handleFilterChange"
            >
              <ElOption
                v-for="item in statusEnumOptions"
                :key="String(item.value)"
                :label="item.label"
                :value="item.value"
              />
            </ElSelect>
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
        highlight-current-row
        empty-text="--"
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
          width="58"
          align="center"
          :index="rowIndexMethod"
        />
        <ElTableColumn prop="busNo" label="业务编码" width="130" align="center" show-overflow-tooltip>
          <template #default="{ row }">
            {{ cellText(row.busNo) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="name" label="设备名称" min-width="140" align="center" show-overflow-tooltip>
          <template #default="{ row }">
            {{ cellText(row.name) }}
          </template>
        </ElTableColumn>
        <ElTableColumn
          prop="categoryCodeText"
          label="设备分类"
          width="120"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ cellText(row.categoryCodeText) }}
          </template>
        </ElTableColumn>
        <ElTableColumn
          prop="orgName"
          label="归属科室"
          width="140"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ cellText(row.orgName) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="statusEnumText" label="状态" width="90" align="center">
          <template #default="{ row }">
            <ElTag :type="statusTagType(row.statusEnum)" effect="plain">
              {{ cellText(row.statusEnumText) }}
            </ElTag>
          </template>
        </ElTableColumn>
        <ElTableColumn prop="updatedAt" label="更新时间" width="170" align="center">
          <template #default="{ row }">
            {{ formatUpdatedAt(row.updatedAt) }}
          </template>
        </ElTableColumn>
        <ElTableColumn label="操作" width="200" align="center" fixed="right">
          <template #default="{ row }">
            <ElButton type="primary" link @click.stop="handleEdit(row)">编辑</ElButton>
            <ElButton
              v-if="!isLabDeviceActive(row)"
              type="primary"
              link
              @click.stop="handleEnable(row)"
            >
              启用
            </ElButton>
            <ElButton
              v-if="isLabDeviceActive(row)"
              type="warning"
              link
              @click.stop="handleDisable(row)"
            >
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
      @success="handleDialogSuccess"
    />
  </Page>
</template>
