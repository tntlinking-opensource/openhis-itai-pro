<script lang="ts" setup>
/**
 * 样本定义列表（L2）：L2ListShell + L2QueryBar，对齐频次/打印模板金标。
 */
import type {
  PageSpecimenDefinitionParams,
  SpecimenDefinitionItem,
} from '#/api/basic/specimen-definition';
import type { ApiOptionItem, ApiResponse, PageApiResponse } from '#/types/api-response';

import { onMounted, ref } from 'vue';

import { Page } from '@zxplat/common-ui';
import { formatDateTime } from '@zxplat/utils';

import {
  ElButton,
  ElInput,
  ElMessage,
  ElMessageBox,
  ElOption,
  ElSelect,
  ElTable,
  ElTableColumn,
  ElTag,
} from 'element-plus';

import {
  deleteSpecimenDefinitionApi,
  disableSpecimenDefinitionApi,
  enableSpecimenDefinitionApi,
  getSpecimenDefinitionApi,
  initSpecimenDefinitionApi,
  pageSpecimenDefinitionApi,
  SPECIMEN_STATUS_ENUM,
} from '#/api/basic/specimen-definition';
import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import L2QueryBar from '#/views/demo/ui-spec/l2-list/l2-query-bar.vue';
import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';

import EditDialog from './edit-dialog.vue';

defineOptions({ name: 'BasicSpecimenDefinitionIndex' });

const queryParams = ref<PageSpecimenDefinitionParams>({
  pageNo: 1,
  pageSize: 20,
  keyword: '',
  statusEnum: undefined,
  typeEnum: undefined,
});

const tableData = ref<SpecimenDefinitionItem[]>([]);
const loading = ref(false);
const total = ref(0);

const typeEnumOptions = ref<ApiOptionItem[]>([]);
const statusEnumOptions = ref<ApiOptionItem[]>([]);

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

/** 判断样本定义是否为启用态 */
function isSpecimenActive(row: SpecimenDefinitionItem): boolean {
  return row.statusEnum === SPECIMEN_STATUS_ENUM.ACTIVE;
}

