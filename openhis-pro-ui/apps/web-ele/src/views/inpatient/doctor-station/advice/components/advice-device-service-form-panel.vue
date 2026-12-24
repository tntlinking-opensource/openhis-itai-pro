<script setup lang="ts">
import type { AdviceDrugItem } from '../services/advice.types';

import type { InpatientAdviceTherapyType } from '../services/advice.types';

import type { TerminologyOptionDto } from '#/api/doctor-station/advice.types';

import { computed, ref, watch } from 'vue';

import { ElCheckbox, ElInput, ElInputNumber, ElOption, ElSelect } from 'element-plus';

import { httpListInpatientActivityExecutionLocations } from '#/api/inpatient/doctor-station/inpatient-doctor-station-advice.http';
import {
  mapActivityExecutionRulesToPerformOrgOptions,
  mergeCurrentPerformOrgIntoOptions,
  type PerformOrgOption,
} from '#/views/doctor-station/advice-shared/perform-org-options.service';

import { httpInitSurgeryAnesth } from '#/api/inpatient/doctor-station/inpatient-doctor-station-surgery-anesth.http';
import { useSelectOptionKeywordFilter } from '#/composables/use-select-option-keyword-filter';
import type { ApiOptionItem } from '#/types/api-response';
import { calcMoneyLineTotal, formatMoneyDisplay } from '#/utils/format/money-scale';
import {
  SERVICE_CATEGORY_PROOF,
  SERVICE_CATEGORY_TEST,
} from '#/utils/print/constants/service-request-category-codes';
import { SERVICE_REQUEST_PRIORITY_EM } from '#/utils/print/constants/service-request-priority';

import { parseOptionalNumberInput } from '../services/advice-edit';
import {
  defaultMedicationRateCode,
  filterMedicationRateOptionsForTherapy,
  formatMoneyStrYuan,
  formatUnitPriceYuan,
} from '../services/advice-format';
import type { AdviceLineEditorKind } from '../services/advice-row';
import {
  isEntrustAdviceDrugItem,
  isInpatientLongTermMedicationTherapy,
  parseColonDefinitionId,
  parseProductTableNameFromSelectedId,
} from '../services/advice-row';
import {
  ENTRUST_TYPE_SELF_BROUGHT_MED,
  ENTRUST_TYPE_SURGERY,
} from '../services/entrust-type.constants';
import { totalAmountUnitDisplayLabel } from '../services/medication-unit-bands';

defineOptions({ name: 'AdviceDeviceServiceFormPanel' });

const props = defineProps<{
  editorKind: Extract<AdviceLineEditorKind, 'DEVICE' | 'SERVICE'>;
  item: AdviceDrugItem;
  setField: <K extends keyof AdviceDrugItem>(key: K, value: AdviceDrugItem[K]) => void;
  /** 诊疗可执行科室接口门控：与就诊一致 */
  encounterId?: string;
  patientId?: string;
  /** IF-DOR-18 频次选项（诊疗与药品共用） */
  medicationRateOptions?: TerminologyOptionDto[];
  /** 住院长期诊疗：隐藏执行次数 */
  therapyType?: InpatientAdviceTherapyType | string;
  /** 结算后嘱托改错：锁定自带药/手术类型，禁止互改或从空勾选 */
  lockEntrustType?: boolean;
}>();

const medicationRateOptions = computed(() => props.medicationRateOptions ?? []);

/** 长期医嘱频次下拉隐藏「立即」 */
const visibleMedicationRateOptions = computed(() =>
  filterMedicationRateOptionsForTherapy(
    medicationRateOptions.value,
    props.therapyType ?? props.item.therapyEnum,
  ),
);

/** 嘱托医嘱：展示正文录入（BR-IP-ORD-028） */
const isEntrustLine = computed(
  () => props.editorKind === 'SERVICE' && isEntrustAdviceDrugItem(props.item),
);

const hideServiceExecutionCount = computed(
  () =>
    props.editorKind === 'SERVICE' &&
    isInpatientLongTermMedicationTherapy(props.therapyType ?? props.item.therapyEnum),
);

const productInfoTitle = computed(() => {
  if (props.editorKind === 'DEVICE') return '耗材信息';
  if (isEntrustLine.value) return '嘱托信息';
  return '诊疗信息';
});

