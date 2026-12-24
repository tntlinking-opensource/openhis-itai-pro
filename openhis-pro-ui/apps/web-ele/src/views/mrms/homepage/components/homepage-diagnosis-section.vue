<script setup lang="ts">
/**
 * 病案首页「诊断记录」整章：吸收老 EMR 布局——
 * 顶栏门急诊诊断、入院|出院双表、底栏损伤/病理；
 * 转归与路径、诊断符合独立成块，避免挤在长输入右侧漏填。
 */
import type { OptionDto } from '#/api/inpatient/nurse-station/inpatient-nurse-station.types';
import type { DiagnosisLineDto } from '#/api/mrms/types';
import type { DiagnosisConfirmPayload } from '#/components/doctor-station/diagnosis/services/diagnosis.types';
import type { HomepageFormModel } from '../homepage-form.types';

import { computed, ref, watch } from 'vue';

import {
  ElButton,
  ElFormItem,
  ElInput,
  ElInputNumber,
  ElMessage,
  ElOption,
  ElSelect,
} from 'element-plus';

import { httpLoadAdmissionParticipantInit } from '#/api/inpatient/nurse-station/inpatient-nurse-station.http';
import { DiagnosisPickerDialog } from '#/components/doctor-station';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';

import {
  CLINIC_PATH_MANAGE_OPTIONS,
  DIAG_MATCH_OPTIONS,
  MAIN_DIAG_CURE_OPTIONS,
} from '../../mrms.constants';
import { HOMEPAGE_EMPTY_DISPLAY } from '../homepage.constants';
import { displayHomepageEmpty, newDiagnosisRow } from '../homepage-form.util';
import {
  appendPathologyCatalogPicks,
  applyPathologyFreeText,
  clearPathologyRows,
  joinPathologyCodes,
  joinPathologyNames,
} from '../pathology-diagnosis.util';
import HomepageDiagnosisGrid from './homepage-diagnosis-grid.vue';
import MrmsTumorMorphPicker, {
  type TumorMorphPickPayload,
} from './mrms-tumor-morph-picker.vue';

defineOptions({ name: 'HomepageDiagnosisSection' });

interface Props {
  readonly?: boolean;
  /**
   * 医院是否中医信息段（与 loadPage.tcmInfoEnabled 同口径）。
   * 西医院隐藏门急诊中医，避免误填后进 4101A。
   */
  tcmInfoEnabled?: boolean;
}

const props = withDefaults(defineProps<Props>(), {
  readonly: false,
  tcmInfoEnabled: false,
});

const form = defineModel<HomepageFormModel>('modelValue', { required: true });

const emit = defineEmits<{
  dirty: [];
}>();

/** 顶栏/底栏选码目标（门急诊 / 损伤走诊断弹窗；病理走肿瘤形态学弹窗） */
type SummaryPickKind = 'injury_poison' | 'otp_tcm' | 'otp_wm';

/** 当前选码目标 */
const pickKind = ref<null | SummaryPickKind>(null);
const pickerVisible = ref(false);

/** 病理：肿瘤形态学目录弹窗 */
const pathologyPickerVisible = ref(false);

/**
 * 病理名称输入草稿：聚焦编辑时不立刻拆行，避免改字途中丢掉已选形态学编码。
 */
const pathologyNameDraft = ref('');
/** 病理输入框是否聚焦 */
const pathologyNameFocused = ref(false);

/** 住院科室出诊医生（出院诊断下拉） */
const doctorOptions = ref<OptionDto[]>([]);

const diagnoses = computed({
  get: () => form.value.diagnoses ?? [],
  set: (v: DiagnosisLineDto[]) => {
    form.value.diagnoses = v;
  },
});

/** 标脏 */
function markDirty() {
  emit('dirty');
}

/**
 * 将接口 Option 规范为 string value（防 Long 精度丢失）。
 *
 * @param raw 接口下拉项
 */
function mapDoctorOptions(raw: OptionDto[] | undefined): OptionDto[] {
  return (raw ?? [])
    .map((item) => ({
      label: item.label,
      value: String(item.value),
    }))
    .filter((item) => item.label && item.value);
}

