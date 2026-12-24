<script setup lang="ts">
import type { HomepageFormModel } from '../homepage-form.types';

import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue';

import { Download, Printer, View } from '@element-plus/icons-vue';
import { ElButton, ElForm, ElTag } from 'element-plus';

import SectionTitle from '#/components/layouts/section-title.vue';

import {
  CASE_RECORD_STATUS_LABEL,
  CASE_RECORD_STATUS_TAG,
  HOMEPAGE_ANCHOR_SECTIONS,
} from '../../mrms.constants';
import HomepageBldGrid from './homepage-bld-grid.vue';
import HomepageDiagnosisSection from './homepage-diagnosis-section.vue';
import HomepageFeeForm from './homepage-fee-form.vue';
import HomepageIcuGrid from './homepage-icu-grid.vue';
import HomepagePatientForm from './homepage-patient-form.vue';
import HomepageProcedureGrid from './homepage-procedure-grid.vue';

defineOptions({ name: 'HomepageEditPanel' });

interface Props {
  formModel: HomepageFormModel;
  statusCode?: string;
  medcasno?: string;
  returnReason?: string;
  readonly?: boolean;
  canSave?: boolean;
  canImport?: boolean;
  canSubmit?: boolean;
  canReceive?: boolean;
  canReturn?: boolean;
  saving?: boolean;
  printing?: boolean;
  /** 中医信息段：由 loadPage 医院 medins_type 判定 */
  tcmInfoEnabled?: boolean;
}

const props = withDefaults(defineProps<Props>(), {
  statusCode: 'DRAFT',
  medcasno: '',
  returnReason: '',
  readonly: false,
  canSave: true,
  canImport: true,
  canSubmit: true,
  canReceive: false,
  canReturn: false,
  saving: false,
  printing: false,
  tcmInfoEnabled: false,
});

const emit = defineEmits<{
  back: [];
  dirty: [];
  /** 保存章：空/all=顶栏全校；各章「保存本章」传对应 section */
  save: [section?: string];
  submit: [];
  receive: [];
  return: [];
  'import-all': [];
  'import-section': [section: string];
  print: [payload: { preview: boolean }];
  'export-pdf': [];
}>();

const scrollRef = ref<HTMLElement | null>(null);
/** 左侧锚点当前章；默认住院信息 */
const activeSectionId = ref(HOMEPAGE_ANCHOR_SECTIONS[0]?.id ?? 'sec-inpatient');
/** 点击锚点滚动中，避免 scroll 监听抢选中态 */
let anchorScrolling = false;

const statusText = computed(
  () => CASE_RECORD_STATUS_LABEL[props.statusCode ?? ''] ?? props.statusCode ?? '',
);
const statusTag = computed(() => CASE_RECORD_STATUS_TAG[props.statusCode ?? ''] ?? 'info');

const displayMedcasno = computed(() => props.formModel.medcasno || props.medcasno || '—');

/** 标脏 */
function markDirty() {
  emit('dirty');
}

/** 章节相对滚动容器的顶部偏移 */
function sectionOffsetTop(sectionEl: HTMLElement, root: HTMLElement): number {
  return (
    sectionEl.getBoundingClientRect().top -
    root.getBoundingClientRect().top +
    root.scrollTop
  );
}

/** 滚动到章节（末章依赖底部留白才能顶到视口） */
async function scrollToSection(id: string) {
  await nextTick();
  const root = scrollRef.value;
  if (!root) {
    return;
  }
  const el = root.querySelector(`#${id}`);
  if (!(el instanceof HTMLElement)) {
    return;
  }
  activeSectionId.value = id;
  anchorScrolling = true;
  const desired = Math.max(0, sectionOffsetTop(el, root) - 8);
  const maxTop = Math.max(0, root.scrollHeight - root.clientHeight);
  root.scrollTo({ top: Math.min(desired, maxTop), behavior: 'smooth' });
  window.setTimeout(() => {
    anchorScrolling = false;
    // 末章往往到不了视口顶：点击后保持选中
    activeSectionId.value = id;
  }, 420);
}

/** 根据滚动位置同步左侧选中 */
function syncActiveFromScroll() {
  if (anchorScrolling) {
    return;
  }
  const root = scrollRef.value;
  if (!root) {
    return;
  }
  const sections = HOMEPAGE_ANCHOR_SECTIONS;
  if (sections.length === 0) {
    return;
  }
  // 滚到底：强制末章（病案附页）
  if (root.scrollTop + root.clientHeight >= root.scrollHeight - 8) {
    activeSectionId.value = sections[sections.length - 1]!.id;
    return;
  }
  const marker = root.scrollTop + 28;
  let current = sections[0]!.id;
  for (const sec of sections) {
    const el = root.querySelector(`#${sec.id}`);
    if (!(el instanceof HTMLElement)) {
      continue;
    }
    if (sectionOffsetTop(el, root) <= marker) {
      current = sec.id;
    }
  }
  activeSectionId.value = current;
}

