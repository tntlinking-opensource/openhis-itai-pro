<script setup lang="ts">
import type { ServiceApplyKind } from './service-apply.types';

import type { ServiceApplyPrintMeta } from '#/utils/print/print-service-apply';

import type { ServiceApplyPatientSummary } from './service-apply.types';

import { computed, ref, watch } from 'vue';

import { ElButton, ElCheckbox, ElEmpty, ElTag } from 'element-plus';

import { useEnsureClinicalReception } from '#/components/doctor-station';

import ServiceApplyDialog from './service-apply-dialog.vue';
import ServiceApplyFormDocument from './service-apply-form-document.vue';
import AdviceDraftBindDialog from '../advice/components/advice-draft-bind-dialog.vue';
import { useServiceApplyTab } from './composables/use-service-apply-tab';
import type { ServiceApplyDocumentGroup } from './service-apply-doc-groups';
import { inferServiceApplyKindFromAdviceRow } from './service-apply-doc-groups';
import DetailAuditRemindDialog from '#/chs/components/detail-audit-remind-dialog.vue';
import type { DetailAuditRemindDialogExpose } from '#/chs/composables/use-detail-audit-gate';

defineOptions({ name: 'ServiceApplyWorkspace' });

const props = withDefaults(
  defineProps<{
    encounterId?: string;
    patientId?: string;
    serviceApplyPatient?: ServiceApplyPatientSummary;
    serviceApplyPrintMeta?: ServiceApplyPrintMeta;
  }>(),
  { encounterId: '', patientId: '' },
);

const emit = defineEmits<{
  'open-apply': [kind: ServiceApplyKind];
}>();

const { ensureBeforeChargeProducingWrite } = useEnsureClinicalReception();

const detailAuditDialogRef = ref<DetailAuditRemindDialogExpose | null>(null);

const {
  documentGroups,
  getAdviceChargeStatusTagType,
  getAdviceStatusTagClass,
  getAdviceStatusTagType,
  handleCopy,
  handleDelete,
  handlePrint,
  handleSign,
  handleWithdraw,
  isBloodCollectionFeeSelected,
  isDocumentGroupSelected,
  mutationLoading,
  printLoading,
  reload,
  standaloneBloodCollectionFees,
  tableLoading,
  toggleBloodCollectionFeeSelection,
  toggleDocumentGroupSelection,
} = useServiceApplyTab(props, { detailAuditDialogRef });

/** 页签是否完全无内容（无单据且无单独采血费） */
const workspaceIsEmpty = computed(
  () => documentGroups.value.length === 0 && standaloneBloodCollectionFees.value.length === 0,
);

const editDialogVisible = ref(false);
const editTargetGroup = ref<ServiceApplyDocumentGroup | null>(null);
const editApplyKind = ref<ServiceApplyKind>('lab');

/** 打开检验/检查/治疗申请弹窗 */
function handleOpenApply(kind: ServiceApplyKind) {
  emit('open-apply', kind);
}

/** 打开修改申请单弹窗（仅草稿；已签发须先撤回。打开前自动接诊） */
async function handleEditDocument(group: ServiceApplyDocumentGroup) {
  const receptionOk = await ensureBeforeChargeProducingWrite();
  if (!receptionOk) return;
  const head = group.lines[0];
  const kind = head ? (inferServiceApplyKindFromAdviceRow(head) ?? 'lab') : 'lab';
  editApplyKind.value = kind;
  // 先写入回显组，再打开，避免 watch 打开瞬间拿不到 editDocumentGroup
  editTargetGroup.value = group;
  editDialogVisible.value = true;
}

/** 编辑弹窗关闭后清空目标，避免下次打开残留回显 */
watch(editDialogVisible, (open) => {
  if (!open) {
    editTargetGroup.value = null;
  }
});

/** 编辑暂存成功后刷新列表 */
async function handleEditSaved() {
  await reload();
}

/** 编辑签发成功后关闭弹窗并刷新列表 */
async function handleEditSigned() {
  editDialogVisible.value = false;
  await reload();
}

defineExpose({ reload });
</script>