/**
 * 按入院科室拉医生下拉（同住院登记主治医生口径）。
 * 科室岗位无命中时回退全院医师，避免「无科室医生」空白。
 *
 * @param organizationId 入院科室主键
 */
async function loadDoctorOptions(organizationId?: string) {
  const orgId = preserveApiIdForRequest(organizationId);
  try {
    const scoped = await httpLoadAdmissionParticipantInit(orgId ? { organizationId: orgId } : {});
    let options = mapDoctorOptions(scoped.doctorOptions);
    // 入院科室无激活医师岗时回退全院，保证下拉可用
    if (options.length === 0 && orgId) {
      const fallback = await httpLoadAdmissionParticipantInit({});
      options = mapDoctorOptions(fallback.doctorOptions);
    }
    doctorOptions.value = options;
  } catch {
    doctorOptions.value = [];
  }
}

/**
 * 取损伤中毒首行（底栏仍各类型一行）。
 *
 * @param typeCode 仅 injury_poison
 */
function findSpecialRow(typeCode: 'injury_poison'): DiagnosisLineDto | undefined {
  return (form.value.diagnoses ?? []).find((r) => r.diagTypeCode === typeCode);
}

/** 病理形态学编码展示（多行有码者逗号拼接） */
const pathologyCodeDisplay = computed(() => joinPathologyCodes(form.value.diagnoses));

/** 子表病理名称变化时，非编辑态回填草稿（目录追加/清空/加载） */
watch(
  () => joinPathologyNames(form.value.diagnoses),
  (joined) => {
    // 正在输入：不打断草稿
    if (pathologyNameFocused.value) {
      return;
    }
    pathologyNameDraft.value = joined;
  },
  { immediate: true },
);

/**
 * 打开诊断选码弹窗（门急诊 / 损伤）。
 *
 * @param kind 选码目标
 */
function openPicker(kind: SummaryPickKind) {
  if (props.readonly) {
    return;
  }
  pickKind.value = kind;
  pickerVisible.value = true;
}

/** 打开病理肿瘤形态学多选弹窗 */
function openPathologyPicker() {
  if (props.readonly) {
    return;
  }
  // 打开目录前先落盘当前草稿，避免未失焦文本丢失
  commitPathologyFreeText();
  // 点「选择」可能尚未触发 blur：显式退出编辑态，避免后续 watch 被 focused 挡住
  pathologyNameFocused.value = false;
  pathologyPickerVisible.value = true;
}

/** 病理输入框获得焦点：进入草稿编辑态 */
function onPathologyNameFocus() {
  pathologyNameFocused.value = true;
}

/**
 * 将病理草稿按逗号片段写回子表（同名保留形态学编码）。
 * 草稿与当前拼接一致时不标脏（避免点「选择」误触脏标记）。
 */
function commitPathologyFreeText() {
  if (props.readonly) {
    return;
  }
  const beforeNames = joinPathologyNames(form.value.diagnoses);
  const beforeCodes = joinPathologyCodes(form.value.diagnoses);
  const next = applyPathologyFreeText(form.value.diagnoses ?? [], pathologyNameDraft.value);
  form.value.diagnoses = next;
  pathologyNameDraft.value = joinPathologyNames(next);
  const afterNames = joinPathologyNames(next);
  const afterCodes = joinPathologyCodes(next);
  // 名/码均未变：不标脏
  if (beforeNames === afterNames && beforeCodes === afterCodes) {
    return;
  }
  markDirty();
}

/** 病理输入框失焦：草稿落子表 */
function onPathologyNameBlur() {
  pathologyNameFocused.value = false;
  commitPathologyFreeText();
}

/**
 * 病理输入框 clearable：清空全部病理行与草稿。
 */
function onPathologyNameClear() {
  if (props.readonly) {
    return;
  }
  pathologyNameFocused.value = false;
  pathologyNameDraft.value = '';
  form.value.diagnoses = clearPathologyRows(form.value.diagnoses ?? []);
  markDirty();
}

