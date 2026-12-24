<script setup lang="ts">
/**
 * 平台字典镜像（L2）：本地 1901 字典分页 + 手动同步。
 */
import type {
  PlatformDictItem,
  PlatformDictSyncLog,
  SyncPlatformDictFrom1901Params,
} from '#/chs/api/platform-dict';
import type { ChargeType } from '#/api/core/common';
import type { PageParams } from '#/types/api-response';

import { computed, onMounted, reactive, ref } from 'vue';
import { useRoute } from 'vue-router';

import { Page } from '@zxplat/common-ui';

import {
  ElAlert,
  ElButton,
  ElCheckbox,
  ElDescriptions,
  ElDescriptionsItem,
  ElForm,
  ElFormItem,
  ElInput,
  ElInputNumber,
  ElMessage,
  ElMessageBox,
  ElOption,
  ElSelect,
  ElTable,
  ElTableColumn,
  ElTag,
} from 'element-plus';

import { getChargeTypeListApi } from '#/api/core/common';
import {
  getPlatformDictLastSyncLogApi,
  pagePlatformDictApi,
  syncPlatformDictFrom1901Api,
} from '#/chs/api/platform-dict';
import {
  filterInsuranceChargeTypes,
  resolveDefaultInsuranceBusNo,
} from '#/chs/constants/insurance-contract';
import {
  PLATFORM_DICT_SYNC_HINT,
  YB_PLATFORM_DICT_DEFAULT,
  YB_PLATFORM_DICT_TYPE_MED_TYPE,
  YB_PLATFORM_DICT_TYPE_OPTIONS,
} from '#/chs/constants/platform-dict';
import AppDialog from '#/components/app-dialog.vue';
import { ensureInsuranceSignIn } from '#/chs/utils/ensure-insurance-sign-in';
import { useRequest } from '#/hooks/use-request';
import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import L2QueryBar from '#/views/demo/ui-spec/l2-list/l2-query-bar.vue';
import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';

defineOptions({ name: 'ChsPlatformDictPage' });

const route = useRoute();

interface PlatformDictQuery extends PageParams {
  dictType?: string;
  keyword?: string;
}

const queryParams = reactive<PlatformDictQuery>({
  pageNo: 1,
  pageSize: 20,
  dictType: YB_PLATFORM_DICT_DEFAULT,
  keyword: '',
});

const tableData = ref<PlatformDictItem[]>([]);
const total = ref(0);

const chargeTypeOptions = ref<ChargeType[]>([]);
const syncContractBusNo = ref<string>();
const lastSyncLog = ref<PlatformDictSyncLog | null>(null);

const syncDialogVisible = ref(false);
const syncForm = ref<SyncPlatformDictFrom1901Params>({
  dictType: YB_PLATFORM_DICT_DEFAULT,
  queryAdmdvs: '',
  parentValue: '',
  recursive: true,
  pageSize: 500,
});

const tableHeaderStyle = {
  background: '#f5f7fa',
  color: '#303133',
  fontWeight: '600',
  borderColor: '#b0b5bf',
} as const;

const tableCellStyle = { borderColor: '#b0b5bf' } as const;

const lastSyncStatusTag = computed(() => {
  const log = lastSyncLog.value;
  if (!log) return { type: 'info' as const, text: '未同步' };
  const rows = log.rowsUpserted ?? 0;
  if (rows <= 0) {
    if (log.status === 'FAILED') return { type: 'danger' as const, text: '失败' };
    return { type: 'warning' as const, text: '未写入' };
  }
  const status = log.status;
  if (status === 'SUCCESS') return { type: 'success' as const, text: '成功' };
  if (status === 'FAILED') return { type: 'danger' as const, text: '失败' };
  return { type: 'info' as const, text: status || '未知' };
});

const { loading: pageLoading, run: runPageQuery } = useRequest(pagePlatformDictApi, {
  manual: true,
  onSuccess: (result) => {
    tableData.value = result.content;
    total.value = result.totalCount;
  },
});

const { loading: syncLogLoading, run: runLoadSyncLog } = useRequest(getPlatformDictLastSyncLogApi, {
  manual: true,
  showErrorMessage: false,
  onSuccess: (log) => {
    lastSyncLog.value = log;
  },
});