const calcTotalFee = computed(() => {
  const item = props.item;
  const price = Number(item.selectedDrugPrice || 0);
  const amount =
    props.editorKind === 'SERVICE'
      ? Number(item.serviceQuantity ?? 0)
      : Number(item.totalAmount ?? 0);
  if (price <= 0 || amount <= 0) {
    return '0.00';
  }
  return formatMoneyDisplay(calcMoneyLineTotal(price, amount));
});

/** 诊疗数量后只读单位展示（与药品单次剂量 `dose-unit-tail` 一致）。 */
const serviceUnitLabel = computed(() => {
  const label = totalAmountUnitDisplayLabel(props.item).trim();
  return label || '—';
});

/** 单独开诊疗：仅检验/检查目录出「急」 */
const showServiceUrgentCheckbox = computed(() => {
  if (props.editorKind !== 'SERVICE' || isEntrustLine.value) {
    return false;
  }
  const code = String(props.item.catalogCategoryCode ?? '').trim();
  return (
    code === SERVICE_CATEGORY_PROOF ||
    code === SERVICE_CATEGORY_TEST ||
    code === 'PROOF' ||
    code === 'TEST'
  );
});

/** 耗材：目录带回的计量单位（单选项为主）。 */
const deviceUnitOptions = computed(() => {
  const code = String(props.item.totalAmountUnit ?? '').trim();
  if (!code) return [];
  const name =
    String(props.item.totalUnitSalesName ?? props.item.totalUnitSplitName ?? '').trim() || code;
  return [{ value: code, label: name }];
});

/** 接口返回的诊疗可执行科室；无配置时后端回落开立科室。 */
const serviceExecutionOrgOptions = ref<PerformOrgOption[]>([]);
const serviceExecutionOrgLoading = ref(false);
let serviceFetchToken = 0;

/** 诊疗行：按就诊 + 诊疗定义拉取执行科室；无配置时后端回落开立科室，前端不再拉全院。 */
async function refreshServiceExecutionOrgOptions() {
  const token = ++serviceFetchToken;
  serviceExecutionOrgOptions.value = [];
  if (props.editorKind !== 'SERVICE') return;
  // 嘱托不展示执行科室，无需拉取
  if (isEntrustAdviceDrugItem(props.item)) return;

  const encounterId = String(props.encounterId ?? '').trim();
  const patientId = String(props.patientId ?? '').trim();
  const selectedId = String(props.item.selectedId ?? '').trim();
  const tblRaw =
    String(props.item.productTableName ?? '').trim() ||
    String(parseProductTableNameFromSelectedId(selectedId) ?? '').trim();
  const tbl = tblRaw.toLowerCase();
  if (tbl !== 'wkf_activity_definition' || !encounterId || !patientId) return;

  const actId = parseColonDefinitionId(selectedId);
  if (!actId || !/^\d+$/.test(actId)) return;

  serviceExecutionOrgLoading.value = true;
  try {
    const res = await httpListInpatientActivityExecutionLocations({
      encounterId,
      patientId,
      activityDefinitionId: actId,
    });
    if (token !== serviceFetchToken) return;

    const ruleOpts = mapActivityExecutionRulesToPerformOrgOptions(res.rules);
    serviceExecutionOrgOptions.value = ruleOpts;

    if (token !== serviceFetchToken) return;
    const cur = String(props.item.performOrgId ?? '').trim();
    if (ruleOpts.length === 1) {
      const only = ruleOpts[0]!;
      if (cur !== only.value) {
        props.setField('performOrgId', only.value as AdviceDrugItem['performOrgId']);
        props.setField('performOrgName', only.label as AdviceDrugItem['performOrgName']);
      }
    } else if (ruleOpts.length > 1 && cur && !ruleOpts.some((o) => o.value === cur)) {
      const first = ruleOpts[0]!;
      props.setField('performOrgId', first.value as AdviceDrugItem['performOrgId']);
      props.setField('performOrgName', first.label as AdviceDrugItem['performOrgName']);
    }
  } catch {
    if (token === serviceFetchToken) {
      serviceExecutionOrgOptions.value = [];
    }
  } finally {
    if (token === serviceFetchToken) {
      serviceExecutionOrgLoading.value = false;
    }
  }
}

