/**
 * 门诊医生站「日志」Tab：加载/保存/院点可见必填。
 */
import type { OutpatientLogDetailDto } from '#/api/doctor-station/outpatient-log.types';
import type { ApiOptionItem } from '#/types/api-response';
import type { OutpatientLogFieldKey, OutpatientLogFormState } from '../outpatient-log.types';

import { computed, reactive, ref } from 'vue';

import { ElMessage } from 'element-plus';

import {
  httpGetOutpatientLog,
  httpSaveOutpatientLog,
} from '#/api/doctor-station/outpatient-log.http';
import { patientInitApi } from '#/api/basic/patient';
import { formatInsutypeCashierLabel } from '#/chs/constants/reconciliation';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';
import { resolveRequestErrorMessage } from '#/utils/http/resolve-request-error-message';

import {
  OUTPATIENT_LOG_VISIBLE_FIELD_KEYS,
  resolveOutpatientLogVisibleFields,
} from '../outpatient-log-fields.config';
import {
  OUTPATIENT_LOG_FIRST_VISIT,
  OUTPATIENT_LOG_FOLLOW_UP,
} from '../outpatient-log.types';

/**
 * 初复诊码归一：接口可能只带回文案，或码与单选不一致。
 *
 * @param firstEnum 码 1/0
 * @param firstEnumText 初诊/复诊
 */
function normalizeFirstEnum(firstEnum?: string | null, firstEnumText?: string | null): string {
  const code = String(firstEnum ?? '').trim();
  if (code === OUTPATIENT_LOG_FIRST_VISIT || code === OUTPATIENT_LOG_FOLLOW_UP) {
    return code;
  }
  const text = String(firstEnumText ?? '').trim();
  if (text.includes('复诊')) {
    return OUTPATIENT_LOG_FOLLOW_UP;
  }
  if (text.includes('初诊')) {
    return OUTPATIENT_LOG_FIRST_VISIT;
  }
  return '';
}

/** 构造空表单（未选患者或加载失败回落） */
function emptyForm(): OutpatientLogFormState {
  return {
    encounterId: '',
    patientId: '',
    visitDate: '',
    patientName: '',
    genderEnum: '',
    ageText: '',
    birthDate: '',
    idCard: '',
    prfsEnum: '',
    populationCategoryText: '',
    address: '',
    phone: '',
    onsetText: '',
    firstEnum: '',
    preliminaryDiagnosis: '',
    conditionDefinitionId: '',
    treatmentMethod: '',
    healthGuidance: '',
    doctorName: '',
  };
}

/** 接口详情 → 表单状态（雪花 ID 保持字符串） */
function detailToForm(detail: OutpatientLogDetailDto | undefined | null): OutpatientLogFormState {
  const d = detail ?? {};
  const onsetText = String(d.onsetText ?? '').trim();
  // 人群分类：优先收银短标（310→职工医保），避免页面只显示码
  const rawPopulation = String(d.populationCategoryText ?? '').trim();
  const populationCategoryText =
    formatInsutypeCashierLabel(d.insutype) ||
    formatInsutypeCashierLabel(rawPopulation) ||
    rawPopulation;
  return {
    encounterId: String(d.encounterId ?? '').trim(),
    patientId: String(d.patientId ?? '').trim(),
    visitDate: String(d.visitDate ?? '').trim(),
    patientName: String(d.patientName ?? '').trim(),
    genderEnum: String(d.genderEnum ?? '').trim(),
    ageText: String(d.ageText ?? '').trim(),
    birthDate: String(d.birthDate ?? '').trim(),
    idCard: String(d.idCard ?? '').trim(),
    prfsEnum: String(d.prfsEnum ?? '').trim(),
    populationCategoryText,
    address: String(d.address ?? '').trim(),
    phone: String(d.phone ?? '').trim(),
    onsetText,
    firstEnum: normalizeFirstEnum(d.firstEnum, d.firstEnumText),
    preliminaryDiagnosis: String(d.preliminaryDiagnosis ?? '').trim(),
    conditionDefinitionId: String(d.conditionDefinitionId ?? '').trim(),
    treatmentMethod: String(d.treatmentMethod ?? '').trim(),
    healthGuidance: String(d.healthGuidance ?? '').trim(),
    doctorName: String(d.doctorName ?? '').trim(),
  };
}

