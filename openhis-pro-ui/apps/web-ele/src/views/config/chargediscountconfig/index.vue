<script setup lang="ts">
/**
 * 收费折扣配置列表（L2）：按套餐编号聚合（一编号一套餐多范围）。
 * 仅有效套餐可编辑；编辑=停用旧包后以新编号重建；无删除。
 * 壳：L2ListShell + L2QueryBar（对齐 08 §12 / demo l2-frequency）。
 */
import type {
  ChargeDiscountConfigPageInit,
  ChargeDiscountPackageDetail,
} from '#/api/basic/charge-discount-config';
import type { ApiOptionItem } from '#/types/api-response';

import { onMounted, reactive, ref } from 'vue';

import { Page } from '@zxplat/common-ui';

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
  deactivateChargeDiscountPackageApi,
  formatSchemeValueDisplay,
  isChargeDiscountConfigActive,
  loadChargeDiscountConfigPageInitApi,
  pageChargeDiscountPackagesApi,
} from '#/api/basic/charge-discount-config';
import { parsePagedRowsFromApiData } from '#/utils/api/unwrap-paged-response';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';
import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import L2QueryBar from '#/views/demo/ui-spec/l2-list/l2-query-bar.vue';
import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';

import EditDialog from './edit-dialog.vue';

defineOptions({ name: 'BasicChargeDiscountConfigIndex' });

const productTableOptions = ref<ApiOptionItem[]>([]);
const schemeOptions = ref<ApiOptionItem[]>([]);
const statusOptions = ref<ApiOptionItem[]>([]);

const query = reactive({
  packageName: '',
  schemeEnum: '',
  /** 空=全部状态 */
  statusEnum: '',
  keyword: '',
  pageNo: 1,
  pageSize: 20,
});

const rows = ref<ChargeDiscountPackageDetail[]>([]);
const total = ref(0);
const loading = ref(false);

const dialogVisible = ref(false);
/** 编辑弹窗按编号打开 */
const editBusNo = ref<null | string>(null);

/** 跨页连续序号 */
function rowIndexMethod(index: number) {
  return (query.pageNo - 1) * (query.pageSize || 20) + index + 1;
}

/** 空单元格统一 -- */
function cellText(v: unknown): string {
  if (v === null || v === undefined || String(v).trim() === '') {
    return '--';
  }
  return String(v);
}

/** 加载页初始化下拉 */
async function loadInitOptions() {
  try {
    const data = (await loadChargeDiscountConfigPageInitApi()) as
      | ChargeDiscountConfigPageInit
      | undefined;
    productTableOptions.value = data?.productTableOptions ?? [];
    schemeOptions.value = data?.schemeOptions ?? [];
    statusOptions.value = data?.statusOptions ?? [];
  } catch {
    productTableOptions.value = [];
    schemeOptions.value = [];
    statusOptions.value = [];
  }
}

/** 分页拉套餐聚合列表 */
async function loadPage() {
  loading.value = true;
  try {
    const res = await pageChargeDiscountPackagesApi({
      pageNo: query.pageNo,
      pageSize: query.pageSize,
      packageName: query.packageName.trim() || undefined,
      schemeEnum: query.schemeEnum || undefined,
      statusEnum: query.statusEnum || undefined,
      keyword: query.keyword.trim() || undefined,
    });
    const parsed = parsePagedRowsFromApiData<ChargeDiscountPackageDetail>(res);
    // 主键保持字符串，避免雪花精度丢失
    rows.value = parsed.content.map((raw) => ({
      ...raw,
      packageId: preserveApiIdForRequest(raw.packageId),
      lines: (raw.lines ?? []).map((line) => ({
        ...line,
        id: preserveApiIdForRequest(line.id),
        productId: preserveApiIdForRequest(line.productId) ?? null,
      })),
    }));
    total.value = parsed.totalCount;
  } catch (error: unknown) {
    const err = error as { message?: string; msg?: string };
    ElMessage.error(err.msg || err.message || '加载折扣套餐失败');
    rows.value = [];
    total.value = 0;
  } finally {
    loading.value = false;
  }
}

/** 查询重置到第一页 */
function handleSearch() {
  query.pageNo = 1;
  void loadPage();
}

/** Input 回车搜索 */
function handleKeywordEnter() {
  handleSearch();
}

/** 方案/状态下拉变更即搜 */
function handleFilterChange() {
  handleSearch();
}

/** 重置筛选 */
function handleReset() {
  query.packageName = '';
  query.schemeEnum = '';
  query.statusEnum = '';
  query.keyword = '';
  query.pageNo = 1;
  void loadPage();
}

/** 底栏分页 */
function handlePagination(payload: { page: number; limit: number }) {
  query.pageNo = payload.page;
  query.pageSize = payload.limit;
  void loadPage();
}

/** 打开新增 */
function handleCreate() {
  editBusNo.value = null;
  dialogVisible.value = true;
}

/** 打开编辑整包（仅有效；按编号定位） */
function handleEdit(row: ChargeDiscountPackageDetail) {
  if (!isChargeDiscountConfigActive(row.statusEnum)) {
    ElMessage.warning('仅有效套餐可编辑；停用套餐请重新新增');
    return;
  }
  const busNo = row.busNo?.trim();
  if (!busNo) {
    ElMessage.error('缺少套餐编号');
    return;
  }
  editBusNo.value = busNo;
  dialogVisible.value = true;
}