watch(
  () =>
    [
      props.editorKind,
      String(props.encounterId ?? '').trim(),
      String(props.patientId ?? '').trim(),
      String(props.item.selectedId ?? '').trim(),
      String(props.item.productTableName ?? '').trim(),
    ].join('|'),
  () => {
    void refreshServiceExecutionOrgOptions();
  },
  { immediate: true },
);

const performOrgSelectOptions = computed(() => {
  if (props.editorKind === 'SERVICE') {
    return mergeCurrentPerformOrgIntoOptions(
      serviceExecutionOrgOptions.value,
      props.item.performOrgId,
      props.item.performOrgName,
    );
  }
  const id = String(props.item.performOrgId ?? '').trim();
  const name = String(props.item.performOrgName ?? '').trim();
  if (!id) {
    return [];
  }
  return [{ value: id, label: name || id }];
});

/** 用户切换执行科室：同步展示名。 */
function onPerformOrgSelect(value: unknown) {
  const v = String(value ?? '').trim();
  if (!v) {
    props.setField('performOrgId', undefined);
    props.setField('performOrgName', undefined);
    return;
  }
  const opt = performOrgSelectOptions.value.find((o) => o.value === v);
  props.setField('performOrgId', v as AdviceDrugItem['performOrgId']);
  props.setField('performOrgName', (opt?.label ?? '') as AdviceDrugItem['performOrgName']);
}

/** 自带药嘱托正文模板前缀（正文辅助；身份以 entrustTypeEnum 为准） */
const SELF_BROUGHT_MED_TEMPLATE_PREFIX = '患者自带药：';

/** 自带药勾选态（与手术互斥；落库 entrustTypeEnum=SELF_BROUGHT_MED） */
const selfBroughtMedication = ref(false);

/** 手术勾选态（与自带药互斥；落库 entrustTypeEnum=SURGERY） */
const surgeryEntrust = ref(false);

/** 麻醉方法 / 麻醉医师下拉（复用手麻 Init；医师=麻醉师∪住院出诊医生） */
const anesthesiaMethodOptions = ref<ApiOptionItem[]>([]);
const anesthetistOptions = ref<ApiOptionItem[]>([]);
/** 麻醉医师：按姓名/拼音/五笔过滤 */
const {
  displayedOptions: displayedAnesthetistOptions,
  filterMethod: filterAnesthetistOptions,
  onVisibleChange: onAnesthetistSelectVisibleChange,
} = useSelectOptionKeywordFilter(anesthetistOptions);
const anesthOptionsLoading = ref(false);
let anesthFetchToken = 0;

/** 组装自带药嘱托正文模板，便于医生补全用量/天数等 */
function buildSelfBroughtMedicationTemplate(): string {
  const freqCode = String(props.item.frequency ?? '').trim();
  // 频次优先用术语展示名，方便医生直接改稿
  const freqOpt = medicationRateOptions.value.find(
    (o) => String(o.value ?? '').trim() === freqCode,
  );
  const freqLabel = String(freqOpt?.label ?? freqCode).trim() || '　　';
  return (
    `${SELF_BROUGHT_MED_TEMPLATE_PREFIX}　　，规格：　　，` +
    `单次用量：　　，频次：${freqLabel}，用药天数：　　天，用法：　　。`
  );
}

/** 拉取麻醉方法/医师选项（仅手术嘱托勾选后需要） */
async function refreshAnesthesiaOptions() {
  const token = ++anesthFetchToken;
  const encounterId = String(props.encounterId ?? '').trim();
  if (!encounterId || !surgeryEntrust.value) {
    return;
  }
  anesthOptionsLoading.value = true;
  try {
    const res = await httpInitSurgeryAnesth({ encounterId });
    if (token !== anesthFetchToken) {
      return;
    }
    anesthesiaMethodOptions.value = res.anesthesiaMethodOptions ?? [];
    anesthetistOptions.value = res.anesthetistOptions ?? [];
  } catch {
    if (token === anesthFetchToken) {
      anesthesiaMethodOptions.value = [];
      anesthetistOptions.value = [];
    }
  } finally {
    if (token === anesthFetchToken) {
      anesthOptionsLoading.value = false;
    }
  }
}