/**
 * 将选中诊断写入门急诊正式列。
 *
 * @param kind otp_wm | otp_tcm
 * @param code 疾病编码
 * @param name 诊断名称
 */
function applyOtpPick(kind: 'otp_tcm' | 'otp_wm', code: string, name: string) {
  if (kind === 'otp_wm') {
    form.value.otpWmDise = name;
    form.value.wmDiseCode = code;
    return;
  }
  form.value.otpTcmDise = name;
  form.value.tcmDiseCode = code;
}

/**
 * 将选中项写入损伤中毒子表行（仍最多一行）。
 *
 * @param code 编码
 * @param name 名称
 */
function applyInjuryPoisonPick(code: string, name: string) {
  const list = [...(form.value.diagnoses ?? [])];
  const idx = list.findIndex((r) => r.diagTypeCode === 'injury_poison');
  // 已有损伤行：覆盖编码名称
  if (idx >= 0) {
    const row = list[idx];
    if (row) {
      row.diagCode = code;
      row.diagName = name;
    }
  } else {
    const row = newDiagnosisRow('injury_poison', list.length + 1);
    row.diagCode = code;
    row.diagName = name;
    list.push(row);
  }
  // 保持入院→出院→特殊顺序
  const admission = list.filter(
    (r) => r.diagTypeCode === 'admission_main' || r.diagTypeCode === 'admission_other',
  );
  const discharge = list.filter(
    (r) => r.diagTypeCode === 'discharge_main' || r.diagTypeCode === 'discharge_other',
  );
  const special = list.filter(
    (r) => r.diagTypeCode === 'pathology' || r.diagTypeCode === 'injury_poison',
  );
  const next = [...admission, ...discharge, ...special];
  next.forEach((row, i) => {
    row.sortNo = i + 1;
  });
  form.value.diagnoses = next;
}

/**
 * 清空损伤中毒子表行（输入框 clearable）。
 */
function clearInjuryPoisonRow() {
  if (props.readonly) {
    return;
  }
  const list = (form.value.diagnoses ?? []).filter((r) => r.diagTypeCode !== 'injury_poison');
  list.forEach((row, i) => {
    row.sortNo = i + 1;
  });
  form.value.diagnoses = list;
  markDirty();
}

/**
 * 损伤外因名称变更（与病理一致：非 readonly，clearable 才显示）。
 * 清空则删行；有内容则只改名称（编码仍靠「选择」成对）。
 *
 * @param value 输入框当前值
 */
function onInjuryPoisonNameUpdate(value: string) {
  if (props.readonly) {
    return;
  }
  const text = String(value ?? '');
  // 清空：整行删除
  if (!text.trim()) {
    clearInjuryPoisonRow();
    return;
  }
  const list = [...(form.value.diagnoses ?? [])];
  const idx = list.findIndex((r) => r.diagTypeCode === 'injury_poison');
  // 已有行：只改名称
  if (idx >= 0) {
    const row = list[idx];
    if (!row || row.diagName === text) {
      return;
    }
    row.diagName = text;
    form.value.diagnoses = list;
    markDirty();
    return;
  }
  // 无行：新建名称行（编码待选）
  const row = newDiagnosisRow('injury_poison', list.length + 1);
  row.diagName = text;
  list.push(row);
  const admission = list.filter(
    (r) => r.diagTypeCode === 'admission_main' || r.diagTypeCode === 'admission_other',
  );
  const discharge = list.filter(
    (r) => r.diagTypeCode === 'discharge_main' || r.diagTypeCode === 'discharge_other',
  );
  const special = list.filter(
    (r) => r.diagTypeCode === 'pathology' || r.diagTypeCode === 'injury_poison',
  );
  const next = [...admission, ...discharge, ...special];
  next.forEach((item, i) => {
    item.sortNo = i + 1;
  });
  form.value.diagnoses = next;
  markDirty();
}

/**
 * 肿瘤形态学目录多选确认：按编码去重追加 pathology 行，可与自由文本并存。
 *
 * @param picks 勾选的形态学条目
 */