onMounted(async () => {
  await nextTick();
  const root = scrollRef.value;
  if (!root) {
    return;
  }
  root.addEventListener('scroll', syncActiveFromScroll, { passive: true });
  syncActiveFromScroll();
});

onBeforeUnmount(() => {
  scrollRef.value?.removeEventListener('scroll', syncActiveFromScroll);
});
</script>

<template>
  <div class="hp-edit">
    <div class="hp-edit__header">
      <div class="hp-edit__meta">
        <ElButton link type="primary" @click="emit('back')">← 关闭</ElButton>
        <span class="hp-edit__title">病案首页</span>
        <span class="hp-edit__no">病案号 {{ displayMedcasno }}</span>
        <span class="hp-edit__name">{{ formModel.psnName || '—' }}</span>
        <ElTag effect="light" :type="statusTag">{{ statusText }}</ElTag>
        <span v-if="returnReason" class="hp-edit__return">退回原因：{{ returnReason }}</span>
      </div>
      <div class="hp-edit__actions">
        <!-- 模板由医院 medins_type（tcmInfoEnabled）决定，不并列中/西按钮 -->
        <ElButton
          plain
          :icon="View"
          :disabled="saving || printing"
          @click="emit('print', { preview: true })"
        >
          打印预览
        </ElButton>
        <ElButton
          plain
          :icon="Printer"
          :disabled="saving || printing"
          @click="emit('print', { preview: false })"
        >
          打印
        </ElButton>
        <ElButton
          plain
          :icon="Download"
          :disabled="saving || printing"
          @click="emit('export-pdf')"
        >
          导出PDF
        </ElButton>
        <ElButton
          v-if="canImport && !readonly"
          plain
          :disabled="saving"
          @click="emit('import-all')"
        >
          全部导入
        </ElButton>
        <ElButton
          v-if="canSave && !readonly"
          type="primary"
          :loading="saving"
          @click="emit('save', 'all')"
        >
          保存
        </ElButton>
        <ElButton
          v-if="canSubmit && !readonly"
          type="primary"
          plain
          :disabled="saving"
          @click="emit('submit')"
        >
          {{ statusCode === 'DRAFT' ? '提交归档' : '重新提交归档' }}
        </ElButton>
        <ElButton
          v-if="canReceive"
          type="success"
          plain
          :disabled="saving"
          @click="emit('receive')"
        >
          接收
        </ElButton>
        <ElButton v-if="canReturn" type="warning" plain :disabled="saving" @click="emit('return')">
          退回
        </ElButton>
      </div>
    </div>

    <div class="hp-edit__body">
      <aside class="hp-edit__anchor">
        <nav class="hp-edit__anchor-nav">
          <button
            v-for="sec in HOMEPAGE_ANCHOR_SECTIONS"
            :key="sec.id"
            type="button"
            class="hp-edit__anchor-item"
            :class="{ 'is-active': activeSectionId === sec.id }"
            @click="scrollToSection(sec.id)"
          >
            {{ sec.label }}
          </button>
        </nav>
      </aside>

      <div id="hp-homepage-edit-scroll" ref="scrollRef" class="hp-edit__scroll">
        <ElForm :model="formModel" label-width="88px" label-position="right" class="hp-edit__form">
          <section id="sec-inpatient" class="hp-edit__section">
            <div class="hp-edit__section-head">
              <div class="hp-edit__section-title-wrap">
                <SectionTitle title="住院信息" />
                <span class="hp-edit__section-hint"
                  >保存须补全身份/入出院/医师及国籍职业婚姻护理等，勿拖到上传才缺项</span
                >
              </div>
              <div class="hp-edit__section-actions">
                <ElButton
                  v-if="canImport && !readonly"
                  link
                  type="primary"
                  :disabled="saving"
                  @click="emit('import-section', 'inpatient')"
                >
                  导入本章
                </ElButton>
                <ElButton
                  v-if="canSave && !readonly"
                  link
                  type="primary"
                  :loading="saving"
                  @click="emit('save', 'inpatient')"
                >
                  保存本章
                </ElButton>
              </div>
            </div>
            <HomepagePatientForm
              part="inpatient"
              :model-value="formModel"
              :readonly="readonly"
              :tcm-info-enabled="tcmInfoEnabled"
              @dirty="markDirty"
            />
          </section>

          <section id="sec-diagnosis" class="hp-edit__section">
            <div class="hp-edit__section-head">
              <div class="hp-edit__section-title-wrap">
                <SectionTitle title="诊断记录" />
                <span class="hp-edit__section-hint"
                  >保存须补全诊断必填；病理编码非必填；损伤有内容则编码名称成对</span
                >
              </div>
              <div class="hp-edit__section-actions">
                <ElButton
                  v-if="canImport && !readonly"
                  link
                  type="primary"
                  :disabled="saving"
                  @click="emit('import-section', 'diagnosis')"
                >
                  导入本章
                </ElButton>
                <ElButton
                  v-if="canSave && !readonly"
                  link
                  type="primary"
                  :loading="saving"
                  @click="emit('save', 'diagnosis')"
                >
                  保存本章
                </ElButton>
              </div>
            </div>
            <div class="hp-edit__panel">
              <HomepageDiagnosisSection
                :model-value="formModel"
                :readonly="readonly"
                :tcm-info-enabled="tcmInfoEnabled"
                @dirty="markDirty"
              />
            </div>
          </section>

          <section id="sec-fee" class="hp-edit__section">
            <div class="hp-edit__section-head">
              <SectionTitle title="费用结算" />
              <!-- 费用只读快照：仅「重新统计」落库，无「保存本章」 -->
              <div v-if="canImport && !readonly" class="hp-edit__section-actions">
                <ElButton
                  link
                  type="primary"
                  :disabled="saving"
                  @click="emit('import-section', 'fee')"
                >
                  重新统计
                </ElButton>
              </div>
            </div>
            <HomepageFeeForm :model-value="formModel" :readonly="true" />
          </section>

          <section id="sec-procedure" class="hp-edit__section">
            <div class="hp-edit__section-head">
              <div class="hp-edit__section-title-wrap">
                <SectionTitle title="手术/操作记录" />
                <span class="hp-edit__section-hint">有手术须指定主手术，并补全级别/愈合/麻醉</span>
              </div>
              <div class="hp-edit__section-actions">
                <ElButton
                  v-if="canImport && !readonly"
                  link
                  type="primary"
                  :disabled="saving"
                  @click="emit('import-section', 'procedure')"
                >
                  导入本章
                </ElButton>
                <ElButton
                  v-if="canSave && !readonly"
                  link
                  type="primary"
                  :loading="saving"
                  @click="emit('save', 'procedure')"
                >
                  保存本章
                </ElButton>
              </div>
            </div>
            <div class="hp-edit__panel">
              <HomepageProcedureGrid
                v-model="formModel.procedures"
                :encounter-id="formModel.encounterId"
                :readonly="readonly"
                @dirty="markDirty"
              />
            </div>
          </section>

          <section id="sec-icu" class="hp-edit__section">
            <div class="hp-edit__section-head">
              <SectionTitle title="重症监护" />
              <div v-if="canSave && !readonly" class="hp-edit__section-actions">
                <ElButton
                  link
                  type="primary"
                  :loading="saving"
                  @click="emit('save', 'icu')"
                >
                  保存本章
                </ElButton>
              </div>
            </div>
            <div class="hp-edit__panel">
              <HomepageIcuGrid
                v-model="formModel.icus"
                :readonly="readonly"
                @dirty="markDirty"
              />
            </div>
          </section>

          <section id="sec-bld" class="hp-edit__section">
            <div class="hp-edit__section-head">
              <SectionTitle title="输血记录" />
              <div v-if="canSave && !readonly" class="hp-edit__section-actions">
                <ElButton
                  link
                  type="primary"
                  :loading="saving"
                  @click="emit('save', 'bld')"
                >
                  保存本章
                </ElButton>
              </div>
            </div>
            <div class="hp-edit__panel">
              <HomepageBldGrid
                v-model="formModel.blds"
                :readonly="readonly"
                @dirty="markDirty"
              />
            </div>
          </section>

          <section id="sec-appendix" class="hp-edit__section">
            <div class="hp-edit__section-head">
              <SectionTitle title="病案附页" />
              <div class="hp-edit__section-actions">
                <ElButton
                  v-if="canImport && !readonly"
                  link
                  type="primary"
                  :disabled="saving"
                  @click="emit('import-section', 'staff')"
                >
                  导入本章
                </ElButton>
                <ElButton
                  v-if="canSave && !readonly"
                  link
                  type="primary"
                  :loading="saving"
                  @click="emit('save', 'appendix')"
                >
                  保存本章
                </ElButton>
              </div>
            </div>
            <HomepagePatientForm
              part="appendix"
              :model-value="formModel"
              :readonly="readonly"
              @dirty="markDirty"
            />
          </section>
        </ElForm>
      </div>
    </div>
  </div>