/** 勾选自带药：互斥清手术；写类型与正文模板 */
function onSelfBroughtMedicationChange(checked: boolean | string | number) {
  // 改错：类型只读，禁止从空勾选或互改
  if (props.lockEntrustType) {
    return;
  }
  const on = Boolean(checked);
  selfBroughtMedication.value = on;
  if (!on) {
    // 取消自带药：若当前类型仍是自带药则清空类型
    if (String(props.item.entrustTypeEnum ?? '').trim() === ENTRUST_TYPE_SELF_BROUGHT_MED) {
      props.setField('entrustTypeEnum', undefined);
    }
    return;
  }
  // 与手术互斥
  surgeryEntrust.value = false;
  props.setField('entrustTypeEnum', ENTRUST_TYPE_SELF_BROUGHT_MED);
  props.setField('anesthesiaMethodCode', undefined);
  props.setField('anesthetistId', undefined);
  props.setField('entrustContent', buildSelfBroughtMedicationTemplate());
}

/** 勾选手术：互斥清自带药；临时+立即；正文不带模板（空着由医生填写） */
function onSurgeryEntrustChange(checked: boolean | string | number) {
  // 改错：类型只读，禁止从空勾选或互改
  if (props.lockEntrustType) {
    return;
  }
  const on = Boolean(checked);
  surgeryEntrust.value = on;
  if (!on) {
    if (String(props.item.entrustTypeEnum ?? '').trim() === ENTRUST_TYPE_SURGERY) {
      props.setField('entrustTypeEnum', undefined);
    }
    props.setField('anesthesiaMethodCode', undefined);
    props.setField('anesthetistId', undefined);
    return;
  }
  // 与自带药互斥
  selfBroughtMedication.value = false;
  props.setField('entrustTypeEnum', ENTRUST_TYPE_SURGERY);
  // 手术默认临时 + 立即
  props.setField('therapyEnum', 'TEMPORARY');
  const immediate = defaultMedicationRateCode(medicationRateOptions.value, 'TEMPORARY');
  if (immediate) {
    props.setField('frequency', immediate);
  }
  // 正文留空；若刚从自带药模板切过来则清掉
  const cur = String(props.item.entrustContent ?? '').trim();
  if (!cur || cur.startsWith(SELF_BROUGHT_MED_TEMPLATE_PREFIX)) {
    props.setField('entrustContent', undefined);
  }
  void refreshAnesthesiaOptions();
}

/** 麻醉方式变更：仅写字段，不改正文 */
function onAnesthesiaMethodSelect(value: unknown) {
  const code = String(value ?? '').trim();
  props.setField('anesthesiaMethodCode', code || undefined);
}

/** 麻醉医师变更 */
function onAnesthetistSelect(value: unknown) {
  const id = String(value ?? '').trim();
  props.setField('anesthetistId', id || undefined);
}

/** 打开编辑卡：按落库类型回勾；无类型时回落正文前缀（兼容旧自带药） */
watch(
  isEntrustLine,
  (entrust) => {
    if (!entrust) {
      selfBroughtMedication.value = false;
      surgeryEntrust.value = false;
      return;
    }
    const type = String(props.item.entrustTypeEnum ?? '').trim();
    surgeryEntrust.value = type === ENTRUST_TYPE_SURGERY;
    if (type === ENTRUST_TYPE_SELF_BROUGHT_MED) {
      selfBroughtMedication.value = true;
    } else if (!type) {
      const cur = String(props.item.entrustContent ?? '').trim();
      selfBroughtMedication.value = cur.startsWith(SELF_BROUGHT_MED_TEMPLATE_PREFIX);
    } else {
      selfBroughtMedication.value = false;
    }
    if (surgeryEntrust.value) {
      void refreshAnesthesiaOptions();
    }
  },
  { immediate: true },
);

watch(
  () => String(props.encounterId ?? '').trim(),
  () => {
    if (surgeryEntrust.value) {
      void refreshAnesthesiaOptions();
    }
  },
);
</script>

