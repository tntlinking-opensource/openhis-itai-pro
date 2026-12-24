<script setup lang="ts">
/** 元数据字段列表（L2） */
import type { MetadataFieldDto } from '#/api/emr/metadata-field';

import { computed, reactive, ref } from 'vue';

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

import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import L2QueryBar from '#/views/demo/ui-spec/l2-list/l2-query-bar.vue';
import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';

import {
  checkMetadataFieldReferenceApi,
  deleteMetadataFieldApi,
  getMetadataFieldByIdApi,
  getMetadataFieldListApi,
} from '#/api/emr/metadata-field';
import { useRequest } from '#/hooks/use-request';

import MetadataFieldEditDialog from './metadata-field-edit-dialog.vue';
import {
  formatMetadataControlType,
  formatMetadataValueSource,
  METADATA_VALUE_SOURCE_OPTIONS,
} from './metadata-field.constants';

defineOptions({
  name: 'EmrMetadataFieldTab',
});

const list = ref<MetadataFieldDto[]>([]);
const total = ref(0);
const editDialogRef = ref<InstanceType<typeof MetadataFieldEditDialog> | null>(null);

const queryParams = reactive<{
  pageNo: number;
  pageSize: number;
  keyword?: string;
  valueSource?: string;
  isEnabled?: boolean;
}>({
  pageNo: 1,
  pageSize: 20,
  isEnabled: true,
});

const { run: runList, loading: listLoading } = useRequest(getMetadataFieldListApi, {
  manual: true,
});
const { run: runDelete, loading: deleteLoading } = useRequest(deleteMetadataFieldApi, {
  manual: true,
  onSuccess: () => {
    ElMessage.success('删除成功');
    getList();
  },
});

const tableLoading = computed(() => listLoading.value || deleteLoading.value);

const L2_TABLE_HEADER = {
  background: '#f5f7fa',
  color: '#303133',
  fontWeight: '600',
  borderColor: '#b0b5bf',
} as const;

const L2_TABLE_CELL = { borderColor: '#b0b5bf' } as const;

function rowIndexMethod(index: number) {
  return (queryParams.pageNo - 1) * queryParams.pageSize + index + 1;
}

function cellText(v: unknown): string {
  if (v === null || v === undefined || String(v).trim() === '') {
    return '--';
  }
  return String(v);
}

function handleSearch() {
  queryParams.pageNo = 1;
  void getList();
}

async function getList() {
  try {
    const params = {
      pageNo: queryParams.pageNo,
      pageSize: queryParams.pageSize,
      keyword: queryParams.keyword?.trim() || undefined,
      valueSource: queryParams.valueSource || undefined,
      isEnabled: typeof queryParams.isEnabled === 'boolean' ? queryParams.isEnabled : undefined,
    };
    const res = await runList(params);
    list.value = res?.content ?? [];
    total.value = Number(res?.totalCount ?? 0);
  } catch (error) {
    console.error(error);
    list.value = [];
    total.value = 0;
  }
}

function handleReset() {
  queryParams.keyword = undefined;
  queryParams.valueSource = undefined;
  queryParams.isEnabled = true;
  queryParams.pageNo = 1;
  queryParams.pageSize = 20;
  void getList();
}

function handlePagination(pagination: { limit: number; page: number }) {
  queryParams.pageNo = pagination.page;
  queryParams.pageSize = pagination.limit;
  getList();
}

function openCreate() {
  editDialogRef.value?.openCreate();
}

async function openEdit(row: MetadataFieldDto) {
  const id = row.id;
  if (id === undefined || id === null) {
    ElMessage.error('缺少元数据字段 ID');
    return;
  }
  try {
    // 拉详情，确保带上 chsKeys（列表行可能是旧缓存/未含该列）
    const detail = await getMetadataFieldByIdApi({ id: String(id) });
    editDialogRef.value?.openEdit(detail ?? row);
  } catch (error) {
    console.error(error);
    editDialogRef.value?.openEdit(row);
  }
}

async function handleDelete(row: MetadataFieldDto) {
  const id = row.id;
  const fieldKey = row.fieldKey;
  if (id === undefined || id === null || !fieldKey) return;

  try {
    const refCheck = await checkMetadataFieldReferenceApi({ fieldKey });
    if (refCheck?.referenced) {
      const names = refCheck.templateNames?.join('、') || '未知模板';
      ElMessage.warning(`该字段已被模板引用（${names}），请禁用而非删除`);
      return;
    }
  } catch (error) {
    console.error(error);
  }

  ElMessageBox.confirm(`确定删除元数据字段「${row.label ?? fieldKey}」吗？`, '提示', {
    cancelButtonText: '取消',
    confirmButtonText: '确定',
    type: 'warning',
  }).then(() => {
    runDelete({ id: String(id) });
  });
}

function isRowEnabled(row: MetadataFieldDto) {
  return row.isEnabled !== false;
}

defineExpose({
  refresh: getList,
});

getList();
</script>