export function useOutpatientLogTab(getContext: () => {
  encounterId: string;
  patientId: string;
}) {
  const form = reactive<OutpatientLogFormState>(emptyForm());
  const loading = ref(false);
  const saving = ref(false);
  const genderOptions = ref<ApiOptionItem[]>([]);
  const occupationOptions = ref<ApiOptionItem[]>([]);
  const optionsLoaded = ref(false);

  /** 须 `#/` 导入字段 config，院点 overrides 才能生效 */
  const visibleFields = computed(() => resolveOutpatientLogVisibleFields());

  /**
   * 本期不强制可编辑项必填（院点/默认全集均同）：只提交空列表，服务端不拦。
   * 自动带出字段本就不在必填键内。
   */
  const requiredFieldKeys = computed(() => [] as OutpatientLogFieldKey[]);

  const visibleKeySet = computed(() => new Set(OUTPATIENT_LOG_VISIBLE_FIELD_KEYS));

  /** 当前院点是否展示该字段 */
  function isFieldVisible(key: OutpatientLogFieldKey) {
    return visibleKeySet.value.has(key);
  }

  const contextReady = computed(() => {
    const ctx = getContext();
    return Boolean(ctx.encounterId?.trim()) && Boolean(ctx.patientId?.trim());
  });

  /** 懒加载性别/职业下拉（失败不阻断表单） */
  async function ensureOptions() {
    if (optionsLoaded.value) return;
    try {
      const init = await patientInitApi();
      genderOptions.value = [...(init?.sex ?? [])];
      occupationOptions.value = [...(init?.occupationType ?? [])];
      optionsLoaded.value = true;
    } catch {
      // 下拉失败不阻断表单；性别可空选
      optionsLoaded.value = true;
    }
  }

  /** 进入 Tab / 换患者 / 工具栏刷新 */
  async function reload() {
    await ensureOptions();
    const ctx = getContext();
    const encounterId = preserveApiIdForRequest(ctx.encounterId) ?? '';
    const patientId = preserveApiIdForRequest(ctx.patientId) ?? '';
    if (!encounterId || !patientId) {
      Object.assign(form, emptyForm());
      return;
    }
    loading.value = true;
    try {
      const res = await httpGetOutpatientLog({ encounterId, patientId });
      Object.assign(form, detailToForm(res?.detail));
      // 上下文 ID 以入参为准，避免后端漏回写
      form.encounterId = encounterId;
      form.patientId = patientId;
    } catch (error) {
      Object.assign(form, emptyForm());
      form.encounterId = encounterId;
      form.patientId = patientId;
      ElMessage.error(resolveRequestErrorMessage(error, '日志加载失败'));
    } finally {
      loading.value = false;
    }
  }

  /** 本地校验：本期不拦空可编辑项；仅校验已选初复诊码合法 */
  function validateRequired(): string | null {
    if (
      form.firstEnum &&
      form.firstEnum !== OUTPATIENT_LOG_FIRST_VISIT &&
      form.firstEnum !== OUTPATIENT_LOG_FOLLOW_UP
    ) {
      return '初诊/复诊取值无效';
    }
    return null;
  }

  /** 保存日志：校验 → 提交可写字段（扩展文本空串可清空）→ 回填详情 */
  async function save() {
    if (!contextReady.value) {
      ElMessage.warning('请先选择患者');
      return;
    }
    // 门诊日志不产生收费项，不过 BR-DOR-012
    const validateMsg = validateRequired();
    if (validateMsg) {
      ElMessage.warning(validateMsg);
      return;
    }
    const encounterId = preserveApiIdForRequest(form.encounterId) ?? '';
    const patientId = preserveApiIdForRequest(form.patientId) ?? '';
    if (!encounterId || !patientId) {
      ElMessage.warning('请先选择患者');
      return;
    }
    saving.value = true;
    try {
      const res = await httpSaveOutpatientLog({
        encounterId,
        patientId,
        requiredFieldKeys: requiredFieldKeys.value,
        // 人口学始终传（含空串）：后端非 null 叠写可清空；勿用 undefined，否则清完保存仍保留旧值
        patientName: form.patientName.trim(),
        genderEnum: form.genderEnum.trim(),
        birthDate: form.birthDate.trim(),
        idCard: form.idCard.trim(),
        prfsEnum: form.prfsEnum.trim(),
        address: form.address.trim(),
        phone: form.phone.trim(),
        // 扩展三字段始终传（含空串），后端非 null 叠写可清空
        onsetText: form.onsetText.trim(),
        // 初复诊空=本请求不改码；有值才覆盖
        firstEnum: form.firstEnum.trim() || undefined,
        // 初步诊断只读展示本诊全部诊断；改诊断走诊断录入，本保存不回写诊断
        treatmentMethod: form.treatmentMethod.trim(),
        healthGuidance: form.healthGuidance.trim(),
      });
      Object.assign(form, detailToForm(res?.detail));
      form.encounterId = encounterId;
      form.patientId = patientId;
      ElMessage.success('日志已保存');
    } catch (error) {
      ElMessage.error(resolveRequestErrorMessage(error, '日志保存失败'));
    } finally {
      saving.value = false;
    }
  }

  /** 日期控件写入发病日期文本（仍可手改） */
  function applyOnsetDate(ymd: string | null) {
    if (ymd) {
      form.onsetText = ymd;
    }
  }

  return {
    form,
    loading,
    saving,
    genderOptions,
    occupationOptions,
    visibleFields,
    requiredFieldKeys,
    contextReady,
    isFieldVisible,
    reload,
    save,
    applyOnsetDate,
    OUTPATIENT_LOG_FIRST_VISIT,
    OUTPATIENT_LOG_FOLLOW_UP,
  };
}
