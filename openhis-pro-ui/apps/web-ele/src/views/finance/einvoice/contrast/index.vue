<script setup lang="ts">
/**
 * 博思收费对照列表（L2）：L2ListShell + L2QueryBar。
 */
import type { ChargeContrastDto, PageContrastsRequest } from '#/api/einvoice-boss/contrast';

import { computed, onMounted, reactive, ref } from 'vue';

import { Page } from '@zxplat/common-ui';
import { useAccess } from '@zxplat/access';

import {
  ElButton,
  ElDialog,
  ElForm,
  ElFormItem,
  ElInput,
  ElMessage,
  ElMessageBox,
  ElTable,
  ElTableColumn,
} from 'element-plus';

import { deleteContrastApi, pageContrastsApi, saveContrastApi } from '#/api/einvoice-boss/contrast';
import { useRequest } from '#/hooks/use-request';
import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import L2QueryBar from '#/views/demo/ui-spec/l2-list/l2-query-bar.vue';
import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';

defineOptions({
  name: 'EinvoiceContrast',
});

const { hasAccessByCodes } = useAccess();
const canManage = computed(() => hasAccessByCodes(['einvoice-boss.contrast.manage']));

const tableData = ref<ChargeContrastDto[]>([]);
const total = ref(0);
const dialogVisible = ref(false);
const editingId = ref<string | undefined>();

const queryParams = reactive<PageContrastsRequest>({
  pageNo: 1,
  pageSize: 20,
  keyword: '',
});

const formModel = reactive({
  internalCode: '',
  bossChargeCode: '',
  bossChargeName: '',
  orgId: '',
});

const { run: runList, loading: listLoading } = useRequest(pageContrastsApi, { manual: true });
const { run: runSave, loading: saveLoading } = useRequest(saveContrastApi, { manual: true });
const { run: runDelete, loading: deleteLoading } = useRequest(deleteContrastApi, { manual: true });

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

/** 格式化列表时间 */
function formatDateTime(value?: string) {
  if (!value) {
    return '--';
  }
  return value.replace('T', ' ').slice(0, 16);
}

/** 清空弹窗表单 */
function resetFormModel() {
  formModel.internalCode = '';
  formModel.bossChargeCode = '';
  formModel.bossChargeName = '';
  formModel.orgId = '';
}

/** 分页拉列表 */
async function getList() {
  const result = await runList({
    keyword: queryParams.keyword?.trim() || undefined,
    pageNo: queryParams.pageNo,
    pageSize: queryParams.pageSize,
  });
  tableData.value = result?.rows ?? [];
  total.value = Number(result?.total ?? 0);
}

/** 查询回到第一页 */
function handleSearch() {
  queryParams.pageNo = 1;
  void getList();
}

/** 关键词回车搜索 */
function handleKeywordEnter() {
  handleSearch();
}

/** 重置筛选 */
function handleReset() {
  queryParams.keyword = '';
  queryParams.pageNo = 1;
  void getList();
}

/** 底栏分页 */
function handlePagination(pagination: { page: number; limit: number }) {
  queryParams.pageNo = pagination.page;
  queryParams.pageSize = pagination.limit;
  void getList();
}

/** 打开新增 */
function openCreate() {
  editingId.value = undefined;
  resetFormModel();
  dialogVisible.value = true;
}

/** 打开编辑 */
function openEdit(row: ChargeContrastDto) {
  editingId.value = row.id;
  formModel.internalCode = row.internalCode ?? '';
  formModel.bossChargeCode = row.bossChargeCode ?? '';
  formModel.bossChargeName = row.bossChargeName ?? '';
  formModel.orgId = row.orgId ?? '';
  dialogVisible.value = true;
}