<template>
  <div class="metadata-field-tab">
    <L2ListShell
      :total="total"
      :page-no="queryParams.pageNo"
      :page-size="queryParams.pageSize"
      :page-sizes="[10, 20, 50]"
      @pagination="handlePagination"
    >
      <template #query>
        <L2QueryBar :searching="tableLoading" @search="handleSearch" @reset="handleReset">
          <L2QueryField label="关键词">
            <ElInput
              v-model="queryParams.keyword"
              clearable
              placeholder="fieldKey / 显示名"
              @keyup.enter="handleSearch"
              @clear="handleSearch"
            />
          </L2QueryField>
          <L2QueryField label="取值来源">
            <ElSelect
              v-model="queryParams.valueSource"
              clearable
              filterable
              placeholder="全部"
              @change="handleSearch"
            >
              <ElOption label="全部" value="" />
              <ElOption
                v-for="opt in METADATA_VALUE_SOURCE_OPTIONS"
                :key="String(opt.value)"
                :label="opt.label"
                :value="opt.value"
              />
            </ElSelect>
          </L2QueryField>
          <L2QueryField label="状态">
            <ElSelect
              v-model="queryParams.isEnabled"
              clearable
              placeholder="全部"
              @change="handleSearch"
            >
              <ElOption label="启用" :value="true" />
              <ElOption label="停用" :value="false" />
            </ElSelect>
          </L2QueryField>
        </L2QueryBar>
      </template>
      <template #toolbar>
        <ElButton type="primary" @click="openCreate">新增字段</ElButton>
      </template>
      <ElTable
        v-loading="tableLoading"
        class="h-full"
        height="100%"
        :data="list"
        border
        stripe
        row-key="id"
        :header-cell-style="L2_TABLE_HEADER"
        :cell-style="L2_TABLE_CELL"
      >
        <ElTableColumn type="index" label="序号" width="60" align="center" :index="rowIndexMethod" />
        <ElTableColumn
          prop="fieldKey"
          label="fieldKey"
          min-width="140"
          align="center"
          header-align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">{{ cellText(row.fieldKey) }}</template>
        </ElTableColumn>
        <ElTableColumn
          prop="label"
          label="显示名"
          min-width="120"
          align="center"
          header-align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">{{ cellText(row.label) }}</template>
        </ElTableColumn>
        <ElTableColumn label="控件类型" width="100" align="center" header-align="center">
          <template #default="{ row }">
            {{ formatMetadataControlType(row.controlType) }}
          </template>
        </ElTableColumn>
        <ElTableColumn label="取值来源" width="120" align="center" header-align="center">
          <template #default="{ row }">
            {{ formatMetadataValueSource(row.valueSource) || '--' }}
          </template>
        </ElTableColumn>
        <ElTableColumn
          prop="sourcePath"
          label="source_path"
          min-width="160"
          align="center"
          header-align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">{{ cellText(row.sourcePath) }}</template>
        </ElTableColumn>
        <ElTableColumn label="可编辑" width="88" align="center" header-align="center">
          <template #default="{ row }">
            <ElTag :type="row.editableDefault !== false ? 'success' : 'info'">
              {{ row.editableDefault !== false ? '是' : '否' }}
            </ElTag>
          </template>
        </ElTableColumn>
        <ElTableColumn label="必填" width="72" align="center" header-align="center">
          <template #default="{ row }">
            <ElTag :type="row.isRequired === true ? 'danger' : 'info'">
              {{ row.isRequired === true ? '是' : '否' }}
            </ElTag>
          </template>
        </ElTableColumn>
        <ElTableColumn label="可删" width="72" align="center" header-align="center">
          <template #default="{ row }">
            <ElTag :type="row.allowDelete !== false ? 'success' : 'warning'">
              {{ row.allowDelete !== false ? '是' : '否' }}
            </ElTag>
          </template>
        </ElTableColumn>
        <ElTableColumn prop="maskRule" label="脱敏" width="88" align="center" header-align="center">
          <template #default="{ row }">{{ cellText(row.maskRule) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="sortOrder" label="排序" width="72" align="center" header-align="center">
          <template #default="{ row }">{{ row.sortOrder ?? '--' }}</template>
        </ElTableColumn>
        <ElTableColumn label="状态" width="88" align="center" header-align="center">
          <template #default="{ row }">
            <ElTag :type="isRowEnabled(row) ? 'success' : 'warning'">
              {{ isRowEnabled(row) ? '启用' : '停用' }}
            </ElTag>
          </template>
        </ElTableColumn>
        <ElTableColumn label="操作" width="140" align="center" header-align="center" fixed="right">
          <template #default="{ row }">
            <ElButton link type="primary" @click="openEdit(row)">编辑</ElButton>
            <ElButton link type="danger" @click="handleDelete(row)">删除</ElButton>
          </template>
        </ElTableColumn>
      </ElTable>
    </L2ListShell>
    <MetadataFieldEditDialog ref="editDialogRef" @success="getList" />
  </div>
</template>

<style scoped>
.metadata-field-tab {
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 0;
}
</style>