/** 状态列 Tag 类型映射 */
function statusTagType(statusEnum?: string): 'danger' | 'info' | 'success' | 'warning' {
  switch (statusEnum) {
    case SPECIMEN_STATUS_ENUM.ACTIVE: {
      return 'success';
    }
    case SPECIMEN_STATUS_ENUM.INACTIVE: {
      return 'warning';
    }
    case SPECIMEN_STATUS_ENUM.DISCARDED: {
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
    const res = await initSpecimenDefinitionApi();
    const data =
      res && typeof res === 'object' && 'data' in res
        ? (
            res as ApiResponse<{
              statusEnumOptions?: ApiOptionItem[];
              typeEnumOptions?: ApiOptionItem[];
            }>
          ).data
        : (res as {
            statusEnumOptions?: ApiOptionItem[];
            typeEnumOptions?: ApiOptionItem[];
          });
    typeEnumOptions.value = data?.typeEnumOptions ?? [];
    statusEnumOptions.value = data?.statusEnumOptions ?? [];
  } catch {
    typeEnumOptions.value = [];
    statusEnumOptions.value = [];
  }
}

/** 按当前分页与筛选条件拉取列表 */
async function loadData() {
  loading.value = true;
  try {
    const res = await pageSpecimenDefinitionApi(queryParams.value);
    const data: PageApiResponse<SpecimenDefinitionItem> | undefined =
      (res as ApiResponse<PageApiResponse<SpecimenDefinitionItem>>)?.data ??
      (res as PageApiResponse<SpecimenDefinitionItem>);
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

/** 查询重置到第一页 */
function handleSearch() {
  queryParams.value.pageNo = 1;
  void loadData();
}

/** Input 回车搜索 */
function handleKeywordEnter() {
  handleSearch();
}

/** 下拉变更即搜 */
function handleFilterChange() {
  handleSearch();
}

/** 重置筛选条件并刷新列表 */
function handleReset() {
  queryParams.value = {
    pageNo: 1,
    pageSize: 20,
    keyword: '',
    statusEnum: undefined,
    typeEnum: undefined,
  };
  void loadData();
}

/** 分页变更后重新查询 */
function handlePagination(pagination: { limit: number; page: number }) {
  queryParams.value.pageNo = pagination.page;
  queryParams.value.pageSize = pagination.limit;
  void loadData();
}

const dialogVisible = ref(false);
const dialogFormData = ref<Partial<SpecimenDefinitionItem>>({});

/** 打开新增弹窗 */
function handleAdd() {
  dialogFormData.value = {};
  dialogVisible.value = true;
}

/** 编辑前拉取详情 */
async function handleEdit(row: SpecimenDefinitionItem) {
  const id = row.id !== null && row.id !== undefined ? String(row.id) : undefined;
  if (!id) {
    ElMessage.warning('缺少样本定义ID');
    return;
  }
  try {
    const detail = await getSpecimenDefinitionApi(id);
    dialogFormData.value = detail ?? { ...row, id };
    dialogVisible.value = true;
  } catch {
    ElMessage.error('获取样本详情失败，请稍后重试');
  }
}

/** 保存成功后刷新列表 */
function handleDialogSuccess() {
  void loadData();
}

/** 启用样本定义 */
async function handleEnable(row: SpecimenDefinitionItem) {
  const id = row.id !== null && row.id !== undefined ? String(row.id) : undefined;
  if (!id) {
    ElMessage.warning('缺少样本定义ID');
    return;
  }
  try {
    await enableSpecimenDefinitionApi(id);
    ElMessage.success('已启用');
    void loadData();
  } catch {
    ElMessage.error('启用失败，请稍后重试');
  }
}

/** 停用样本定义 */
async function handleDisable(row: SpecimenDefinitionItem) {
  const id = row.id !== null && row.id !== undefined ? String(row.id) : undefined;
  if (!id) {
    ElMessage.warning('缺少样本定义ID');
    return;
  }
  try {
    await ElMessageBox.confirm(
      '停用后该样本将不再出现在新业务的选品中，历史记录仍可查看。确定停用吗？',
      '停用样本',
      { confirmButtonText: '确定', cancelButtonText: '取消', type: 'warning' },
    );
    await disableSpecimenDefinitionApi(id);
    ElMessage.success('已停用');
    void loadData();
  } catch (error) {
    if (error !== 'cancel') {
      ElMessage.error('停用失败，请稍后重试');
    }
  }
}

/** 逻辑删除样本定义 */
async function handleDelete(row: SpecimenDefinitionItem) {
  const id = row.id !== null && row.id !== undefined ? String(row.id) : undefined;
  if (!id) {
    ElMessage.warning('缺少样本定义ID');
    return;
  }
  try {
    await ElMessageBox.confirm(
      '建议优先使用「停用」而非删除。删除后该样本将不再出现在列表中（逻辑删除），确定继续吗？',
      '删除样本',
      { confirmButtonText: '确定删除', cancelButtonText: '取消', type: 'warning' },
    );
    loading.value = true;
    await deleteSpecimenDefinitionApi(id);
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
          <L2QueryField label="标本种类">
            <ElSelect
              v-model="queryParams.typeEnum"
              clearable
              placeholder="全部"
              @change="handleFilterChange"
            >
              <ElOption
                v-for="item in typeEnumOptions"
                :key="String(item.value)"
                :label="item.label"
                :value="String(item.value ?? '')"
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
                :value="String(item.value ?? '')"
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
        <ElTableColumn
          prop="busNo"
          label="业务编码"
          width="130"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ cellText(row.busNo) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="name" label="样本名称" min-width="140" align="center" show-overflow-tooltip>
          <template #default="{ row }">
            {{ cellText(row.name) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="typeEnumText" label="标本种类" width="120" align="center" show-overflow-tooltip>
          <template #default="{ row }">
            {{ cellText(row.typeEnumText) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="statusEnumText" label="状态" width="90" align="center">
          <template #default="{ row }">
            <ElTag :type="statusTagType(row.statusEnum)" effect="plain">
              {{ cellText(row.statusEnumText) }}
            </ElTag>
          </template>
        </ElTableColumn>
        <ElTableColumn prop="pyStr" label="拼音码" width="100" align="center" show-overflow-tooltip>
          <template #default="{ row }">
            {{ cellText(row.pyStr) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="wbStr" label="五笔码" width="100" align="center" show-overflow-tooltip>
          <template #default="{ row }">
            {{ cellText(row.wbStr) }}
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
              v-if="!isSpecimenActive(row)"
              type="primary"
              link
              @click.stop="handleEnable(row)"
            >
              启用
            </ElButton>
            <ElButton
              v-if="isSpecimenActive(row)"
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
