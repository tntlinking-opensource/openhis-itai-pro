<!--
  首页工作量统计入口：点击打开全屏弹窗报表（医生 / 护士 / 医技）。
  卡片须包在 workbench-stats-chunk 内（display:contents）；弹窗单独挂载，避免占栅格列。
-->
<script setup lang="ts">
import { ref } from 'vue';

import { ElButton } from 'element-plus';

import AppDialog from '#/components/app-dialog.vue';
import MedicalTechWorkloadPanel from '#/views/report/medical-tech-workload/medical-tech-workload-panel.vue';
import NurseWorkloadPanel from '#/views/report/nurse-workload/nurse-workload-panel.vue';
import PractitionerWorkloadPanel from '#/views/report/practitioner-workload/practitioner-workload-panel.vue';

import WorkbenchStatCard from './workbench-stat-card.vue';

defineOptions({ name: 'WorkbenchWorkloadReportSection' });

const practitionerDialogVisible = ref(false);
const nurseDialogVisible = ref(false);
const medicalTechDialogVisible = ref(false);

/** 打开科室/医生工作量弹窗。 */
function openPractitionerDialog() {
  practitionerDialogVisible.value = true;
}

/** 打开护士工作量弹窗。 */
function openNurseDialog() {
  nurseDialogVisible.value = true;
}

/** 打开医技工作量弹窗。 */
function openMedicalTechDialog() {
  medicalTechDialogVisible.value = true;
}

/** 关闭科室/医生工作量弹窗。 */
function closePractitionerDialog() {
  practitionerDialogVisible.value = false;
}

/** 关闭护士工作量弹窗。 */
function closeNurseDialog() {
  nurseDialogVisible.value = false;
}

/** 关闭医技工作量弹窗。 */
function closeMedicalTechDialog() {
  medicalTechDialogVisible.value = false;
}
</script>

<template>
  <div class="workbench-stats-chunk">
    <WorkbenchStatCard
      title="科室医生工作量"
      hint="门诊/住院 · 汇总与明细"
      icon="lucide:bar-chart-3"
      icon-gradient="linear-gradient(135deg, var(--el-color-primary-light-8) 0%, var(--el-color-primary-light-7) 100%)"
      icon-color="var(--el-color-primary)"
      card-tint="color-mix(in srgb, var(--el-color-primary) 12%, #fff)"
      accent-color="var(--el-color-primary)"
      @click="openPractitionerDialog"
    />
    <WorkbenchStatCard
      title="护士工作量"
      hint="诊疗执行 · 耗材使用"
      icon="lucide:clipboard-list"
      icon-gradient="linear-gradient(135deg, var(--el-color-success-light-8) 0%, var(--el-color-success-light-7) 100%)"
      icon-color="var(--el-color-success)"
      card-tint="color-mix(in srgb, var(--el-color-success) 12%, #fff)"
      accent-color="var(--el-color-success)"
      @click="openNurseDialog"
    />
    <WorkbenchStatCard
      title="医技工作量"
      hint="检验检查 · 耗材使用"
      icon="lucide:scan-line"
      icon-gradient="linear-gradient(135deg, var(--el-color-warning-light-8) 0%, var(--el-color-warning-light-7) 100%)"
      icon-color="var(--el-color-warning)"
      card-tint="color-mix(in srgb, var(--el-color-warning) 12%, #fff)"
      accent-color="var(--el-color-warning)"
      @click="openMedicalTechDialog"
    />
  </div>

  <!-- 弹窗单独挂载，避免占用顶部统计卡栅格列 -->
  <div class="workbench-stats-dialogs">
    <AppDialog
      v-model="practitionerDialogVisible"
      title="科室医生工作量统计"
      width="80vw"
      top="10vh"
      destroy-on-close
      class="workbench-workload-report__dialog"
    >
      <PractitionerWorkloadPanel embedded />

      <template #footer>
        <div class="workbench-workload-report__footer">
          <ElButton @click="closePractitionerDialog">关闭</ElButton>
        </div>
      </template>
    </AppDialog>

    <AppDialog
      v-model="nurseDialogVisible"
      title="护士工作量统计"
      width="80vw"
      top="10vh"
      destroy-on-close
      class="workbench-workload-report__dialog"
    >
      <NurseWorkloadPanel embedded />

      <template #footer>
        <div class="workbench-workload-report__footer">
          <ElButton @click="closeNurseDialog">关闭</ElButton>
        </div>
      </template>
    </AppDialog>

    <AppDialog
      v-model="medicalTechDialogVisible"
      title="医技工作量统计"
      width="80vw"
      top="10vh"
      destroy-on-close
      class="workbench-workload-report__dialog"
    >
      <MedicalTechWorkloadPanel embedded />

      <template #footer>
        <div class="workbench-workload-report__footer">
          <ElButton @click="closeMedicalTechDialog">关闭</ElButton>
        </div>
      </template>
    </AppDialog>
  </div>
</template>

<style>
.workbench-workload-report__dialog.el-dialog {
  display: flex;
  width: 80vw !important;
  max-width: 80vw;
  height: 80vh;
  margin-top: 10vh !important;
  flex-direction: column;
  overflow: hidden;
  border-radius: 14px;
  background: #f0f4f8;
}

.workbench-workload-report__dialog .el-dialog__header {
  padding: 18px 24px 14px;
  margin-right: 0;
  background: transparent;
  border-bottom: none;
}

.workbench-workload-report__dialog .el-dialog__title {
  font-size: 18px;
  font-weight: 600;
  line-height: 1.4;
  color: var(--el-text-color-primary);
}

.workbench-workload-report__dialog .el-dialog__headerbtn {
  top: 18px;
  right: 20px;
  width: 32px;
  height: 32px;
}

.workbench-workload-report__dialog .el-dialog__body {
  display: flex;
  min-height: 0;
  flex: 1;
  flex-direction: column;
  padding: 0 24px 24px;
  overflow: hidden;
  background: transparent;
}

.workbench-workload-report__dialog .el-dialog__footer {
  flex-shrink: 0;
  padding: 0 24px 20px;
  background: transparent;
  border-top: none;
}

.workbench-workload-report__footer {
  display: flex;
  width: 100%;
  justify-content: flex-end;
}
</style>