<template>
  <div class="advice-product-form-root">
    <div class="product-info-row" :class="{ 'product-info-row--entrust': isEntrustLine }">
      <span class="meta-label product-info-label">{{ productInfoTitle }}:</span>
      <ElCheckbox
        v-if="isEntrustLine"
        class="entrust-self-med-checkbox"
        :model-value="selfBroughtMedication"
        :disabled="lockEntrustType"
        @update:model-value="onSelfBroughtMedicationChange"
      >
        自带药
      </ElCheckbox>
      <ElCheckbox
        v-if="isEntrustLine"
        class="entrust-surgery-checkbox"
        :model-value="surgeryEntrust"
        :disabled="lockEntrustType"
        @update:model-value="onSurgeryEntrustChange"
      >
        手术
      </ElCheckbox>
      <template v-if="!isEntrustLine">
        <span class="product-text">
          {{ item.selectedDrugName || '-' }}【{{ item.selectedDrugSpec || '-' }}】 单价：
          {{ formatUnitPriceYuan(item.selectedDrugPrice) }}
          <span v-if="item.chrgitmLvText" class="chrgitm-lv-text"
            >&nbsp;{{ item.chrgitmLvText }}</span
          >
        </span>
        <span class="product-total-amount">总金额：{{ formatMoneyStrYuan(calcTotalFee) }}</span>
      </template>
    </div>

    <div v-if="editorKind === 'DEVICE'" class="drug-form-row simple-row device-qty-form">
      <div class="field-item total-amount-item">
        <span class="meta-label">数量</span>
        <div class="total-amount-wrap device-qty-form__inputs">
          <ElInputNumber
            class="dose-qty-input simple-line-qty-primary"
            :model-value="item.totalAmount ?? undefined"
            :min="0"
            :controls="false"
            @update:model-value="
              (value: unknown) =>
                setField(
                  'totalAmount',
                  parseOptionalNumberInput(value) as AdviceDrugItem['totalAmount'],
                )
            "
          />
          <ElSelect
            v-if="deviceUnitOptions.length > 0"
            :model-value="item.totalAmountUnit"
            class="unit-select total-unit-select device-qty-form__unit"
            placeholder="单位"
            @update:model-value="
              (value: unknown) => setField('totalAmountUnit', String(value ?? ''))
            "
          >
            <ElOption
              v-for="opt in deviceUnitOptions"
              :key="opt.value"
              :label="opt.label"
              :value="opt.value"
            />
          </ElSelect>
          <ElInput
            v-else
            class="unit-input device-qty-form__unit"
            :model-value="item.totalAmountUnit"
            placeholder="单位"
            @update:model-value="(v: string) => setField('totalAmountUnit', v)"
          />
        </div>
      </div>
    </div>

    <div
      v-else
      class="drug-form-row simple-row service-form-row"
      :class="{ 'service-form-row--entrust': isEntrustLine }"
    >
      <div v-if="!isEntrustLine" class="field-item service-qty-item">
        <span class="meta-label">数量</span>
        <div class="dose-num-with-unit">
          <ElInputNumber
            class="dose-qty-input simple-line-qty-primary"
            :model-value="item.serviceQuantity ?? undefined"
            :min="0"
            :controls="false"
            @update:model-value="
              (value: unknown) =>
                setField(
                  'serviceQuantity',
                  parseOptionalNumberInput(value) as AdviceDrugItem['serviceQuantity'],
                )
            "
          />
          <span class="dose-unit-tail" :title="serviceUnitLabel">{{ serviceUnitLabel }}</span>
        </div>
      </div>
      <div class="field-item">
        <span class="meta-label">频次</span>
        <ElSelect
          :model-value="item.frequency"
          filterable
          placeholder="请选择频次"
          @update:model-value="(value: unknown) => setField('frequency', String(value ?? ''))"
        >
          <ElOption
            v-for="opt in visibleMedicationRateOptions"
            :key="String(opt.value ?? '')"
            :label="String(opt.label ?? opt.value ?? '')"
            :value="String(opt.value ?? '')"
          />
        </ElSelect>
      </div>
      <div v-if="!isEntrustLine && !hideServiceExecutionCount" class="field-item">
        <span class="meta-label">执行次数</span>
        <ElInputNumber
          class="dose-qty-input simple-line-qty-primary"
          :model-value="item.totalAmount ?? undefined"
          :min="0"
          :controls="false"
          @update:model-value="
            (value: unknown) =>
              setField(
                'totalAmount',
                parseOptionalNumberInput(value) as AdviceDrugItem['totalAmount'],
              )
          "
        />
      </div>
      <div v-if="showServiceUrgentCheckbox" class="field-item urgent-field">
        <ElCheckbox
          :model-value="item.priorityEnum === SERVICE_REQUEST_PRIORITY_EM"
          @update:model-value="
            (checked: boolean | string | number) =>
              setField('priorityEnum', checked ? SERVICE_REQUEST_PRIORITY_EM : '')
          "
        >
          急
        </ElCheckbox>
      </div>
      <div v-if="!isEntrustLine" class="field-item perform-org-item">
        <span class="meta-label">执行科室</span>
        <ElSelect
          :model-value="item.performOrgId || undefined"
          filterable
          clearable
          :loading="serviceExecutionOrgLoading"
          placeholder="请选择执行科室"
          @update:model-value="onPerformOrgSelect"
        >
          <ElOption
            v-for="opt in performOrgSelectOptions"
            :key="opt.value"
            :label="opt.label"
            :value="opt.value"
          />
        </ElSelect>
      </div>
    </div>

    <div v-if="isEntrustLine && surgeryEntrust" class="drug-form-row simple-row surgery-anesth-row">
      <div class="field-item">
        <span class="meta-label">麻醉医师</span>
        <ElSelect
          :model-value="item.anesthetistId || undefined"
          filterable
          clearable
          :loading="anesthOptionsLoading"
          placeholder="请选择麻醉医师（姓名/拼音）"
          :filter-method="filterAnesthetistOptions"
          @visible-change="onAnesthetistSelectVisibleChange"
          @update:model-value="onAnesthetistSelect"
        >
          <ElOption
            v-for="opt in displayedAnesthetistOptions"
            :key="String(opt.value ?? '')"
            :label="String(opt.label ?? opt.value ?? '')"
            :value="String(opt.value ?? '')"
          />
        </ElSelect>
      </div>
      <div class="field-item">
        <span class="meta-label">麻醉方式</span>
        <ElSelect
          :model-value="item.anesthesiaMethodCode || undefined"
          filterable
          clearable
          :loading="anesthOptionsLoading"
          placeholder="请选择麻醉方式"
          @update:model-value="onAnesthesiaMethodSelect"
        >
          <ElOption
            v-for="opt in anesthesiaMethodOptions"
            :key="String(opt.value ?? '')"
            :label="String(opt.label ?? opt.value ?? '')"
            :value="String(opt.value ?? '')"
          />
        </ElSelect>
      </div>
    </div>

    <div v-if="isEntrustLine" class="entrust-content-row">
      <div class="field-item entrust-content-item">
        <span class="meta-label">嘱托内容</span>
        <ElInput
          type="textarea"
          :rows="4"
          maxlength="500"
          show-word-limit
          placeholder="请输入嘱托内容（必填）；勾选「自带药」可带入模板"
          :model-value="item.entrustContent ?? ''"
          @update:model-value="
            (v: string) => setField('entrustContent', String(v ?? '') || undefined)
          "
        />
      </div>
    </div>
    <div v-else class="drug-form-row remark-row">
      <div class="field-item remark-item">
        <span class="meta-label">备注</span>
        <ElInput
          clearable
          maxlength="200"
          show-word-limit
          placeholder="选填，护士站随医嘱显示"
          :model-value="item.remark ?? ''"
          @update:model-value="(v: string) => setField('remark', String(v ?? '') || undefined)"
        />
      </div>
    </div>
  </div>