<template>
  <div class="service-apply-workspace flex h-full min-h-0 flex-col">
    <div class="workspace-toolbar">
      <div class="toolbar-actions">
        <ElButton @click="handleOpenApply('lab')">检验申请</ElButton>
        <ElButton @click="handleOpenApply('exam')">检查申请</ElButton>
        <ElButton @click="handleOpenApply('treatment')">治疗申请</ElButton>
        <span class="toolbar-divider" />
        <ElButton type="primary" :loading="mutationLoading" @click="handleSign">签发</ElButton>
        <ElButton type="warning" plain :loading="mutationLoading" @click="handleWithdraw">
          撤回
        </ElButton>
        <ElButton type="danger" plain :loading="mutationLoading" @click="handleDelete">
          删除
        </ElButton>
        <ElButton type="success" plain :loading="mutationLoading" @click="handleCopy">
          复制
        </ElButton>
        <ElButton plain :loading="printLoading" @click="handlePrint">打印申请单</ElButton>
      </div>
    </div>

    <div v-loading="tableLoading" class="workspace-body min-h-0 flex-1 overflow-y-auto">
      <ElEmpty
        v-if="!tableLoading && workspaceIsEmpty"
        description="暂无检验/检查/治疗申请单"
        class="workspace-empty"
      />
      <template v-else>
        <div
          v-if="documentGroups.length > 0 || standaloneBloodCollectionFees.length > 0"
          class="doc-grid"
        >
          <ServiceApplyFormDocument
            v-for="group in documentGroups"
            :key="group.applyFormNo"
            :group="group"
            :selected="isDocumentGroupSelected(group)"
            :get-status-tag-type="getAdviceStatusTagType"
            :get-status-tag-class="getAdviceStatusTagClass"
            :get-charge-status-tag-type="getAdviceChargeStatusTagType"
            @toggle-select="toggleDocumentGroupSelection(group)"
            @edit="handleEditDocument(group)"
          />
          <!-- 采血费进同一网格，宽度与申请单卡片对齐 -->
          <section
            v-if="standaloneBloodCollectionFees.length > 0"
            class="blood-fee-standalone"
            aria-label="采血费"
          >
            <div class="blood-fee-standalone__title">采血费</div>
            <div
              v-for="feeRow in standaloneBloodCollectionFees"
              :key="feeRow.key"
              class="blood-fee-standalone__row"
              :class="{ 'is-selected': isBloodCollectionFeeSelected(feeRow) }"
              @click="toggleBloodCollectionFeeSelection(feeRow)"
            >
              <ElCheckbox
                :model-value="isBloodCollectionFeeSelected(feeRow)"
                @click.stop
                @change="toggleBloodCollectionFeeSelection(feeRow)"
              />
              <span class="blood-fee-standalone__name">{{ feeRow.content || '采血费' }}</span>
              <ElTag
                :type="getAdviceStatusTagType(feeRow)"
                :class="getAdviceStatusTagClass(feeRow)"
                size="small"
                effect="plain"
              >
                {{ feeRow.status || '—' }}
              </ElTag>
              <ElTag :type="getAdviceChargeStatusTagType(feeRow)" size="small" effect="light">
                {{ feeRow.chargeStatus || '—' }}
              </ElTag>
              <strong class="blood-fee-standalone__amount">{{ feeRow.lineTotalAmount }}</strong>
            </div>
          </section>
        </div>
      </template>
    </div>

    <ServiceApplyDialog
      v-model="editDialogVisible"
      shell="dialog"
      :apply-kind="editApplyKind"
      :edit-document-group="editTargetGroup"
      :encounter-id="encounterId"
      :patient-id="patientId"
      :patient="serviceApplyPatient"
      :print-meta="serviceApplyPrintMeta"
      @saved="handleEditSaved"
      @signed="handleEditSigned"
    />

    <DetailAuditRemindDialog ref="detailAuditDialogRef" warn-type="1" />

    <AdviceDraftBindDialog />
  </div>
</template>

<style scoped>
.service-apply-workspace {
  --ds-line: #b0b5bf;
  background: var(--el-bg-color);
}

.workspace-toolbar {
  flex-shrink: 0;
  padding: 10px 12px;
  background: var(--el-bg-color);
  border-bottom: 1px solid var(--ds-line);
}

.workspace-toolbar :deep(.el-button:not(.el-button--primary):not(.el-button--danger):not(.el-button--success):not(.el-button--warning)) {
  border-color: var(--ds-line);
}

.toolbar-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
}

.toolbar-divider {
  width: 1px;
  height: 20px;
  margin: 0 2px;
  background: var(--el-border-color);
}

.workspace-body {
  padding: 16px;
  background: var(--el-fill-color-blank);
}

.doc-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(min(100%, 640px), 1fr));
  gap: 16px;
  align-items: stretch;
  max-width: 1480px;
  margin: 0 auto;
}

.workspace-empty {
  padding: 48px 0;
}

.blood-fee-standalone {
  align-self: start;
  padding: 10px 14px 8px;
  background: var(--el-bg-color);
  border: 1px solid var(--ds-line);
  border-radius: 8px;
  box-shadow:
    0 1px 2px rgb(15 23 42 / 4%),
    0 8px 24px rgb(15 23 42 / 4%);
}

.blood-fee-standalone__title {
  margin-bottom: 6px;
  font-size: 14px;
  font-weight: 600;
  line-height: 1.3;
  color: var(--el-text-color-primary);
}

.blood-fee-standalone__row {
  display: grid;
  grid-template-columns: 18px minmax(0, 1fr) auto auto 72px;
  gap: 8px;
  align-items: center;
  min-height: 30px;
  padding: 4px 2px;
  font-size: 13px;
  line-height: 1.3;
  cursor: pointer;
  border-radius: 4px;
}

.blood-fee-standalone__row + .blood-fee-standalone__row {
  border-top: 1px solid var(--el-border-color-extra-light);
}

.blood-fee-standalone__row.is-selected {
  background: var(--el-color-primary-light-9);
}

.blood-fee-standalone__name {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: var(--el-text-color-primary);
}

.blood-fee-standalone__amount {
  font-weight: 600;
  color: var(--el-text-color-primary);
  text-align: right;
  white-space: nowrap;
}

.blood-fee-standalone__row :deep(.el-checkbox) {
  height: auto;
  margin-right: 0;
}

.blood-fee-standalone__row :deep(.el-tag) {
  height: 20px;
  padding: 0 6px;
  line-height: 18px;
}
</style>
