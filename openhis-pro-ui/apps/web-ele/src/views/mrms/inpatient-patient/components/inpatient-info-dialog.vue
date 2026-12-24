<script setup lang="ts">
/**
 * 住院患者 · 住院信息弹窗：只读展示护士站患者信息卡上半部分。
 */
import type { HomepageListRow } from '../../homepage/homepage-list.types';
import type { PatientDetailDto } from '#/api/inpatient/nurse-station/inpatient-nurse-station.types';

import { ref, watch } from 'vue';

import { ElEmpty, ElMessage } from 'element-plus';

import { httpGetPatientDetail } from '#/api/inpatient/nurse-station/inpatient-nurse-station.http';
import AppDialog from '#/components/app-dialog.vue';
import { useRequest } from '#/hooks/use-request';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';
import PatientInfoCard from '#/views/inpatient/nurse-station/components/patient-info-card.vue';

defineOptions({ name: 'MrmsInpatientInfoDialog' });

const visible = defineModel<boolean>({ required: true });

const props = defineProps<{
  /** 当前列表行；关闭后由父级清空 */
  row: HomepageListRow | null;
}>();

const detail = ref<PatientDetailDto | null>(null);
const detailRequest = useRequest(httpGetPatientDetail, { manual: true });

/** 打开时按就诊主键拉护士站同源详情 */
async function loadDetail() {
  const encounterId = preserveApiIdForRequest(props.row?.encounterId);
  if (!encounterId) {
    detail.value = null;
    ElMessage.warning('缺少就诊主键，无法查看住院信息');
    return;
  }
  detail.value = null;
  try {
    const res = await detailRequest.run({ encounterId });
    const row = res.detail;
    if (!row) {
      ElMessage.warning('未获取到患者详情');
      return;
    }
    detail.value = row;
  } catch {
    // useRequest / 拦截器已提示；保留空态
  }
}

watch(visible, (open) => {
  if (open) {
    void loadDetail();
  } else {
    detail.value = null;
  }
});
</script>

<template>
  <AppDialog
    v-model="visible"
    title="住院信息"
    width="920px"
    destroy-on-close
    :close-on-click-modal="true"
    class="inpatient-info-dialog"
  >
    <div v-loading="detailRequest.loading.value" class="inpatient-info-dialog__body">
      <PatientInfoCard v-if="detail" :detail="detail" />
      <ElEmpty
        v-else-if="!detailRequest.loading.value"
        description="暂无患者住院信息"
        :image-size="72"
      />
    </div>
  </AppDialog>
</template>

<style scoped>
.inpatient-info-dialog__body {
  min-height: 120px;
}
.inpatient-info-dialog__body :deep(.patient-info-card) {
  margin-bottom: 0;
}
:deep(.inpatient-info-dialog .el-dialog__body) {
  padding-top: 8px;
  padding-bottom: 16px;
}
</style>
