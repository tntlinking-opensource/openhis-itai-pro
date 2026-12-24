<script setup lang="ts">

import type { GfRatioRequestDto } from '#/api/campus/campus-gf-record';
import type { GfChargeMode } from '#/api/campus/types';

import { onMounted, reactive, ref, watch } from 'vue';

import { Page } from '@zxplat/common-ui';

import { createAdjustRequestApi, pageRequestsApi } from '#/api/campus/campus-gf-record';
import { gfChargeModeLabel, gfRequestStatusLabel, unwrapCampusPage } from '#/api/campus/types';
import { useRequest } from '#/hooks/use-request';
import ChargeModeSwitch from '#/views/campus/components/ChargeModeSwitch.vue';
import {
  ElButton,
  ElDialog,
  ElForm,
  ElFormItem,
  ElInput,
  ElInputNumber,
  ElMessage,
  ElOption,
  ElSelect,
  ElTable,
  ElTableColumn,
  ElTag,
} from 'element-plus';

import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import L2QueryBar from '#/views/demo/ui-spec/l2-list/l2-query-bar.vue';
import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';

defineOptions({ name: 'CampusGfRecord' });

const chargeMode = ref<GfChargeMode>('SELF_PAY_GF');
const list = ref<GfRatioRequestDto[]>([]);
const total = ref(0);
const createVisible = ref(false);
const createForm = ref<Record<string, unknown>>({});

const query = reactive({
  pageNo: 1,
  pageSize: 20,
  keyword: '',
  statusEnum: undefined as string | undefined,
});

function rowIndexMethod(index: number) {
  return (query.pageNo - 1) * (query.pageSize || 20) + index + 1;
}

function cellText(v: unknown): string {
  if (v === null || v === undefined || String(v).trim() === '') return '--';
  return String(v);
}

function handleReset() {
  query.pageNo = 1;
  query.pageSize = 20;
  query.keyword = '';
  query.statusEnum = undefined;
  void runLoad();
}

async function loadList() {
  const res = await pageRequestsApi({
    chargeModeEnum: chargeMode.value,
    statusEnum: query.statusEnum || null,
    keyword: String(query.keyword || '').trim() || undefined,
    pageNo: query.pageNo,
    pageSize: query.pageSize,
  });
  const page = unwrapCampusPage(res);
  list.value = page.list;
  total.value = page.total;
}

const { run: runLoad, loading } = useRequest(loadList, { manual: true });

function handleSearch() {
  query.pageNo = 1;
  void runLoad();
}

function handlePagination(pagination: { limit: number; page: number }) {
  query.pageNo = pagination.page;
  query.pageSize = pagination.limit;
  void runLoad();
}

function openCreate() {
  createForm.value = { chargeModeEnum: chargeMode.value };
  createVisible.value = true;
}

async function handleCreate() {
  const form = createForm.value;
  if (!String(form.itemCode || '').trim()) {
    ElMessage.warning('请填写项目编码');
    return;
  }
  if (form.newRatio == null) {
    ElMessage.warning('请填写新比例');
    return;
  }
  await createAdjustRequestApi({
    chargeModeEnum: chargeMode.value,
    itemCode: String(form.itemCode).trim(),
    newRatio: Number(form.newRatio),
    oldRatio: form.oldRatio != null ? Number(form.oldRatio) : undefined,
    reason: String(form.reason || '').trim() || undefined,
  });
  ElMessage.success('申请已提交');
  createVisible.value = false;
  query.pageNo = 1;
  await runLoad();
}

watch(chargeMode, () => {
  query.pageNo = 1;
  void runLoad();
});

onMounted(() => {
  void runLoad();
});
</script>

