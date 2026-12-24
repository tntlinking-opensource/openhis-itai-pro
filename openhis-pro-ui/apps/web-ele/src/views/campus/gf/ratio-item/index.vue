<script setup lang="ts">
/** 公费项目比例列表（L2）。 */
import type { GfItemRatioDto } from '#/api/campus/campus-gf-ratio';
import type { GfChargeMode } from '#/api/campus/types';

import { onMounted, reactive, ref, watch } from 'vue';

import { Page } from '@zxplat/common-ui';

import {
  disableItemRatioApi,
  pageItemRatiosApi,
  saveItemRatioApi,
} from '#/api/campus/campus-gf-ratio';
import { gfChargeModeLabel, toIdString, unwrapCampusPage } from '#/api/campus/types';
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
  ElMessageBox,
  ElTable,
  ElTableColumn,
} from 'element-plus';

import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import L2QueryBar from '#/views/demo/ui-spec/l2-list/l2-query-bar.vue';
import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';

defineOptions({ name: 'CampusGfRatioItem' });

const chargeMode = ref<GfChargeMode>('SELF_PAY_GF');
const list = ref<GfItemRatioDto[]>([]);
const total = ref(0);
const editVisible = ref(false);
const editForm = ref<Record<string, unknown>>({});

const query = reactive({
  pageNo: 1,
  pageSize: 20,
  keyword: '',
});

function rowIndexMethod(index: number) {
  return (query.pageNo - 1) * (query.pageSize || 20) + index + 1;
}

function cellText(v: unknown): string {
  if (v === null || v === undefined || String(v).trim() === '') {
    return '--';
  }
  return String(v);
}

function handleReset() {
  query.pageNo = 1;
  query.pageSize = 20;
  query.keyword = '';
  void runLoad();
}

async function loadList() {
  const res = await pageItemRatiosApi({
    chargeModeEnum: chargeMode.value,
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
  editForm.value = { ratio: 1, chargeModeEnum: chargeMode.value };
  editVisible.value = true;
}

function openEdit(row: GfItemRatioDto) {
  editForm.value = { ...row, id: toIdString(row.id) };
  editVisible.value = true;
}

async function handleSave() {
  const form = editForm.value;
  if (!String(form.itemCode || '').trim()) {
    ElMessage.warning('请填写项目编码');
    return;
  }
  await saveItemRatioApi({
    id: form.id ? toIdString(form.id) : null,
    itemCode: String(form.itemCode).trim(),
    chargeModeEnum: chargeMode.value,
    ratio: Number(form.ratio ?? 0),
    effectiveFrom: form.effectiveFrom as string | undefined,
    effectiveTo: form.effectiveTo as string | undefined,
  });
  ElMessage.success('已保存');
  editVisible.value = false;
  query.pageNo = 1;
  await runLoad();
}

async function handleDisable(row: GfItemRatioDto) {
  try {
    await ElMessageBox.confirm(`确认停用项目比例「${row.itemCode}」？`, '停用', {
      type: 'warning',
    });
  } catch {
    return;
  }
  await disableItemRatioApi({ id: row.id! });
  ElMessage.success('已停用');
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
    title="项目比例"
    description="按收费模式维护项目级公费报销比例（0～1）。"
    auto-content-height
    content-class="relative flex h-full min-h-0 flex-col overflow-hidden !bg-white !p-0"
  >
    <div class="mb-3">
      <ChargeModeSwitch v-model="chargeMode" />
    </div>

    <L2ListShell
      class="min-h-0 flex-1"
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
              placeholder="项目编码"
              @keyup.enter="handleSearch"
              @clear="handleSearch"
            />
          </L2QueryField>
        </L2QueryBar>
      </template>
      <template #toolbar>
        <ElButton type="primary" @click="openCreate">新建</ElButton>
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
        <ElTableColumn prop="itemCode" label="项目编码" min-width="140" align="center">
          <template #default="{ row }">{{ cellText(row.itemCode) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="chargeModeLabel" label="收费模式" width="110" align="center">
          <template #default="{ row }">{{ cellText(row.chargeModeLabel) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="ratio" label="比例" width="90" align="center">
          <template #default="{ row }">{{ cellText(row.ratio) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="effectiveFrom" label="生效起" min-width="150" align="center">
          <template #default="{ row }">{{ cellText(row.effectiveFrom) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="effectiveTo" label="生效止" min-width="150" align="center">
          <template #default="{ row }">{{ cellText(row.effectiveTo) }}</template>
        </ElTableColumn>
        <ElTableColumn label="操作" width="140" align="center" fixed="right">
          <template #default="{ row }">
            <ElButton link type="primary" @click="openEdit(row)">编辑</ElButton>
            <ElButton link type="primary" @click="handleDisable(row)">停用</ElButton>
          </template>
        </ElTableColumn>
      </ElTable>
    </L2ListShell>

    <ElDialog v-model="editVisible" title="项目比例" width="480px" destroy-on-close>
      <ElForm label-width="90px">
        <ElFormItem label="收费模式">
          <span>{{ gfChargeModeLabel(chargeMode) }}</span>
        </ElFormItem>
        <ElFormItem label="项目编码" required>
          <ElInput v-model="editForm.itemCode" :disabled="Boolean(editForm.id)" />
        </ElFormItem>
        <ElFormItem label="比例" required>
          <ElInputNumber v-model="editForm.ratio" :min="0" :max="1" :step="0.01" :precision="4" />
        </ElFormItem>
      </ElForm>
      <template #footer>
        <ElButton @click="editVisible = false">取消</ElButton>
        <ElButton type="primary" @click="handleSave">保存</ElButton>
      </template>
    </ElDialog>
  </Page>
</template>