</template>

<style scoped>
/* 病案首页：章节蓝系 / 表头灰系区分；头部只压空白不改按钮尺寸；无渐变 */
.hp-edit {
  --hp-field-border: #a8abb2;
  --hp-surface: #ffffff;
  --hp-field-bg: #ffffff;
  --hp-page-bg: #f5f6f8;
  /* 章节头 / 表头同一淡蓝 */
  --hp-section-head-bg: #eef3fb;
  --hp-section-head-border: #d7e3f4;
  --hp-table-head-bg: #eef3fb;
  --el-font-size-base: 14px;
  --el-font-size-small: 14px;
  --el-component-size: 32px;
  --el-component-size-small: 32px;
  --el-border-color: var(--hp-field-border);
  --el-border-color-light: var(--hp-field-border);
  --el-border-color-lighter: #dcdfe6;
  --el-border-color-extra-light: #ebeef5;
  --el-table-border-color: var(--hp-field-border);
  --el-input-border-color: var(--hp-field-border);
  --el-border: 1px solid var(--hp-field-border);
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 0;
  font-size: 14px;
  color: var(--el-text-color-primary);
  background: var(--hp-page-bg);
}

.hp-edit__header {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 8px;
  align-items: center;
  justify-content: space-between;
  padding: 6px 12px;
  background: var(--hp-surface);
  border-bottom: 1px solid #e4e7ed;
}