<template>
  <Page
    title="申请记录"
    description="项目比例调整申请列表；可按收费模式与状态筛选。"
    auto-content-height
    content-class="relative flex h-full min-h-0 flex-col overflow-hidden !bg-white !p-0"
  >
    <div class="mb-3">
      <ChargeModeSwitch v-model="chargeMode" />
    </div>

    <L2ListShell
      :total="total"
      :page-no="query.pageNo"
      :page-size="query.pageSize"
      :page-sizes="[10, 20, 50]"
      @pagination="handlePagination"
    >
      <template #query>
        <L2QueryBar :searching="loading" @search="handleSearch" @reset="handleReset">
          <L2QueryField label="关键词">
            <ElInput
              v-model="query.keyword"
              clearable
              placeholder="单号/项目编码"
              @keyup.enter="handleSearch"
              @clear="handleSearch"
            />
          </L2QueryField>
          <L2QueryField label="状态">
            <ElSelect
              v-model="query.statusEnum"
              clearable
              placeholder="全部"
              @change="handleSearch"
            >
              <ElOption label="待审批" value="PENDING" />
              <ElOption label="已通过" value="APPROVED" />
              <ElOption label="已驳回" value="REJECTED" />
            </ElSelect>
          </L2QueryField>
        </L2QueryBar>
      </template>
      <template #toolbar>
        <ElButton type="primary" @click="openCreate">发起申请</ElButton>
      </template>
      <ElTable
        v-loading="loading"
        class="h-full"
        height="100%"
        :data="list"
        border
        stripe
        row-key="id"
        :header-cell-style="{
          background: '#f5f7fa',
          color: '#303133',
          fontWeight: '600',
          borderColor: '#b0b5bf',
        }"
        :cell-style="{ borderColor: '#b0b5bf' }"
      >
        <ElTableColumn type="index" label="序号" width="56" align="center" :index="rowIndexMethod" />
        <ElTableColumn prop="requestNo" label="申请单号" min-width="140" align="center">
          <template #default="{ row }">{{ cellText(row.requestNo) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="itemCode" label="项目编码" min-width="120" align="center">
          <template #default="{ row }">{{ cellText(row.itemCode) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="chargeModeLabel" label="收费模式" width="110" align="center">
          <template #default="{ row }">{{ cellText(row.chargeModeLabel) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="oldRatio" label="原比例" width="90" align="center">
          <template #default="{ row }">{{ cellText(row.oldRatio) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="newRatio" label="新比例" width="90" align="center">
          <template #default="{ row }">{{ cellText(row.newRatio) }}</template>
        </ElTableColumn>
        <ElTableColumn label="状态" width="90" align="center">
          <template #default="{ row }">
            <ElTag
              :type="
                row.statusEnum === 'APPROVED'
                  ? 'success'
                  : row.statusEnum === 'REJECTED'
                    ? 'danger'
                    : 'warning'
              "
            >
              {{ gfRequestStatusLabel(row.statusEnum) }}
            </ElTag>
          </template>
        </ElTableColumn>
        <ElTableColumn prop="applyTime" label="申请时间" min-width="150" align="center">
          <template #default="{ row }">{{ cellText(row.applyTime) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="remark" label="备注" min-width="120" align="center" show-overflow-tooltip>
          <template #default="{ row }">{{ cellText(row.remark) }}</template>
        </ElTableColumn>
      </ElTable>
    </L2ListShell>

    <ElDialog v-model="createVisible" title="发起比例调整申请" width="480px" destroy-on-close>
      <ElForm label-width="90px">
        <ElFormItem label="收费模式">
          <span>{{ gfChargeModeLabel(chargeMode) }}</span>
        </ElFormItem>
        <ElFormItem label="项目编码" required>
          <ElInput v-model="createForm.itemCode" />
        </ElFormItem>
        <ElFormItem label="原比例">
          <ElInputNumber
            v-model="createForm.oldRatio"
            :min="0"
            :max="1"
            :step="0.01"
            :precision="4"
          />
        </ElFormItem>
        <ElFormItem label="新比例" required>
          <ElInputNumber
            v-model="createForm.newRatio"
            :min="0"
            :max="1"
            :step="0.01"
            :precision="4"
          />
        </ElFormItem>
        <ElFormItem label="原因">
          <ElInput v-model="createForm.reason" type="textarea" :rows="2" />
        </ElFormItem>
      </ElForm>
      <template #footer>
        <ElButton @click="createVisible = false">取消</ElButton>
        <ElButton type="primary" @click="handleCreate">提交</ElButton>
      </template>
    </ElDialog>
  </Page>
</template>