/** 停用整包（按编号） */
async function handleDeactivate(row: ChargeDiscountPackageDetail) {
  const busNo = row.busNo?.trim();
  const name = row.packageName?.trim() || busNo;
  if (!busNo) {
    return;
  }
  try {
    await ElMessageBox.confirm(
      `确认停用套餐「${name}」？其下全部有效范围将一并停用。`,
      '提示',
      { type: 'warning' },
    );
  } catch {
    return;
  }
  try {
    await deactivateChargeDiscountPackageApi({ busNo });
    ElMessage.success('已停用');
    await loadPage();
  } catch (error: unknown) {
    const err = error as { message?: string; msg?: string };
    ElMessage.error(err.msg || err.message || '停用失败');
  }
}

/** 弹窗保存成功后刷新 */
function handleDialogSuccess() {
  dialogVisible.value = false;
  void loadPage();
}

onMounted(async () => {
  await loadInitOptions();
  await loadPage();
});
</script>

<template>
  <Page
    auto-content-height
    content-class="relative flex h-full min-h-0 flex-col overflow-hidden !bg-white !p-0"
  >
    <L2ListShell
      :total="total"
      :page-no="query.pageNo"
      :page-size="query.pageSize"
      :page-sizes="[10, 20, 50]"
      @pagination="handlePagination"
    >
      <template #query>
        <L2QueryBar :searching="loading" @search="handleSearch" @reset="handleReset">
          <L2QueryField label="套餐名称">
            <ElInput
              v-model="query.packageName"
              clearable
              placeholder="套餐名称"
              @keyup.enter="handleKeywordEnter"
              @clear="handleSearch"
            />
          </L2QueryField>
          <L2QueryField label="套餐方案">
            <ElSelect
              v-model="query.schemeEnum"
              clearable
              placeholder="全部"
              @change="handleFilterChange"
            >
              <ElOption
                v-for="item in schemeOptions"
                :key="String(item.value)"
                :label="item.label"
                :value="String(item.value ?? '')"
              />
            </ElSelect>
          </L2QueryField>
          <L2QueryField label="状态">
            <ElSelect
              v-model="query.statusEnum"
              clearable
              placeholder="全部"
              @change="handleFilterChange"
            >
              <ElOption
                v-for="item in statusOptions"
                :key="String(item.value)"
                :label="item.label"
                :value="String(item.value ?? '')"
              />
            </ElSelect>
          </L2QueryField>
          <L2QueryField label="关键字">
            <ElInput
              v-model="query.keyword"
              clearable
              placeholder="编号/名称等"
              @keyup.enter="handleKeywordEnter"
              @clear="handleSearch"
            />
          </L2QueryField>
        </L2QueryBar>
      </template>

      <template #toolbar>
        <ElButton type="primary" @click="handleCreate">新增折扣套餐</ElButton>
        <span class="charge-discount-hint">
          一有效套餐一编号、多范围；仅有效可收款；编辑停用原包并以新编号重建；无删除。
        </span>
      </template>

      <ElTable
        v-loading="loading"
        class="h-full"
        height="100%"
        :data="rows"
        border
        stripe
        row-key="busNo"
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
          label="编号"
          width="140"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ cellText(row.busNo) }}
          </template>
        </ElTableColumn>
        <ElTableColumn
          prop="packageName"
          label="套餐名称"
          min-width="140"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ cellText(row.packageName) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="schemeEnumText" label="方案" width="100" align="center">
          <template #default="{ row }">
            {{ cellText(row.schemeEnumText || row.schemeEnum) }}
          </template>
        </ElTableColumn>
        <ElTableColumn label="范围" min-width="220" align="center" show-overflow-tooltip>
          <template #default="{ row }">
            <span>{{ cellText(row.scopeSummary) }}</span>
            <span v-if="row.lineCount" class="line-count">（{{ row.lineCount }}项）</span>
          </template>
        </ElTableColumn>
        <ElTableColumn label="优惠值" width="110" align="right" header-align="right">
          <template #default="{ row }">
            {{ formatSchemeValueDisplay(row) || '--' }}
          </template>
        </ElTableColumn>
        <ElTableColumn label="状态" width="90" align="center">
          <template #default="{ row }">
            <ElTag
              :type="isChargeDiscountConfigActive(row.statusEnum) ? 'success' : 'info'"
              effect="plain"
            >
              {{ cellText(row.statusEnumText || row.statusEnum) }}
            </ElTag>
          </template>
        </ElTableColumn>
        <ElTableColumn
          prop="remark"
          label="备注"
          min-width="100"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ cellText(row.remark) }}
          </template>
        </ElTableColumn>
        <ElTableColumn label="操作" width="160" align="center" fixed="right">
          <template #default="{ row }">
            <ElButton
              link
              type="primary"
              :disabled="!isChargeDiscountConfigActive(row.statusEnum)"
              @click="handleEdit(row)"
            >
              编辑
            </ElButton>
            <ElButton
              v-if="isChargeDiscountConfigActive(row.statusEnum)"
              link
              type="warning"
              @click="handleDeactivate(row)"
            >
              停用
            </ElButton>
          </template>
        </ElTableColumn>
      </ElTable>
    </L2ListShell>

    <EditDialog
      v-if="dialogVisible"
      :visible="dialogVisible"
      :bus-no="editBusNo"
      :product-table-options="productTableOptions"
      :scheme-options="schemeOptions"
      @update:visible="(v) => (dialogVisible = v)"
      @success="handleDialogSuccess"
    />
  </Page>
</template>

<style scoped>
.charge-discount-hint {
  margin-left: 8px;
  color: var(--el-text-color-secondary);
  font-size: 13px;
  line-height: 1.4;
}

.line-count {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
</style>
