<script setup lang="ts">
/**
 * 系统设置定义列表（L2）：init 全量 + 前端关键字分页切片。
 */
import type { SettingDefinition } from '#/api/core/system/setting';

import { onMounted, reactive, ref } from 'vue';

import { Page } from '@zxplat/common-ui';

import { ElButton, ElInput, ElMessage, ElTable, ElTableColumn } from 'element-plus';

import { initSettingDefinitionsApi } from '#/api/core/system/setting';
import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import L2QueryBar from '#/views/demo/ui-spec/l2-list/l2-query-bar.vue';
import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';

import ConfigDialog from './config-dialog.vue';

defineOptions({ name: 'SystemSettingsIndex' });

const allDefinitions = ref<SettingDefinition[]>([]);
const tableData = ref<SettingDefinition[]>([]);
const loading = ref(false);
const total = ref(0);

const initQueryParams = {
  pageNo: 1,
  pageSize: 20,
  keyword: '',
};
const queryParams = reactive({ ...initQueryParams });

const dialogVisible = ref(false);
const currentDefinition = ref<null | SettingDefinition>(null);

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

/** 按关键字过滤并分页切片 */
async function handleQuery() {
  loading.value = true;
  try {
    const keyword = (queryParams.keyword || '').trim().toLowerCase();
    const filtered = keyword
      ? allDefinitions.value.filter((x) => {
          const name = (x.name || '').toLowerCase();
          const title = (x.title || '').toLowerCase();
          return name.includes(keyword) || title.includes(keyword);
        })
      : allDefinitions.value;

    total.value = filtered.length;
    const start = (queryParams.pageNo - 1) * queryParams.pageSize;
    tableData.value = filtered.slice(start, start + queryParams.pageSize);
  } catch {
    ElMessage.error('加载数据失败，请稍后重试');
    tableData.value = [];
    total.value = 0;
  } finally {
    loading.value = false;
  }
}

/** 初始化拉取全部定义 */
async function loadInit() {
  loading.value = true;
  try {
    allDefinitions.value = (await initSettingDefinitionsApi()) || [];
  } catch {
    allDefinitions.value = [];
  } finally {
    loading.value = false;
  }
}

/** 查询（回到第一页） */
function handleSearch() {
  queryParams.pageNo = 1;
  void handleQuery();
}

/** 关键字回车搜索 */
function handleKeywordEnter() {
  handleSearch();
}

/** 重置筛选 */
function handleReset() {
  Object.assign(queryParams, initQueryParams);
  void handleQuery();
}

/** 底栏分页 */
function handlePagination(payload: { page: number; limit: number }) {
  queryParams.pageSize = payload.limit;
  queryParams.pageNo = payload.page;
  void handleQuery();
}

/** 打开配置弹窗 */
function handleConfig(row: SettingDefinition) {
  currentDefinition.value = { ...row };
  dialogVisible.value = true;
}

onMounted(() => {
  void loadInit().then(() => handleQuery());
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
      :page-size="queryParams.pageSize"
      :page-sizes="[10, 20, 50]"
      @pagination="handlePagination"
    >
      <template #query>
        <L2QueryBar :searching="loading" @search="handleSearch" @reset="handleReset">
          <L2QueryField label="关键字">
            <ElInput
              v-model="queryParams.keyword"
              clearable
              placeholder="标题或名称"
              @keyup.enter="handleKeywordEnter"
              @clear="handleSearch"
            />
          </L2QueryField>
        </L2QueryBar>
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
          prop="title"
          label="标题"
          min-width="240"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ cellText(row.title) }}
          </template>
        </ElTableColumn>
        <ElTableColumn
          prop="name"
          label="名称"
          min-width="240"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ cellText(row.name) }}
          </template>
        </ElTableColumn>
        <ElTableColumn label="操作" width="120" align="center" fixed="right">
          <template #default="{ row }">
            <ElButton type="primary" link @click.stop="handleConfig(row)">配置</ElButton>
          </template>
        </ElTableColumn>
      </ElTable>
    </L2ListShell>

    <ConfigDialog v-model:visible="dialogVisible" :definition="currentDefinition" />
  </Page>
</template>