</template>

<style scoped>
.advice-product-form-root {
  width: 100%;
  min-width: 0;
  box-sizing: border-box;
}

/* 仅耗材「数量+单位」行：限制整行宽度 + 收窄单位控件；上方信息区保持默认样式 */
.device-qty-form {
  max-width: 300px;
  width: fit-content;
}

.device-qty-form__inputs :deep(.dose-qty-input) {
  width: 80px;
  max-width: 80px;
  flex: 0 0 80px;
}

.device-qty-form__unit {
  width: 72px !important;
  min-width: 56px;
  max-width: 80px;
  flex: 0 0 72px;
}

.product-info-row {
  margin-bottom: 10px;
  display: flex;
  align-items: center;
  gap: 12px;
  border-bottom: 1px dashed #dbeafe;
  padding-bottom: 8px;
  width: 100%;
  min-width: 0;
  box-sizing: border-box;
}

.product-info-label {
  font-size: 16px;
  font-weight: 700;
}

.product-info-row--entrust {
  border-bottom: none;
  padding-bottom: 0;
  margin-bottom: 8px;
}

.entrust-self-med-checkbox,
.entrust-surgery-checkbox {
  margin-left: 4px;
}

.entrust-self-med-checkbox :deep(.el-checkbox__label),
.entrust-surgery-checkbox :deep(.el-checkbox__label) {
  color: var(--el-text-color-regular);
  font-size: 14px;
  font-weight: 400;
}

