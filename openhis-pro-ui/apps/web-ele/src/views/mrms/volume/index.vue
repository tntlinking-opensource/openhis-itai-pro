<script setup lang="ts">
import type { VolumeItemDto } from '#/api/mrms/types';

import { computed, onMounted, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';

import { Page } from '@zxplat/common-ui';
import { formatDateTime } from '@zxplat/utils';

import { ElButton, ElEmpty, ElTable, ElTableColumn, ElTag } from 'element-plus';

import { getVolumeCatalogApi } from '#/api/mrms';
import { useRequest } from '#/hooks/use-request';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';

defineOptions({ name: 'MrmsCaseRecordVolume' });

const route = useRoute();
const router = useRouter();

const caseRecordId = computed(() =>
  preserveApiIdForRequest(String(route.params.caseRecordId ?? '')),
);
const medcasno = ref('');
const catalogRows = ref<VolumeItemDto[]>([]);

const { run: runCatalog, loading: catalogLoading } = useRequest(getVolumeCatalogApi, {
  manual: true,
  onSuccess: (data) => {
    medcasno.value = data.medcasno ?? '';
    const rows: VolumeItemDto[] = [];
    if (data.homepageItem) {
      rows.push(data.homepageItem);
    }
    if (data.documents?.length) {
      rows.push(...data.documents);
    }
    catalogRows.value = rows;
  },
});

function fmtTime(v?: string): string {
  if (!v) {
    return '';
  }
  return formatDateTime(v);
}

function itemTypeLabel(row: VolumeItemDto): string {
  if (row.itemType === 'homepage') {
    return '病案首页';
  }
  return row.documentTypeName || row.documentTypeCode || 'EMR 文书';
}

function loadCatalog() {
  const id = caseRecordId.value;
  if (!id) {
    return;
  }
  runCatalog({ caseRecordId: id });
}

function goBack() {
  router.back();
}

onMounted(() => {
  loadCatalog();
});
</script>

<template>
  <Page auto-content-height>
    <div class="mb-4 flex flex-wrap items-center gap-3">
      <ElButton @click="goBack">返回</ElButton>
      <span v-if="medcasno" class="text-base font-medium">病案号：{{ medcasno }}</span>
    </div>

    <ElTable v-loading="catalogLoading" :data="catalogRows" border row-key="refId">
      <ElTableColumn label="类型" width="120">
        <template #default="{ row }">{{ itemTypeLabel(row) }}</template>
      </ElTableColumn>
      <ElTableColumn prop="title" label="标题" min-width="200" show-overflow-tooltip />
      <ElTableColumn prop="documentTypeCode" label="文书编码" width="140" show-overflow-tooltip />
      <ElTableColumn label="创建时间" width="168">
        <template #default="{ row }">{{ fmtTime(row.createdAt) }}</template>
      </ElTableColumn>
      <ElTableColumn label="可打印" width="80" align="center">
        <template #default="{ row }">
          <ElTag :type="row.printable ? 'success' : 'info'" effect="plain">
            {{ row.printable ? '是' : '否' }}
          </ElTag>
        </template>
      </ElTableColumn>
    </ElTable>

    <ElEmpty
      v-if="!catalogLoading && catalogRows.length === 0"
      description="暂无卷宗目录（需质控中或已归档）"
    />
  </Page>
</template>