.hp-edit__meta {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 8px;
  align-items: center;
  color: var(--el-text-color-regular);
  font-size: 14px;
  line-height: 1.2;
}

.hp-edit__title {
  color: var(--el-color-primary);
  font-size: 15px;
  font-weight: 600;
}

.hp-edit__no,
.hp-edit__name {
  color: var(--el-text-color-primary);
}

.hp-edit__return {
  color: var(--el-color-danger);
  font-size: 14px;
}

.hp-edit__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  align-items: center;
}

.hp-edit__body {
  display: flex;
  flex: 1;
  min-height: 0;
}

.hp-edit__anchor {
  flex-shrink: 0;
  width: 148px;
  padding: 12px 8px;
  font-size: 15px;
  background: var(--hp-surface);
  border-right: 1px solid #e4e7ed;
}

.hp-edit__anchor-nav {
  display: flex;
  flex-direction: column;
}

.hp-edit__anchor-item {
  margin: 0;
  padding: 10px 8px 10px 12px;
  border: none;
  border-radius: 0;
  color: #303133;
  font-size: 15px;
  font-weight: 400;
  line-height: 1.4;
  text-align: left;
  white-space: nowrap;
  cursor: pointer;
  background: transparent;
}

.hp-edit__anchor-item + .hp-edit__anchor-item {
  border-top: 1px dashed #dcdfe6;
}

.hp-edit__anchor-item:hover {
  color: var(--el-color-primary);
}

.hp-edit__anchor-item.is-active {
  color: var(--el-color-primary);
  font-weight: 600;
  box-shadow: inset 3px 0 0 var(--el-color-primary);
}

.hp-edit__scroll {
  flex: 1;
  min-width: 0;
  padding: 12px 14px 28px;
  overflow: auto;
  background: var(--hp-page-bg);
}

.hp-edit__form {
  padding-bottom: 24px;
}

.hp-edit__section {
  margin-bottom: 14px;
  padding: 12px 14px;
  background: var(--hp-surface);
  border: 1px solid #e4e7ed;
  border-radius: 6px;
}

.hp-edit__section-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin: -12px -14px 12px;
  padding: 8px 14px;
  background: var(--hp-section-head-bg);
  border-bottom: 1px solid var(--hp-section-head-border);
  border-radius: 6px 6px 0 0;
}

.hp-edit__section-title-wrap {
  display: flex;
  flex: 1;
  flex-wrap: wrap;
  gap: 6px 12px;
  align-items: baseline;
  min-width: 0;
}

.hp-edit__section-hint {
  color: var(--el-color-danger);
  font-size: 12px;
  font-weight: 400;
  line-height: 1.3;
}

.hp-edit__section-actions {
  display: flex;
  flex-shrink: 0;
  flex-wrap: wrap;
  gap: 4px 12px;
  align-items: center;
}

.hp-edit__section-actions :deep(.el-button.is-link) {
  font-size: 14px;
  font-weight: 500;
}