function handlePathologyConfirm(picks: TumorMorphPickPayload[]) {
  const list = picks ?? [];
  // 空确认：提示后中止
  if (list.length === 0) {
    ElMessage.warning('未选中有效形态学条目');
    return;
  }
  const beforeCount = (form.value.diagnoses ?? []).filter(
    (r) => r.diagTypeCode === 'pathology',
  ).length;
  const next = appendPathologyCatalogPicks(form.value.diagnoses ?? [], list);
  const afterCount = next.filter((r) => r.diagTypeCode === 'pathology').length;
  // 全部为重复编码：不改表、不标脏
  if (afterCount === beforeCount) {
    ElMessage.warning('所选形态学编码已存在，未重复追加');
    return;
  }
  form.value.diagnoses = next;
  pathologyNameDraft.value = joinPathologyNames(next);
  markDirty();
  ElMessage.success('已追加病理诊断，保存病案首页后生效');
}

/** 诊断选码弹窗确认（门急诊 / 损伤；病理不走此弹窗） */
function handlePickerConfirm(payload: DiagnosisConfirmPayload) {
  const kind = pickKind.value;
  pickKind.value = null;
  if (!kind) {
    return;
  }
  const code = (payload.selected?.code ?? '').trim();
  const name = (payload.selected?.name ?? '').trim();
  if (!code && !name) {
    ElMessage.warning('未选中有效诊断');
    return;
  }
  if (kind === 'otp_wm' || kind === 'otp_tcm') {
    applyOtpPick(kind, code, name);
  } else {
    applyInjuryPoisonPick(code, name);
  }
  markDirty();
  ElMessage.success('已更新，保存病案首页后生效');
}

// 入院科室变化时刷新医生下拉
watch(
  () => form.value.organizationId,
  (orgId) => {
    void loadDoctorOptions(orgId);
  },
  { immediate: true },
);
</script>

