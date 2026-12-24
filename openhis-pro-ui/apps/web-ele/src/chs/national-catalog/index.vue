<script setup lang="ts">
/**
 * 国家医保目录（L2）：本地 1312 镜像分页与平台刷新。
 */
import type { Catalog1312FilterParams } from '#/chs/constants/catalog-1312-filter';
import type { CatalogDownloadCursor, NationalCatalogItem } from '#/chs/api';
import type { ChargeType } from '#/api/core/common';
import type { PageParams } from '#/types/api-response';

import { onMounted, reactive, ref } from 'vue';
import { useRouter } from 'vue-router';

import { Page } from '@zxplat/common-ui';

import {
  ElAlert,
  ElButton,
  ElDatePicker,
  ElInput,
  ElMessage,
  ElMessageBox,
  ElOption,
  ElRadio,
  ElRadioGroup,
  ElSelect,
  ElTable,
  ElTableColumn,
  ElTag,
} from 'element-plus';

import { getChargeTypeListApi } from '#/api/core/common';
import {
  listDownloadCursorsApi,
  pageNationalCatalogApi,
  refreshFromPlatform1312Api,
} from '#/chs/api';
import { ensureInsuranceSignIn } from '#/chs/utils/ensure-insurance-sign-in';
import {
  CATALOG_1312_SCOPE_HINT,
  formatCatalogListType,
  formatChrgitmLv,
  formatLmtUsedFlag,
  formatValiFlag,
  YB_CATALOG_LIST_TYPE_OPTIONS,
  YB_CHRGITM_LV_OPTIONS,
  YB_LMT_USED_FLAG_OPTIONS,
  YB_VALI_FLAG_OPTIONS,
} from '#/chs/constants/catalog-list-type';
import { pickCatalog1312Filter } from '#/chs/constants/catalog-1312-filter';
import {
  filterInsuranceChargeTypes,
  resolveDefaultInsuranceBusNo,
} from '#/chs/constants/insurance-contract';
import AppDialog from '#/components/app-dialog.vue';
import { useRequest } from '#/hooks/use-request';
import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import L2QueryBar from '#/views/demo/ui-spec/l2-list/l2-query-bar.vue';
import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';

defineOptions({ name: 'ChsNationalCatalogPage' });

const router = useRouter();

interface NationalCatalogQuery extends PageParams, Catalog1312FilterParams {
  contractBusNo?: string;
  queryPlatformIfMiss?: boolean;
  aprvno?: string;
  spec?: string;
}

const default1312Filter = (): Catalog1312FilterParams => ({
  listType: '101',
  keyword: undefined,
  hilistCode: undefined,
  hilistName: undefined,
  pinyin: undefined,
  updtTime: undefined,
  valiFlag: '1',
  chrgitmLv: undefined,
  lmtUsedFlag: undefined,
  queryDate: undefined,
  begndate: undefined,
});

const queryParams = reactive<NationalCatalogQuery>({
  pageNo: 1,
  pageSize: 20,
  contractBusNo: undefined,
  queryPlatformIfMiss: true,
  ...default1312Filter(),
});

const tableHeaderStyle = {
  background: '#f5f7fa',
  color: '#303133',
  fontWeight: '600',
  borderColor: '#b0b5bf',
} as const;

const tableCellStyle = { borderColor: '#b0b5bf' } as const;

const tableData = ref<NationalCatalogItem[]>([]);
const total = ref(0);

const cursorDialogVisible = ref(false);
const downloadCursors = ref<CatalogDownloadCursor[]>([]);

const chargeTypeOptions = ref<ChargeType[]>([]);

const { run: runPageQuery, loading: pageLoading } = useRequest(pageNationalCatalogApi, {
  manual: true,
  onSuccess: (data) => {
    tableData.value = data.content ?? [];
    total.value = data.totalCount ?? 0;
  },
});