/** 保存对照 */
async function handleSave() {
  const internalCode = formModel.internalCode.trim();
  const bossChargeCode = formModel.bossChargeCode.trim();
  const bossChargeName = formModel.bossChargeName.trim();
  if (!internalCode || !bossChargeCode) {
    ElMessage.warning('请填写院内编码和博思收费编码');
    return;
  }
  const orgId = formModel.orgId.trim();
  await runSave({
    id: editingId.value,
    orgId: orgId || undefined,
    internalCode,
    bossChargeCode,
    bossChargeName: bossChargeName || undefined,
  });
  ElMessage.success(editingId.value ? '已更新' : '已新增');
  dialogVisible.value = false;
  await getList();
}

/** 删除对照 */
async function handleDelete(row: ChargeContrastDto) {
  if (!row.id) {
    return;
  }
  await ElMessageBox.confirm(
    `确定删除对照「${row.internalCode ?? ''} → ${row.bossChargeCode ?? ''}」？`,
    '删除确认',
    { type: 'warning' },
  );
  await runDelete(row.id);
  ElMessage.success('已删除');
  await getList();
}

onMounted(() => {
  void getList();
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
        <L2QueryBar :searching="listLoading" @search="handleSearch" @reset="handleReset">
          <L2QueryField label="关键词" wide>
            <ElInput
              v-model="queryParams.keyword"
              clearable
              placeholder="院内编码 / 博思编码 / 名称"
              @keyup.enter="handleKeywordEnter"
              @clear="handleSearch"
            />
          </L2QueryField>
        </L2QueryBar>
      </template>

      <template v-if="canManage" #toolbar>
        <ElButton type="primary" @click="openCreate">新增对照</ElButton>
      </template>

      <ElTable
        v-loading="listLoading"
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
          prop="internalCode"
          label="院内编码"
          min-width="120"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ cellText(row.internalCode) }}
          </template>
        </ElTableColumn>
        <ElTableColumn
          prop="bossChargeCode"
          label="博思收费编码"
          min-width="140"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ cellText(row.bossChargeCode) }}
          </template>
        </ElTableColumn>
        <ElTableColumn
          prop="bossChargeName"
          label="博思收费名称"
          min-width="160"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ cellText(row.bossChargeName) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="orgId" label="机构" width="100" align="center">
          <template #default="{ row }">
            {{ row.orgId ? cellText(row.orgId) : '租户默认' }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="updatedAt" label="更新时间" min-width="150" align="center">
          <template #default="{ row }">
            {{ formatDateTime(row.updatedAt) }}
          </template>
        </ElTableColumn>
        <ElTableColumn label="操作" width="140" align="center" fixed="right">
          <template #default="{ row }">
            <template v-if="canManage">
              <ElButton link type="primary" @click="openEdit(row)">编辑</ElButton>
              <ElButton link type="danger" :loading="deleteLoading" @click="handleDelete(row)">
                删除
              </ElButton>
            </template>
            <span v-else class="text-[var(--el-text-color-placeholder)]">--</span>
          </template>
        </ElTableColumn>
      </ElTable>
    </L2ListShell>

    <ElDialog
      v-model="dialogVisible"
      :title="editingId ? '编辑收费对照' : '新增收费对照'"
      width="520px"
      destroy-on-close
      align-center
    >
      <ElForm label-width="120px">
        <ElFormItem label="院内编码" required>
          <ElInput
            v-model="formModel.internalCode"
            placeholder="如 REG_FEE"
            :disabled="!!editingId"
          />
        </ElFormItem>
        <ElFormItem label="博思收费编码" required>
          <ElInput v-model="formModel.bossChargeCode" placeholder="博思平台收费项目编码" />
        </ElFormItem>
        <ElFormItem label="博思收费名称">
          <ElInput v-model="formModel.bossChargeName" placeholder="可选，便于识别" />
        </ElFormItem>
        <ElFormItem label="机构 ID">
          <ElInput v-model="formModel.orgId" placeholder="留空表示租户级默认" />
        </ElFormItem>
      </ElForm>
      <template #footer>
        <ElButton @click="dialogVisible = false">取消</ElButton>
        <ElButton type="primary" :loading="saveLoading" @click="handleSave">保存</ElButton>
      </template>
    </ElDialog>
  </Page>
</template>