<template>
  <div class="hp-diag-section">
    <!-- 顶栏：门急诊西医/中医（对齐老页：只读名称 + 点选诊断目录） -->
    <div class="hp-diag-section__summary">
      <ElFormItem
        label="门（急）诊诊断（西医）"
        class="hp-diag-section__item hp-diag-section__item--pick"
      >
        <ElInput
          :model-value="form.otpWmDise"
          :disabled="readonly"
          readonly
          :placeholder="HOMEPAGE_EMPTY_DISPLAY"
          class="cursor-pointer"
          @click="openPicker('otp_wm')"
        />
      </ElFormItem>
      <ElFormItem label="国临码" class="hp-diag-section__item hp-diag-section__item--code">
        <span class="hp-diag-section__code-text">
          {{ displayHomepageEmpty(form.wmDiseCode) }}
        </span>
      </ElFormItem>
      <!-- 西医院（tcmInfoEnabled=false）隐藏门急诊中医，与中医信息段同口径 -->
      <ElFormItem
        v-if="props.tcmInfoEnabled"
        label="门（急）诊诊断（中医）"
        class="hp-diag-section__item hp-diag-section__item--pick"
      >
        <ElInput
          :model-value="form.otpTcmDise"
          :disabled="readonly"
          readonly
          :placeholder="HOMEPAGE_EMPTY_DISPLAY"
          class="cursor-pointer"
          @click="openPicker('otp_tcm')"
        />
      </ElFormItem>
      <ElFormItem
        v-if="props.tcmInfoEnabled"
        label="中医疾病编码"
        class="hp-diag-section__item hp-diag-section__item--code"
      >
        <span class="hp-diag-section__code-text">
          {{ displayHomepageEmpty(form.tcmDiseCode) }}
        </span>
      </ElFormItem>
    </div>

    <!-- 入院较窄、出院较宽（出院列多） -->
    <div class="hp-diag-section__dual">
      <div class="hp-diag-section__col hp-diag-section__col--admission">
        <HomepageDiagnosisGrid
          v-model="diagnoses"
          group="admission"
          title="入院诊断"
          :readonly="readonly"
          @dirty="markDirty"
        />
      </div>
      <div class="hp-diag-section__col hp-diag-section__col--discharge">
        <HomepageDiagnosisGrid
          v-model="diagnoses"
          group="discharge"
          title="出院诊断"
          :readonly="readonly"
          :doctor-options="doctorOptions"
          @dirty="markDirty"
        />
      </div>
    </div>

    <!-- 底栏：损伤/病理独占行；转归与路径、诊断符合单独成块，避免挤在长输入右侧被漏填 -->
    <div class="hp-diag-section__footer">
      <div class="hp-diag-section__footer-row">
        <ElFormItem label="损伤、中毒的外部原因" class="hp-diag-section__cell hp-diag-section__cell--grow">
          <div class="hp-diag-section__field-with-code">
            <ElInput
              :model-value="findSpecialRow('injury_poison')?.diagName ?? ''"
              :disabled="readonly"
              clearable
              :placeholder="HOMEPAGE_EMPTY_DISPLAY"
              @clear="clearInjuryPoisonRow"
              @update:model-value="onInjuryPoisonNameUpdate"
            />
            <ElButton
              :disabled="readonly"
              type="primary"
              link
              class="hp-diag-section__pick-btn"
              @click="openPicker('injury_poison')"
            >
              选择
            </ElButton>
            <span class="hp-diag-section__code-inline" :title="findSpecialRow('injury_poison')?.diagCode">
              国临码 {{ displayHomepageEmpty(findSpecialRow('injury_poison')?.diagCode) }}
            </span>
          </div>
        </ElFormItem>
        <!-- 与病理号同宽占位，保证两行输入框左右对齐 -->
        <div class="hp-diag-section__cell hp-diag-section__cell--path-no" aria-hidden="true" />
      </div>

      <div class="hp-diag-section__footer-row">
        <ElFormItem label="病理诊断" class="hp-diag-section__cell hp-diag-section__cell--grow">
          <div class="hp-diag-section__field-with-code">
            <ElInput
              v-model="pathologyNameDraft"
              :disabled="readonly"
              clearable
              placeholder="可直接输入；多条用逗号分隔；也可点「选择」多选目录"
              @focus="onPathologyNameFocus"
              @blur="onPathologyNameBlur"
              @clear="onPathologyNameClear"
            />
            <ElButton
              :disabled="readonly"
              type="primary"
              link
              class="hp-diag-section__pick-btn"
              @click="openPathologyPicker"
            >
              选择
            </ElButton>
            <span class="hp-diag-section__code-inline" :title="pathologyCodeDisplay">
              形态学 {{ displayHomepageEmpty(pathologyCodeDisplay) }}
            </span>
          </div>
        </ElFormItem>
        <ElFormItem label="病理号" class="hp-diag-section__cell hp-diag-section__cell--path-no">
          <ElInput
            v-model="form.pathologyNo"
            :disabled="readonly"
            :placeholder="HOMEPAGE_EMPTY_DISPLAY"
            @change="markDirty"
          />
        </ElFormItem>
      </div>

      <!-- 转归与路径：独立浅底区块，与诊断符合同级，避免挤在病理行右侧 -->
      <div class="hp-diag-section__block">
        <div class="hp-diag-section__block-title">转归与路径</div>
        <div class="hp-diag-section__outcome-grid">
          <ElFormItem label="主要诊断治愈好转" class="hp-diag-section__cell">
            <ElSelect
              v-model="form.mainDiagCureCode"
              clearable
              class="w-full"
              :disabled="readonly"
              :placeholder="HOMEPAGE_EMPTY_DISPLAY"
              @change="markDirty"
            >
              <ElOption
                v-for="opt in MAIN_DIAG_CURE_OPTIONS"
                :key="String(opt.value)"
                :label="opt.label"
                :value="String(opt.value)"
              />
            </ElSelect>
          </ElFormItem>
          <ElFormItem label="抢救" class="hp-diag-section__cell hp-diag-section__cell--rescue">
            <div class="hp-diag-section__rescue">
              <ElInputNumber
                v-model="form.rescueCount"
                :min="0"
                :disabled="readonly"
                controls-position="right"
                @change="markDirty"
                :placeholder="HOMEPAGE_EMPTY_DISPLAY"
              />
              <span>次，成功</span>
              <ElInputNumber
                v-model="form.rescueSuccessCount"
                :min="0"
                :disabled="readonly"
                controls-position="right"
                @change="markDirty"
                :placeholder="HOMEPAGE_EMPTY_DISPLAY"
              />
              <span>次</span>
            </div>
          </ElFormItem>
          <ElFormItem label="临床路径管理" class="hp-diag-section__cell">
            <ElSelect
              v-model="form.clinicPathManageCode"
              clearable
              class="w-full"
              :disabled="readonly"
              :placeholder="HOMEPAGE_EMPTY_DISPLAY"
              @change="markDirty"
            >
              <ElOption
                v-for="opt in CLINIC_PATH_MANAGE_OPTIONS"
                :key="String(opt.value)"
                :label="opt.label"
                :value="String(opt.value)"
              />
            </ElSelect>
          </ElFormItem>
        </div>
      </div>

      <div class="hp-diag-section__block">
        <div class="hp-diag-section__block-title">诊断符合情况</div>
        <div class="hp-diag-section__match-grid">
          <ElFormItem label="门诊与出院" class="hp-diag-section__cell">
            <ElSelect
              v-model="form.diagMatchOpDscg"
              clearable
              class="w-full"
              :disabled="readonly"
              :placeholder="HOMEPAGE_EMPTY_DISPLAY"
              @change="markDirty"
            >
              <ElOption
                v-for="opt in DIAG_MATCH_OPTIONS"
                :key="String(opt.value)"
                :label="opt.label"
                :value="String(opt.value)"
              />
            </ElSelect>
          </ElFormItem>
          <ElFormItem label="入院与出院" class="hp-diag-section__cell">
            <ElSelect
              v-model="form.diagMatchAdmDscg"
              clearable
              class="w-full"
              :disabled="readonly"
              :placeholder="HOMEPAGE_EMPTY_DISPLAY"
              @change="markDirty"
            >
              <ElOption
                v-for="opt in DIAG_MATCH_OPTIONS"
                :key="String(opt.value)"
                :label="opt.label"
                :value="String(opt.value)"
              />
            </ElSelect>
          </ElFormItem>
          <ElFormItem label="术前与术后" class="hp-diag-section__cell">
            <ElSelect
              v-model="form.diagMatchPrePost"
              clearable
              class="w-full"
              :disabled="readonly"
              :placeholder="HOMEPAGE_EMPTY_DISPLAY"
              @change="markDirty"
            >
              <ElOption
                v-for="opt in DIAG_MATCH_OPTIONS"
                :key="String(opt.value)"
                :label="opt.label"
                :value="String(opt.value)"
              />
            </ElSelect>
          </ElFormItem>
          <ElFormItem label="临床与病理" class="hp-diag-section__cell">
            <ElSelect
              v-model="form.diagMatchClinicPath"
              clearable
              class="w-full"
              :disabled="readonly"
              :placeholder="HOMEPAGE_EMPTY_DISPLAY"
              @change="markDirty"
            >
              <ElOption
                v-for="opt in DIAG_MATCH_OPTIONS"
                :key="String(opt.value)"
                :label="opt.label"
                :value="String(opt.value)"
              />
            </ElSelect>
          </ElFormItem>
          <ElFormItem label="放射与病理" class="hp-diag-section__cell">
            <ElSelect
              v-model="form.diagMatchRadioPath"
              clearable
              class="w-full"
              :disabled="readonly"
              :placeholder="HOMEPAGE_EMPTY_DISPLAY"
              @change="markDirty"
            >
              <ElOption
                v-for="opt in DIAG_MATCH_OPTIONS"
                :key="String(opt.value)"
                :label="opt.label"
                :value="String(opt.value)"
              />
            </ElSelect>
          </ElFormItem>
        </div>
      </div>
    </div>

    <DiagnosisPickerDialog
      v-model="pickerVisible"
      :pick-only="true"
      station-scope="inpatient"
      @confirm="handlePickerConfirm"
    />

    <MrmsTumorMorphPicker
      v-model="pathologyPickerVisible"
      @confirm="handlePathologyConfirm"
    />
  </div>