const { run: runRefresh1312, loading: refreshLoading } = useRequest(refreshFromPlatform1312Api, {
  manual: true,
  showErrorMessage: true,
  onSuccess: (result) => {
    const count = typeof result === 'number' ? result : (result?.upsertCount ?? 0);
    ElMessage.success(`已从平台同步 ${count} 条目录`);
    void loadList();
  },
});

const { run: runSignIn, loading: signInLoading } = useRequest(ensureInsuranceSignIn, {
  manual: true,
  showErrorMessage: true,
  onSuccess: (signNo) => {
    ElMessage.success(`签到成功：${signNo ?? ''}`);
  },
});

const { run: runListCursors, loading: cursorLoading } = useRequest(listDownloadCursorsApi, {
  manual: true,
  onSuccess: (rows) => {
    downloadCursors.value = rows ?? [];
    cursorDialogVisible.value = true;
  },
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

/** 校验医保契约 bus_no 是否已选 */
function requireContractBusNo(): string | undefined {
  const busNo = queryParams.contractBusNo;
  if (busNo === undefined || busNo === null || String(busNo).trim() === '') {
    ElMessage.warning('请先选择医保契约');
    return undefined;
  }
  return String(busNo).trim();
}

/** 组装分页查询入参（本地库 + 可选 1312 补库条件） */
function buildPageParams(): Parameters<typeof pageNationalCatalogApi>[0] | undefined {
  const contractBusNo = requireContractBusNo();
  if (!contractBusNo) return undefined;
  return {
    contractBusNo,
    ...pickCatalog1312Filter(queryParams),
    aprvno: queryParams.aprvno,
    spec: queryParams.spec,
    queryPlatformIfMiss: queryParams.queryPlatformIfMiss ?? false,
    pageNo: queryParams.pageNo ?? 1,
    pageSize: queryParams.pageSize ?? 20,
  };
}

/** 拉取国家目录分页列表 */
async function loadList() {
  const params = buildPageParams();
  if (!params) return;
  await runPageQuery(params);
}

/** 查询（回到第一页） */
function handleSearch() {
  queryParams.pageNo = 1;
  void loadList();
}

/** Input 回车搜索 */
function handleKeywordEnter() {
  handleSearch();
}

/** 下拉/日期变更即搜 */
function handleFilterChange() {
  handleSearch();
}

/** 重置筛选并重新查询 */
function handleReset() {
  const contractBusNo = queryParams.contractBusNo;
  Object.assign(queryParams, {
    pageNo: 1,
    pageSize: 20,
    contractBusNo,
    queryPlatformIfMiss: true,
    ...default1312Filter(),
  });
  void loadList();
}

/** 底栏分页 */
function handlePagination(pagination: { limit: number; page: number }) {
  queryParams.pageNo = pagination.page;
  queryParams.pageSize = pagination.limit;
  void loadList();
}

/** 从医保平台 1312 刷新当前筛选条件下的目录 */
async function handleRefreshFromPlatform() {
  const contractBusNo = requireContractBusNo();
  if (!contractBusNo) return;
  try {
    await ElMessageBox.confirm(
      '将按当前筛选条件调用医保 1312 接口并写入本地镜像，是否继续？',
      '平台刷新',
      { type: 'warning', confirmButtonText: '刷新', cancelButtonText: '取消' },
    );
  } catch {
    return;
  }
  try {
    await runSignIn(contractBusNo);
  } catch {
    return;
  }
  await runRefresh1312({
    contractBusNo,
    ...pickCatalog1312Filter(queryParams),
    pageNum: queryParams.pageNo ?? 1,
    pageSize: queryParams.pageSize ?? 20,
  });
}

/** 9001 签到 */
async function handleSignIn() {
  const contractBusNo = requireContractBusNo();
  if (!contractBusNo) return;
  await runSignIn(contractBusNo);
}

/** 查看目录下载游标 */
async function handleShowDownloadCursors() {
  const contractBusNo = requireContractBusNo();
  if (!contractBusNo) return;
  await runListCursors(contractBusNo);
}

/** 跳转 13xx 文件型目录下载页 */
function handleGoCatalogDownload() {
  const busNo = queryParams.contractBusNo;
  void router.push({
    path: '/chs/catalog-download',
    query: busNo ? { contractBusNo: String(busNo) } : undefined,
  });
}

/** 跳转医保文件管理（标准落地包扫描入库） */
function handleGoCatalogNotice() {
  void router.push({ path: '/chs/catalog-notice' });
}

/** 跳转 1901 平台字典维护 */
function handleGoPlatformDict() {
  const busNo = queryParams.contractBusNo;
  void router.push({
    path: '/chs/platform-dict',
    query: busNo ? { contractBusNo: String(busNo) } : undefined,
  });
}

/** 跳转医保目录对码 Workbench */
function handleGoMappingWorkbench() {
  const busNo = queryParams.contractBusNo;
  void router.push({
    path: '/chs/catalog-mapping-workbench',
    query: busNo ? { contractBusNo: String(busNo) } : undefined,
  });
}

/** 有效标志对应 Tag 类型 */
function valiFlagTagType(code?: string): 'danger' | 'info' | 'success' {
  if (code === '1') return 'success';
  if (code === '0') return 'danger';
  return 'info';
}

/** 加载医保契约下拉（排除 SELF_CHARGE / 历史自费码） */
async function loadChargeTypes() {
  try {
    const all = await getChargeTypeListApi();
    const eligible = filterInsuranceChargeTypes(all);
    chargeTypeOptions.value = eligible;
    queryParams.contractBusNo = resolveDefaultInsuranceBusNo(eligible, queryParams.contractBusNo);
  } catch {
    chargeTypeOptions.value = [];
    queryParams.contractBusNo = undefined;
  }
}

onMounted(async () => {
  await loadChargeTypes();
  if (queryParams.contractBusNo) {
    await loadList();
  }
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
          <L2QueryField label="医保契约">
            <ElSelect v-model="queryParams.contractBusNo" placeholder="请选择" @change="handleFilterChange">
              <ElOption
                v-for="item in chargeTypeOptions"
                :key="item.busNo"
                :label="item.busNo ? `${item.label}（${item.busNo}）` : item.label"
                :value="item.busNo"
              />
            </ElSelect>
          </L2QueryField>
          <L2QueryField label="目录类型">
            <ElSelect v-model="queryParams.listType" clearable placeholder="全部" @change="handleFilterChange">
              <ElOption
                v-for="item in YB_CATALOG_LIST_TYPE_OPTIONS"
                :key="item.value"
                :label="item.label"
                :value="item.value"
              />
            </ElSelect>
          </L2QueryField>
          <L2QueryField label="名称关键字">
            <ElInput
              v-model="queryParams.keyword"
              clearable
              placeholder="名称/拼音/医保码"
              @keyup.enter="handleKeywordEnter"
              @clear="handleSearch"
            />
          </L2QueryField>
          <L2QueryField label="目录名称">
            <ElInput
              v-model="queryParams.hilistName"
              clearable
              placeholder="1312 hilist_name"
              @keyup.enter="handleKeywordEnter"
              @clear="handleSearch"
            />
          </L2QueryField>
          <L2QueryField label="拼音码">
            <ElInput
              v-model="queryParams.pinyin"
              clearable
              placeholder="1312 pinyin"
              @keyup.enter="handleKeywordEnter"
              @clear="handleSearch"
            />
          </L2QueryField>
          <L2QueryField label="医保编码">
            <ElInput
              v-model="queryParams.hilistCode"
              clearable
              placeholder="1312 hilist_code"
              @keyup.enter="handleKeywordEnter"
              @clear="handleSearch"
            />
          </L2QueryField>
          <L2QueryField label="增量游标">
            <ElDatePicker
              v-model="queryParams.updtTime"
              type="date"
              value-format="YYYY-MM-DD"
              clearable
              placeholder="留空自动"
              @change="handleFilterChange"
            />
          </L2QueryField>
          <L2QueryField label="有效标志">
            <ElSelect v-model="queryParams.valiFlag" clearable placeholder="全部" @change="handleFilterChange">
              <ElOption
                v-for="item in YB_VALI_FLAG_OPTIONS"
                :key="item.value"
                :label="item.label"
                :value="item.value"
              />
            </ElSelect>
          </L2QueryField>
          <L2QueryField label="收费等级">
            <ElSelect v-model="queryParams.chrgitmLv" clearable placeholder="甲/乙/丙" @change="handleFilterChange">
              <ElOption
                v-for="item in YB_CHRGITM_LV_OPTIONS"
                :key="item.value"
                :label="item.label"
                :value="item.value"
              />
            </ElSelect>
          </L2QueryField>
          <L2QueryField label="限制使用">
            <ElSelect v-model="queryParams.lmtUsedFlag" clearable placeholder="全部" @change="handleFilterChange">
              <ElOption
                v-for="item in YB_LMT_USED_FLAG_OPTIONS"
                :key="item.value"
                :label="item.label"
                :value="item.value"
              />
            </ElSelect>
          </L2QueryField>
          <L2QueryField label="批准文号">
            <ElInput
              v-model="queryParams.aprvno"
              clearable
              placeholder="1301 明细模糊"
              @keyup.enter="handleKeywordEnter"
              @clear="handleSearch"
            />
          </L2QueryField>
          <L2QueryField label="规格">
            <ElInput
              v-model="queryParams.spec"
              clearable
              placeholder="1301 明细模糊"
              @keyup.enter="handleKeywordEnter"
              @clear="handleSearch"
            />
          </L2QueryField>
          <L2QueryField label="查询时间点">
            <ElDatePicker
              v-model="queryParams.queryDate"
              type="date"
              value-format="YYYY-MM-DD"
              clearable
              @change="handleFilterChange"
            />
          </L2QueryField>
          <L2QueryField label="开始日期">
            <ElDatePicker
              v-model="queryParams.begndate"
              type="date"
              value-format="YYYY-MM-DD"
              clearable
              @change="handleFilterChange"
            />
          </L2QueryField>
          <L2QueryField label="无本地查平台">
            <ElRadioGroup v-model="queryParams.queryPlatformIfMiss" @change="handleFilterChange">
              <ElRadio :value="true">是</ElRadio>
              <ElRadio :value="false">否</ElRadio>
            </ElRadioGroup>
          </L2QueryField>
        </L2QueryBar>
      </template>

      <template #toolbar>
        <div class="national-catalog-toolbar">
          <ElAlert :title="CATALOG_1312_SCOPE_HINT" type="info" :closable="false" show-icon />
          <div class="national-catalog-toolbar-actions">
            <ElButton type="primary" :loading="refreshLoading" @click="handleRefreshFromPlatform">
              平台刷新(1312)
            </ElButton>
            <ElButton plain :loading="signInLoading" @click="handleSignIn">医保签到</ElButton>
            <ElButton plain :loading="cursorLoading" @click="handleShowDownloadCursors">下载游标</ElButton>
            <ElButton plain @click="handleGoCatalogDownload">目录文件下载</ElButton>
            <ElButton plain @click="handleGoCatalogNotice">医保文件</ElButton>
            <ElButton plain @click="handleGoPlatformDict">平台字典(1901)</ElButton>
            <ElButton plain @click="handleGoMappingWorkbench">对码工作台</ElButton>
          </div>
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
        <ElTableColumn label="目录类型" width="120" align="center">
          <template #default="{ row }">{{ formatCatalogListType(row.listType) }}</template>
        </ElTableColumn>
        <ElTableColumn label="医保编码" min-width="140" align="center" show-overflow-tooltip>
          <template #default="{ row }">{{ cellText(row.hilistCode) }}</template>
        </ElTableColumn>
        <ElTableColumn label="医保名称" min-width="200" align="center" show-overflow-tooltip>
          <template #default="{ row }">{{ cellText(row.hilistName) }}</template>
        </ElTableColumn>
        <ElTableColumn label="收费等级" width="90" align="center">
          <template #default="{ row }">{{ formatChrgitmLv(row.chrgitmLv) }}</template>
        </ElTableColumn>
        <ElTableColumn label="局文可选" width="100" align="center">
          <template #default="{ row }">
            <ElTag v-if="row.isSelectable !== false" type="success" effect="light">可选</ElTag>
            <ElTag v-else type="danger" effect="light" :title="row.unselectableReason">
              {{ row.unselectableReason || '不可选' }}
            </ElTag>
          </template>
        </ElTableColumn>
        <ElTableColumn label="限价上限" width="90" align="center">
          <template #default="{ row }">{{ cellText(row.priceUplmtAmt) }}</template>
        </ElTableColumn>
        <ElTableColumn label="剂型" width="88" align="center" show-overflow-tooltip>
          <template #default="{ row }">{{ cellText(row.dosform) }}</template>
        </ElTableColumn>
        <ElTableColumn label="批准文号" width="140" align="center" show-overflow-tooltip>
          <template #default="{ row }">{{ cellText(row.aprvno) }}</template>
        </ElTableColumn>
        <ElTableColumn label="生产企业" min-width="140" align="center" show-overflow-tooltip>
          <template #default="{ row }">{{ cellText(row.prodentpName) }}</template>
        </ElTableColumn>
        <ElTableColumn label="规格" width="100" align="center" show-overflow-tooltip>
          <template #default="{ row }">{{ cellText(row.spec) }}</template>
        </ElTableColumn>
        <ElTableColumn label="限制使用" width="90" align="center">
          <template #default="{ row }">{{ formatLmtUsedFlag(row.lmtUsedFlag) }}</template>
        </ElTableColumn>
        <ElTableColumn label="有效标志" width="90" align="center">
          <template #default="{ row }">
            <ElTag :type="valiFlagTagType(row.valiFlag)" effect="light">
              {{ formatValiFlag(row.valiFlag) }}
            </ElTag>
          </template>
        </ElTableColumn>
        <ElTableColumn label="开始日期" width="110" align="center">
          <template #default="{ row }">{{ cellText(row.begndate) }}</template>
        </ElTableColumn>
        <ElTableColumn label="结束日期" width="110" align="center">
          <template #default="{ row }">{{ cellText(row.enddate) }}</template>
        </ElTableColumn>
        <ElTableColumn label="拼音" width="100" align="center" show-overflow-tooltip>
          <template #default="{ row }">{{ cellText(row.pinyin) }}</template>
        </ElTableColumn>
        <ElTableColumn label="更新时间" width="110" align="center">
          <template #default="{ row }">{{ cellText(row.updtTime) }}</template>
        </ElTableColumn>
        <ElTableColumn label="来源接口" width="90" align="center">
          <template #default="{ row }">{{ cellText(row.sourceInfno) }}</template>
        </ElTableColumn>
      </ElTable>
    </L2ListShell>

    <AppDialog v-model="cursorDialogVisible" title="目录下载游标" width="720px">
      <ElTable
        v-loading="cursorLoading"
        :data="downloadCursors"
        border
        stripe
        empty-text="暂无下载游标记录"
        max-height="400"
      >
        <ElTableColumn prop="infno" label="接口号" width="90" align="center" />
        <ElTableColumn prop="localVer" label="本地版本" min-width="120" show-overflow-tooltip />
        <ElTableColumn
          prop="lastFileQuryNo"
          label="末次文件查询号"
          min-width="140"
          show-overflow-tooltip
        />
        <ElTableColumn
          prop="lastFilename"
          label="末次文件名"
          min-width="160"
          show-overflow-tooltip
        />
        <ElTableColumn prop="lastSuccessAt" label="末次成功时间" width="170" align="center" />
      </ElTable>
      <template #footer>
        <ElButton @click="cursorDialogVisible = false">关闭</ElButton>
      </template>
    </AppDialog>
  </Page>
</template>

<style scoped>
.national-catalog-toolbar {
  display: flex;
  flex-direction: column;
  gap: 8px;
  width: 100%;
}

.national-catalog-toolbar-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}
</style>