const { loading: syncLoading, run: runSync } = useRequest(syncPlatformDictFrom1901Api, {
  manual: true,
  errorMessage: (error) => {
    const err = error as {
      message?: string;
      msg?: string;
      response?: { data?: { message?: string } };
    };
    return err?.message || err?.msg || err?.response?.data?.message || '1901 同步失败，请稍后重试';
  },
  onSuccess: (result) => {
    const rows = result.rowsUpserted ?? 0;
    ElMessage.success(`1901 同步完成，写入 ${rows} 行`);
    if (result.dictType) {
      queryParams.dictType = result.dictType;
    }
    syncDialogVisible.value = false;
    void refreshAfterSync();
  },
});

const { loading: signInLoading, run: runSignIn } = useRequest(ensureInsuranceSignIn, {
  manual: true,
  onSuccess: () => ElMessage.success('医保签到成功'),
});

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

/** 校验字典类型已选 */
function requireDictType(): string | undefined {
  const dictType = String(queryParams.dictType ?? '').trim();
  if (!dictType) {
    ElMessage.warning('请选择字典类型');
    return undefined;
  }
  return dictType;
}

/** 拉取分页列表 */
async function loadList() {
  const dictType = requireDictType();
  if (!dictType) return;
  await runPageQuery({
    pageNo: queryParams.pageNo ?? 1,
    pageSize: queryParams.pageSize ?? 20,
    dictType,
    keyword: queryParams.keyword?.trim() || undefined,
  });
}

/** 查询（回到第一页） */
function handleSearch() {
  queryParams.pageNo = 1;
  void loadList();
  void loadLastSyncLog();
}

/** 关键字回车搜索 */
function handleKeywordEnter() {
  handleSearch();
}

/** 字典类型下拉变更即搜 */
function handleDictTypeChange() {
  handleSearch();
}

/** 重置筛选 */
function handleReset() {
  queryParams.pageNo = 1;
  queryParams.pageSize = 20;
  queryParams.dictType = YB_PLATFORM_DICT_DEFAULT;
  queryParams.keyword = '';
  void loadList();
  void loadLastSyncLog();
}

/** 底栏分页 */
function handlePagination(pagination: { limit: number; page: number }) {
  queryParams.pageNo = pagination.page;
  queryParams.pageSize = pagination.limit;
  void loadList();
}

/** 加载最近一次 1901 同步日志 */
async function loadLastSyncLog() {
  const dictType = requireDictType();
  if (!dictType) return;
  await runLoadSyncLog(dictType);
}

/** 同步成功后刷新列表与日志 */
async function refreshAfterSync() {
  await loadLastSyncLog();
  queryParams.pageNo = 1;
  await loadList();
}

/** 打开 1901 手动同步弹窗 */
function openSyncDialog() {
  const busNo = syncContractBusNo.value?.trim();
  if (!busNo) {
    ElMessage.warning('请先加载医保契约');
    return;
  }
  syncForm.value = {
    contractBusNo: busNo,
    dictType: queryParams.dictType || YB_PLATFORM_DICT_DEFAULT,
    queryAdmdvs: '',
    parentValue: '',
    recursive: (queryParams.dictType || YB_PLATFORM_DICT_DEFAULT) !== YB_PLATFORM_DICT_TYPE_MED_TYPE,
    pageSize: 500,
  };
  syncDialogVisible.value = true;
}

/** 确认执行 1901 同步 */
async function handleConfirmSync() {
  const busNo = syncContractBusNo.value?.trim();
  if (!busNo) {
    ElMessage.warning('请选择医保契约');
    return;
  }
  try {
    await ElMessageBox.confirm(
      '将从省平台 1901 拉取字典并 upsert 至本地镜像，耗时可能较长，是否继续？',
      '1901 手动同步',
      { type: 'warning', confirmButtonText: '开始同步', cancelButtonText: '取消' },
    );
  } catch {
    return;
  }
  try {
    await runSignIn(busNo);
  } catch {
    return;
  }
  await runSync({
    contractBusNo: busNo,
    dictType: syncForm.value.dictType || YB_PLATFORM_DICT_DEFAULT,
    queryAdmdvs: syncForm.value.queryAdmdvs?.trim() || undefined,
    parentValue: syncForm.value.parentValue ?? '',
    recursive: syncForm.value.recursive !== false,
    pageSize: syncForm.value.pageSize ?? 500,
  });
}