.hp-edit__section-head :deep(.section-title) {
  color: var(--el-text-color-primary);
  font-size: 16px;
  font-weight: 600;
}

.hp-edit__section-head :deep(.section-title::before) {
  width: 3px;
  height: 16px;
  background: var(--el-color-primary);
}

.hp-edit__panel {
  padding: 0;
  background: transparent;
  border: none;
  border-radius: 0;
}

.hp-edit :deep(.el-form-item__label),
.hp-edit :deep(.el-input__inner),
.hp-edit :deep(.el-textarea__inner),
.hp-edit :deep(.el-select__placeholder),
.hp-edit :deep(.el-select__selected-item),
.hp-edit :deep(.el-radio__label),
.hp-edit :deep(.el-checkbox__label),
.hp-edit :deep(.el-table),
.hp-edit :deep(.el-table th.el-table__cell),
.hp-edit :deep(.el-table td.el-table__cell) {
  font-size: 14px;
}

.hp-edit :deep(.el-form-item__label) {
  color: #303133;
  font-weight: 500;
}

/* 填写区：白底 + 清晰边框，相对灰底更突出 */
.hp-edit :deep(.el-input__wrapper),
.hp-edit :deep(.el-textarea__inner),
.hp-edit :deep(.el-select__wrapper),
.hp-edit :deep(.el-cascader .el-input__wrapper) {
  background-color: var(--hp-field-bg) !important;
  box-shadow: 0 0 0 1px var(--hp-field-border) inset !important;
}

.hp-edit :deep(.el-input__wrapper:hover),
.hp-edit :deep(.el-select__wrapper:hover),
.hp-edit :deep(.el-cascader:not(.is-disabled) .el-input__wrapper:hover) {
  box-shadow: 0 0 0 1px var(--el-color-primary-light-5) inset !important;
}

.hp-edit :deep(.el-input__wrapper.is-focus),
.hp-edit :deep(.el-select__wrapper.is-focused),
.hp-edit :deep(.el-textarea__inner:focus) {
  box-shadow: 0 0 0 1px var(--el-color-primary) inset !important;
}

.hp-edit :deep(.el-input__inner),
.hp-edit :deep(.el-textarea__inner),
.hp-edit :deep(.el-select__selected-item) {
  color: var(--el-text-color-primary);
  font-weight: 500;
}

/* 禁用/只读：沉到底，不抢可填区 */
.hp-edit :deep(.el-input.is-disabled .el-input__wrapper),
.hp-edit :deep(.el-textarea.is-disabled .el-textarea__inner),
.hp-edit :deep(.el-select.is-disabled .el-select__wrapper),
.hp-edit :deep(.el-input-number.is-disabled .el-input__wrapper) {
  background-color: #ebeef1 !important;
  box-shadow: 0 0 0 1px #dcdfe6 inset !important;
}

.hp-edit :deep(.el-input.is-disabled .el-input__inner),
.hp-edit :deep(.el-select.is-disabled .el-select__selected-item) {
  color: var(--el-text-color-regular);
  font-weight: 400;
  -webkit-text-fill-color: var(--el-text-color-regular);
}

.hp-edit :deep(.el-table),
.hp-edit :deep(.el-table--border),
.hp-edit :deep(.el-table--group),
.hp-edit :deep(.el-table td.el-table__cell),
.hp-edit :deep(.el-table th.el-table__cell.is-leaf),
.hp-edit :deep(.el-table--border .el-table__cell),
.hp-edit :deep(.el-table--border::after),
.hp-edit :deep(.el-table--border::before),
.hp-edit :deep(.el-table__border-left-patch),
.hp-edit :deep(.el-table__inner-wrapper::before) {
  border-color: var(--hp-field-border) !important;
}

.hp-edit :deep(.el-table--border .el-table__inner-wrapper::after) {
  background-color: var(--hp-field-border) !important;
}

.hp-edit :deep(.el-table) {
  background: var(--hp-field-bg);
}

.hp-edit :deep(.el-table th.el-table__cell) {
  color: #303133;
  font-weight: 600;
  background: var(--hp-table-head-bg) !important;
}

.hp-edit :deep(.el-table td.el-table__cell) {
  background: var(--hp-field-bg);
}

.hp-edit :deep(.el-table__body tr:hover > td.el-table__cell) {
  background: #f5f7fa !important;
}

/* 序号列：加宽、不换行 */
.hp-edit :deep(.el-table .hp-col-index) {
  min-width: 72px;
  color: #303133;
  font-weight: 600;
  white-space: nowrap;
}
</style>