</template>

<style scoped>
.hp-diag-section__summary {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 16px;
  margin-bottom: 12px;
  align-items: flex-start;
}

.hp-diag-section__item {
  margin-bottom: 0;
  flex: 1 1 280px;
  min-width: 240px;
}

.hp-diag-section__item--pick {
  flex: 1 1 320px;
  min-width: 280px;
}

.hp-diag-section__item--code {
  flex: 0 1 220px;
  min-width: 180px;
}

.hp-diag-section__item :deep(.el-form-item__label) {
  white-space: nowrap;
  width: auto !important;
  min-width: 9.5em;
}

.hp-diag-section__footer {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.hp-diag-section__footer-row {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 16px;
  align-items: flex-start;
}

.hp-diag-section__cell {
  margin-bottom: 0;
  min-width: 0;
}

.hp-diag-section__cell :deep(.el-form-item__label) {
  width: auto !important;
  min-width: 0;
  padding-right: 8px !important;
  white-space: nowrap;
  color: var(--el-text-color-regular);
}

.hp-diag-section__cell--grow {
  flex: 1 1 360px;
  min-width: 280px;
}

.hp-diag-section__cell--grow :deep(.el-form-item__label) {
  /* 对齐「损伤、中毒的外部原因」与「病理诊断」两行控件起点 */
  min-width: 11em;
}

.hp-diag-section__cell--path-no {
  flex: 0 0 200px;
  width: 200px;
}

.hp-diag-section__cell--rescue {
  flex: 0 0 auto;
}

.hp-diag-section__field-with-code {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
  min-width: 0;
}

.hp-diag-section__field-with-code :deep(.el-input) {
  flex: 1 1 auto;
  min-width: 0;
}

.hp-diag-section__pick-btn {
  flex: 0 0 auto;
}

.hp-diag-section__code-inline {
  flex: 0 1 160px;
  max-width: 200px;
  overflow: hidden;
  color: var(--el-text-color-secondary);
  font-size: 13px;
  line-height: 32px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.hp-diag-section__dual {
  display: flex;
  flex-direction: column;
  gap: 16px;
  margin-bottom: 16px;
}

.hp-diag-section__col {
  min-width: 0;
  width: 100%;
}

.hp-diag-section__col--discharge {
  overflow: visible;
}

.hp-diag-section__rescue {
  display: flex;
  flex-wrap: nowrap;
  gap: 6px;
  align-items: center;
  color: var(--el-text-color-regular);
}

.hp-diag-section__rescue :deep(.el-input-number) {
  width: 88px;
}

/* 转归与路径 / 诊断符合：同级浅底区块，提高漏填辨识度 */
.hp-diag-section__block {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 10px 12px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 4px;
  background: var(--el-fill-color-blank);
}

.hp-diag-section__block-title {
  position: relative;
  padding-left: 10px;
  color: var(--el-text-color-primary);
  font-size: 14px;
  font-weight: 600;
  line-height: 1.2;
}

.hp-diag-section__block-title::before {
  content: '';
  position: absolute;
  top: 1px;
  left: 0;
  width: 3px;
  height: 14px;
  border-radius: 1px;
  background: var(--el-color-primary);
}

.hp-diag-section__outcome-grid {
  display: grid;
  grid-template-columns: minmax(200px, 1.1fr) minmax(260px, 1.2fr) minmax(200px, 1fr);
  gap: 8px 16px;
  align-items: start;
}

.hp-diag-section__match-grid {
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: 8px 12px;
}

.w-full {
  width: 100%;
}

@media (max-width: 1400px) {
  .hp-diag-section__outcome-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .hp-diag-section__match-grid {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}

@media (max-width: 1100px) {
  .hp-diag-section__cell--path-no {
    flex: 1 1 180px;
    width: auto;
  }

  .hp-diag-section__outcome-grid,
  .hp-diag-section__match-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 720px) {
  .hp-diag-section__outcome-grid,
  .hp-diag-section__match-grid {
    grid-template-columns: 1fr;
  }
}
</style>