/** 医保签到 */
async function handleSignIn() {
  const busNo = syncContractBusNo.value?.trim();
  if (!busNo) {
    ElMessage.warning('暂无可用医保契约');
    return;
  }
  await runSignIn(busNo);
}

/** 加载医保契约下拉 */
async function loadChargeTypes() {
  try {
    const all = await getChargeTypeListApi();
    const eligible = filterInsuranceChargeTypes(all);
    chargeTypeOptions.value = eligible;
    syncContractBusNo.value = resolveDefaultInsuranceBusNo(
      eligible,
      (route.query.contractBusNo as string | undefined) ?? syncContractBusNo.value,
    );
  } catch {
    chargeTypeOptions.value = [];
    syncContractBusNo.value = undefined;
  }
}

/** 有效标志 Tag 类型 */
function valiFlagTagType(code?: string): 'danger' | 'info' | 'success' {
  if (code === '1') return 'success';
  if (code === '0') return 'danger';
  return 'info';
}

/** 有效标志文案 */
function formatValiFlag(code?: string): string {
  if (code === '1') return '有效';
  if (code === '0') return '无效';
  return cellText(code);
}

onMounted(async () => {
  await loadChargeTypes();
  await loadLastSyncLog();
  await loadList();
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
        <L2QueryBar :searching="pageLoading" @search="handleSearch" @reset="handleReset">
          <L2QueryField label="字典类型">
            <ElSelect v-model="queryParams.dictType" @change="handleDictTypeChange">
              <ElOption
                v-for="item in YB_PLATFORM_DICT_TYPE_OPTIONS"
                :key="item.value"
                :label="item.label"
                :value="item.value"
              />
            </ElSelect>
          </L2QueryField>
          <L2QueryField label="关键字">
            <ElInput
              v-model="queryParams.keyword"
              clearable
              placeholder="字典码或名称"
              @keyup.enter="handleKeywordEnter"
              @clear="handleSearch"
            />
          </L2QueryField>
        </L2QueryBar>
      </template>

      <template #toolbar>
        <div class="platform-dict-toolbar">
          <ElAlert :title="PLATFORM_DICT_SYNC_HINT" type="info" :closable="false" show-icon class="platform-dict-toolbar-alert" />
          <div class="platform-dict-toolbar-actions">
            <ElSelect v-model="syncContractBusNo" placeholder="同步所用医保契约" filterable class="platform-dict-contract-select">
              <ElOption
                v-for="item in chargeTypeOptions"
                :key="item.busNo"
                :label="item.busNo ? `${item.label}（${item.busNo}）` : item.label"
                :value="item.busNo"
              />
            </ElSelect>
            <ElButton type="primary" :loading="syncLoading" @click="openSyncDialog">
              1901 手动同步
            </ElButton>
            <ElButton plain :loading="signInLoading" @click="handleSignIn">医保签到</ElButton>
            <ElButton plain :loading="syncLogLoading" @click="loadLastSyncLog">刷新同步状态</ElButton>
          </div>
          <ElDescriptions v-if="lastSyncLog" :column="4" border class="platform-dict-last-sync" title="最近一次同步">
            <ElDescriptionsItem label="状态">
              <ElTag :type="lastSyncStatusTag.type" effect="light">
                {{ lastSyncStatusTag.text }}
              </ElTag>
            </ElDescriptionsItem>
            <ElDescriptionsItem label="写入行数">
              {{ lastSyncLog.rowsUpserted ?? '--' }}
            </ElDescriptionsItem>
            <ElDescriptionsItem label="查询区划">
              {{ cellText(lastSyncLog.queryAdmdvs) }}
            </ElDescriptionsItem>
            <ElDescriptionsItem label="完成时间">
              {{ cellText(lastSyncLog.finishedAt) }}
            </ElDescriptionsItem>
            <ElDescriptionsItem v-if="lastSyncLog.errorMessage" label="说明" :span="4">
              {{ lastSyncLog.errorMessage }}
            </ElDescriptionsItem>
            <ElDescriptionsItem
              v-else-if="(lastSyncLog.rowsUpserted ?? 0) <= 0"
              label="说明"
              :span="4"
            >
              本地镜像暂无数据。可先选「医疗类别 (med_type)」验证 1901 入库；参保地回显请同步「行政区划 (ADMDVS)」或「参保地区划 (INSUPLC_ADMDVS)」。
            </ElDescriptionsItem>
          </ElDescriptions>
        </div>
      </template>

      <ElTable
        v-loading="pageLoading"
        class="h-full"
        height="100%"
        :data="tableData"
        border
        stripe
        row-key="id"
        :header-cell-style="tableHeaderStyle"
        :cell-style="tableCellStyle"
      >
        <ElTableColumn type="index" label="序号" width="56" align="center" :index="rowIndexMethod" />
        <ElTableColumn prop="dictValue" label="字典码" width="110" align="center" show-overflow-tooltip>
          <template #default="{ row }">{{ cellText(row.dictValue) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="dictLabel" label="展示名" min-width="160" align="center" show-overflow-tooltip>
          <template #default="{ row }">{{ cellText(row.dictLabel) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="parentValue" label="上级" width="100" align="center">
          <template #default="{ row }">{{ cellText(row.parentValue) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="valiFlag" label="有效" width="88" align="center">
          <template #default="{ row }">
            <ElTag :type="valiFlagTagType(row.valiFlag)" effect="light">
              {{ formatValiFlag(row.valiFlag) }}
            </ElTag>
          </template>
        </ElTableColumn>
        <ElTableColumn prop="queryAdmdvs" label="同步区划" width="100" align="center">
          <template #default="{ row }">{{ cellText(row.queryAdmdvs) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="syncedAt" label="同步时间" width="168" align="center">
          <template #default="{ row }">{{ cellText(row.syncedAt) }}</template>
        </ElTableColumn>
      </ElTable>
    </L2ListShell>

    <AppDialog v-model="syncDialogVisible" title="1901 字典手动同步" width="520px">
      <ElForm label-width="108px">
        <ElFormItem label="字典类型">
          <ElSelect v-model="syncForm.dictType" class="w-full">
            <ElOption
              v-for="item in YB_PLATFORM_DICT_TYPE_OPTIONS"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </ElSelect>
        </ElFormItem>
        <ElFormItem label="查询区划">
          <ElInput
            v-model="syncForm.queryAdmdvs"
            placeholder="留空取契约 adm_vs（如 229900）"
            maxlength="6"
            clearable
          />
        </ElFormItem>
        <ElFormItem label="根 parentValue">
          <ElInput
            v-model="syncForm.parentValue"
            placeholder="默认空串；可按省根如 220000 分批"
            clearable
          />
        </ElFormItem>
        <ElFormItem label="递归子级">
          <ElCheckbox v-model="syncForm.recursive">BFS 拉取下级 parentValue</ElCheckbox>
        </ElFormItem>
        <ElFormItem label="分页大小">
          <ElInputNumber v-model="syncForm.pageSize" :min="50" :max="1000" :step="50" />
        </ElFormItem>
      </ElForm>
      <template #footer>
        <ElButton @click="syncDialogVisible = false">取消</ElButton>
        <ElButton type="primary" :loading="syncLoading" @click="handleConfirmSync">开始同步</ElButton>
      </template>
    </AppDialog>
  </Page>
</template>

<style scoped>
.platform-dict-toolbar {
  display: flex;
  flex-direction: column;
  gap: 8px;
  width: 100%;
}

.platform-dict-toolbar-alert {
  width: 100%;
  margin-bottom: 8px;
}

.platform-dict-toolbar-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  width: 100%;
  margin-bottom: 8px;
}

.platform-dict-contract-select {
  width: 280px;
  max-width: 100%;
}

.platform-dict-last-sync {
  width: 100%;
  max-width: 100%;
}
</style>
