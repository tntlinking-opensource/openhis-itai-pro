<script setup lang="ts">
/** PEIS 诊断配置列表（L2）。 */

import type { PeisCommonResultDto, PeisDiagnosisTemplateDto } from '#/api/peis/diagnosis-config';

import { onMounted, reactive, ref, watch } from 'vue';

import { Page } from '@zxplat/common-ui';

import {
  saveCommonResultApi,
  saveDiagnosisTemplateApi,
  searchCommonResultApi,
  searchDiagnosisTemplateApi,
} from '#/api/peis/diagnosis-config';
import { useRequest } from '#/hooks/use-request';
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
  ElTabPane,
  ElTable,
  ElTableColumn,
  ElTabs,
} from 'element-plus';

import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import L2QueryBar from '#/views/demo/ui-spec/l2-list/l2-query-bar.vue';
import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';

defineOptions({ name: 'PeisDiagnosisConfig' });

type DiagnosisTab = 'template' | 'commonResult';

const activeTab = ref<DiagnosisTab>('template');
const list = ref<Array<PeisDiagnosisTemplateDto | PeisCommonResultDto>>([]);
const total = ref(0);
const editVisible = ref(false);
const editForm = ref<Record<string, any>>({});

const query = reactive({
  pageNo: 1,
  pageSize: 20,
  keyword: '',
});

const statusOptions = [
  { value: 'active', label: '启用' },
  { value: 'inactive', label: '停用' },
];

/** 体检诊断专用来源（与院内 hospital_dx 隔离，不进医生站） */
const PEIS_DX_SOURCE = 'peis_dx';

const sourceLabelMap: Record<string, string> = {
  peis_dx: '体检诊断',
  hospital_dx: '院内诊断',
};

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
  void runLoad();
}

async function loadByTab() {
  const params = {
    keyword: String(query.keyword || '').trim() || undefined,
    pageNo: query.pageNo,
    pageSize: query.pageSize,
  };
  if (activeTab.value === 'template') {
    const res = await searchDiagnosisTemplateApi(params);
    list.value = res.content ?? [];
    total.value = Number(res.totalCount ?? 0);
    return;
  }
  const res = await searchCommonResultApi(params);
  list.value = res.content ?? [];
  total.value = Number(res.totalCount ?? 0);
}

const { run: runLoad, loading } = useRequest(loadByTab, { manual: true });

function handleSearch() {
  query.pageNo = 1;
  void runLoad();
}

function handlePagination(pagination: { limit: number; page: number }) {
  query.pageNo = pagination.page;
  query.pageSize = pagination.limit;
  void runLoad();
}

watch(activeTab, () => {
  query.pageNo = 1;
  void runLoad();
});

function labelOfSource(code: unknown): string {
  const raw = String(code ?? '');
  return sourceLabelMap[raw] || raw || '—';
}

function labelOfStatus(code: unknown): string {
  const raw = String(code ?? '');
  const hit = statusOptions.find((o) => o.value === raw);
  return hit?.label || raw || '—';
}

function openCreate() {
  if (activeTab.value === 'template') {
    editForm.value = { statusEnum: 'active', categoryCode: PEIS_DX_SOURCE };
  } else {
    editForm.value = { statusEnum: 'active', sortNum: 1 };
  }
  editVisible.value = true;
}

function openEdit(row: Record<string, any>) {
  editForm.value = { ...row };
  editVisible.value = true;
}

async function handleSave() {
  const form = editForm.value;
  if (activeTab.value === 'template') {
    if (!form.code?.trim() || !form.display?.trim()) {
      ElMessage.warning('请填写诊断编码与名称');
      return;
    }
    await saveDiagnosisTemplateApi({
      // 雪花 ID 以字符串提交，避免精度丢失
      definitionId: form.definitionId ? String(form.definitionId) : undefined,
      code: form.code.trim(),
      display: form.display.trim(),
      // 来源由后端固定 peis_dx；此处不传业务分类以免误写入 typeCode
      statusEnum: form.statusEnum || 'active',
    });
  } else {
    if (!form.display?.trim()) {
      ElMessage.warning('请填写常见结果名称');
      return;
    }
    await saveCommonResultApi({
      id: form.id ? Number(form.id) : undefined,
      observationDefinitionId: form.observationDefinitionId
        ? Number(form.observationDefinitionId)
        : undefined,
      deptOrgId: form.deptOrgId ? Number(form.deptOrgId) : undefined,
      display: form.display.trim(),
      valueString: form.valueString,
      interpretationCode: form.interpretationCode,
      sortNum: form.sortNum ?? 1,
      statusEnum: form.statusEnum || 'active',
    });
  }
  ElMessage.success('已保存');
  editVisible.value = false;
  query.pageNo = 1;
  await runLoad();
}