.surgery-anesth-row {
  margin-top: 8px;
}

.product-text {
  color: #1f2937;
  font-size: 16px;
  font-weight: 700;
  flex: 1;
  min-width: 0;
}

/* 医保等级：仅展示甲/乙/自费等文案，醒目区分于品名单价 */
.chrgitm-lv-text {
  color: var(--el-color-warning);
  font-weight: 700;
}

.meta-label {
  color: #4b5563;
  font-size: 12px;
  white-space: nowrap;
}

/* 须写在 .meta-label 之后，避免被灰色 12px 覆盖；与单价（.product-text）一致 */
.product-info-row--entrust .meta-label.product-info-label {
  color: #1f2937;
  font-size: 16px;
  font-weight: 700;
}

.field-item > .meta-label {
  width: 72px;
  color: var(--el-text-color-regular);
  font-size: 14px;
  line-height: 32px;
  text-align: right;
  padding-right: 8px;
}

.field-item > .meta-label::after {
  content: ':';
  margin-left: 2px;
}

.product-total-amount {
  color: #0f766e;
  font-size: 14px;
  font-weight: 700;
  flex-shrink: 0;
  white-space: nowrap;
}

.drug-form-row {
  display: grid;
  align-items: end;
  width: fit-content;
  max-width: 100%;
}

.simple-row {
  grid-template-columns: minmax(220px, auto) minmax(240px, 1fr);
  gap: 10px 14px;
}

.service-form-row {
  grid-template-columns: minmax(120px, auto) minmax(200px, 1fr) minmax(160px, auto) minmax(
      240px,
      1fr
    );
}

.service-form-row--entrust {
  grid-template-columns: minmax(240px, 320px);
}

.remark-row {
  grid-template-columns: minmax(280px, 1fr);
  gap: 10px;
  margin-top: 10px;
  width: 100%;
}

.remark-item {
  grid-template-columns: auto minmax(0, 1fr);
}

.device-qty-form.simple-row {
  grid-template-columns: 1fr;
}

.field-item {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr);
  align-items: center;
  column-gap: 8px;
  min-width: 0;
}

.field-item :deep(.el-select),
.field-item :deep(.el-input-number) {
  width: 100%;
}

.service-qty-item :deep(.el-input-number) {
  width: auto;
}

.dose-num-with-unit {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  flex-shrink: 0;
  min-width: 0;
}

.dose-num-with-unit :deep(.dose-qty-input) {
  width: 86px;
  max-width: 86px;
  flex: 0 0 86px;
}

.dose-unit-tail {
  color: var(--el-text-color-secondary);
  font-size: 14px;
  line-height: var(--el-component-size, 32px);
  user-select: none;
  white-space: nowrap;
  max-width: 4.5em;
  overflow: hidden;
  text-overflow: ellipsis;
}

.total-amount-wrap {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.total-amount-wrap :deep(.dose-qty-input) {
  width: 86px;
  max-width: 86px;
  flex: 0 0 86px;
}

.total-amount-wrap .total-unit-select,
.total-amount-wrap .unit-input {
  width: 120px;
  min-width: 72px;
  max-width: 160px;
  flex: 0 1 120px;
}

.perform-org-item {
  grid-column: 1 / -1;
}

.entrust-content-row {
  margin-top: 10px;
  width: 100%;
  min-width: 0;
}

.entrust-content-item {
  width: 100%;
  grid-template-columns: auto minmax(0, 1fr);
}

.entrust-content-item :deep(.el-textarea) {
  width: 100%;
}

@media (min-width: 900px) {
  .perform-org-item {
    grid-column: auto;
  }
}
</style>