onMounted(() => {
  void runLoad();
});
</script>

<template>
  <Page
    title="诊断与表达式"
    description="诊断建议库（来源：体检诊断 peis_dx，不进医生站）/ 常见结果"
    auto-content-height
    content-class="relative flex h-full min-h-0 flex-col overflow-hidden !bg-white !p-0"
  >
    <ElTabs v-model="activeTab" class="mb-3">
      <ElTabPane label="诊断建议库" name="template" />
      <ElTabPane label="常见结果" name="commonResult" />
    </ElTabs>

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
              placeholder="编码/名称"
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
        <template v-if="activeTab === 'template'">
          <ElTableColumn prop="code" label="编码" min-width="120" align="center">
            <template #default="{ row }">{{ cellText(row.code) }}</template>
          </ElTableColumn>
          <ElTableColumn prop="display" label="名称" min-width="180" align="center">
            <template #default="{ row }">{{ cellText(row.display) }}</template>
          </ElTableColumn>
          <ElTableColumn label="来源" width="120" align="center">
            <template #default="{ row }">{{ labelOfSource(row.categoryCode) }}</template>
          </ElTableColumn>
          <ElTableColumn label="状态" width="90" align="center">
            <template #default="{ row }">{{ labelOfStatus(row.statusEnum) }}</template>
          </ElTableColumn>
        </template>
        <template v-else>
          <ElTableColumn prop="display" label="名称" min-width="160" align="center">
            <template #default="{ row }">{{ cellText(row.display) }}</template>
          </ElTableColumn>
          <ElTableColumn prop="valueString" label="默认值" min-width="140" align="center">
            <template #default="{ row }">{{ cellText(row.valueString) }}</template>
          </ElTableColumn>
          <ElTableColumn prop="interpretationCode" label="解读" width="90" align="center">
            <template #default="{ row }">{{ cellText(row.interpretationCode) }}</template>
          </ElTableColumn>
          <ElTableColumn prop="sortNum" label="排序" width="80" align="center">
            <template #default="{ row }">{{ cellText(row.sortNum) }}</template>
          </ElTableColumn>
          <ElTableColumn label="状态" width="90" align="center">
            <template #default="{ row }">{{ cellText(row.statusEnum) }}</template>
          </ElTableColumn>
        </template>
        <ElTableColumn label="操作" width="100" align="center" fixed="right">
          <template #default="{ row }">
            <ElButton link type="primary" @click="openEdit(row)">编辑</ElButton>
          </template>
        </ElTableColumn>
      </ElTable>
    </L2ListShell>

    <ElDialog v-model="editVisible" title="编辑" width="520px" destroy-on-close>
      <ElForm label-width="120px">
        <template v-if="activeTab === 'template'">
          <ElFormItem label="编码" required>
            <ElInput v-model="editForm.code" />
          </ElFormItem>
          <ElFormItem label="名称" required>
            <ElInput v-model="editForm.display" />
          </ElFormItem>
          <ElFormItem label="来源">
            <ElInput model-value="体检诊断" disabled />
          </ElFormItem>
        </template>
        <template v-else>
          <ElFormItem label="名称" required>
            <ElInput v-model="editForm.display" />
          </ElFormItem>
          <ElFormItem label="默认值">
            <ElInput v-model="editForm.valueString" />
          </ElFormItem>
          <ElFormItem label="解读码">
            <ElInput v-model="editForm.interpretationCode" placeholder="H/L/N" />
          </ElFormItem>
          <ElFormItem label="小项OD主键">
            <ElInput v-model="editForm.observationDefinitionId" />
          </ElFormItem>
          <ElFormItem label="科室主键">
            <ElInput v-model="editForm.deptOrgId" />
          </ElFormItem>
          <ElFormItem label="排序">
            <ElInputNumber v-model="editForm.sortNum" :min="0" class="w-full" />
          </ElFormItem>
        </template>
        <ElFormItem label="状态">
          <ElSelect v-model="editForm.statusEnum" class="w-full">
            <ElOption
              v-for="opt in statusOptions"
              :key="opt.value"
              :label="opt.label"
              :value="opt.value"
            />
          </ElSelect>
        </ElFormItem>
      </ElForm>
      <template #footer>
        <ElButton @click="editVisible = false">取消</ElButton>
        <ElButton type="primary" @click="handleSave">保存</ElButton>
      </template>
    </ElDialog>
  </Page>
</template>
