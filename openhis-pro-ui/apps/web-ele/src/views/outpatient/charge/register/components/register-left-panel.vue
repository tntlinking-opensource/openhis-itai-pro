<script setup lang="ts">
import type {
  ChargeItemPreviewDto,
  PatientItemDto,
  PreRegisterSettlementResult,
  RegisterConfirmDetail,
  RegisterFormAreaExpose,
  RegisterSlotSelectionPayload,
} from '../services';

import type { BookingEntityId } from '#/api/booking/booking-id';
import type { RegisterContractMatchDto } from '#/api/outpatient-registration';

import { computed, nextTick, ref, watch } from 'vue';

import { useLocalStorage } from '@vueuse/core';
import { Refresh } from '@element-plus/icons-vue';
import { todayLocalDateIso } from '#/api/booking/booking-constants';
import { toBookingId } from '#/api/booking/booking-id';
import { ElButton, ElCheckbox, ElMessage, ElMessageBox } from 'element-plus';
import { useRegisterBookingMode } from '../composables/use-register-booking-mode';
import { useRegisterPatientIdentity } from '../composables/use-register-patient-identity';
import {
  CHARGE_TYPE_CATEGORY,
  enrichInsuranceBenefitPreview,
  isCrossProvinceInsuplc,
  isInsuranceContractCategory,
  isSelfPayContractCategory,
  isWorkInjuryContractCategory,
  toInsuranceBenefitDisplay,
  toStudentBenefitDisplay,
} from '../services/register-benefit.service';
import { mergeRefreshIntoPreSettlement } from '../services/register-insurance-refresh.utils';
import { runWorkInjuryRegister9102 } from '#/chs/work-injury/use-work-injury-register';
import { httpWorkInjuryLoadEncounterContext } from '#/chs/work-injury/work-injury.http';
import {
  hasTrailingDeviceDigitSuffix,
  PATIENT_IDENTITY_SOURCE_LABEL,
} from '../services/register-patient-identity.service';
import {
  pageRegisterPatientsForSelect,
  preRegisterSettlement,
  refreshRegisterFeeInsurancePreSettle,
} from '../services/register.service';
import { useRegisterBenefit } from '../services/use-register-benefit';
import DailySlotPanel from './daily-slot-panel.vue';
import RegisterConfirmDialog from './register-confirm-dialog.vue';
import RegisterFormArea from './register-form-area.vue';
import RegisterTopToolbar from './register-top-toolbar.vue';

defineOptions({
  name: 'RegisterLeftPanel',
});

const emit = defineEmits<{
  departmentChange: [organizationId: string];
  doctorChange: [practitionerId: string];
  registerCancelled: [];
  registerSuccess: [];
  serviceTypeChange: [serviceTypeId: string];
}>();

const { bookingEnabled } = useRegisterBookingMode();
const showSlotPanel = computed(() => bookingEnabled.value);

const SLOT_WEEKDAY_LABELS = ['周日', '周一', '周二', '周三', '周四', '周五', '周六'];

const slotTodayDateLabel = computed(() => {
  const date = todayLocalDateIso();
  const parsed = new Date(`${date}T12:00:00`);
  const weekday = Number.isNaN(parsed.getTime()) ? '' : SLOT_WEEKDAY_LABELS[parsed.getDay()];
  return weekday ? `${date} ${weekday}` : date;
});

function handleSlotPanelRefresh() {
  void slotPanelRef.value?.refresh();
}
const registerFormAreaRef = ref<null | RegisterFormAreaExpose>(null);
const confirmDialogRef = ref<InstanceType<typeof RegisterConfirmDialog> | null>(null);
const slotPanelRef = ref<null | { refresh: () => Promise<void> }>(null);

const {
  benefitSyncing,
  treatmentSyncing,
  lastContractMatch,
  lastYbPreview,
  lastYbCardInfo,
  lastYbCardSn,
  lastYbCertno,
  lastYbPsnName,
  lastYbIssuingAreaCode,
  lastYbMediumType,
  lastYbCredentialReadAt,
  lastYbPsnNo,
  resetBenefitPreviewCache,
  resetBenefitState,
  resolveBenefitRequirement,
  applyInsuranceSnapshot,
  fillInsurancePatientNameIfEmpty,
  syncInsuranceBenefit,
  syncStudentBenefit,
} = useRegisterBenefit();

function buildInsuranceBenefitDisplay(
  preview: import('#/api/outpatient-registration').YbRegisterBenefitPreviewDto,
  patientFallback?: {
    patientBirthday?: string;
    patientGender?: string;
    patientIdCard?: string;
    patientName?: string;
  },
) {
  const enriched = enrichInsuranceBenefitPreview(preview, patientFallback);
  return toInsuranceBenefitDisplay(enriched, lastYbCardInfo.value, 0, {
    fallbackCertno: lastYbCertno.value || patientFallback?.patientIdCard,
    fallbackPsnName: patientFallback?.patientName,
    mediumType: lastYbMediumType.value,
  });
}

async function buildPatientBenefitFallback() {
  const area = registerFormAreaRef.value;
  if (!area) {
    return undefined;
  }
  const values = await area.getSubmitValues();
  return {
    patientBirthday: String(values.patientBirthday ?? '').trim() || undefined,
    patientGender: String(values.patientGender ?? '').trim() || undefined,
    patientIdCard: String(values.patientIdCard ?? '').trim() || undefined,
    patientName: String(values.patientName ?? '').trim() || undefined,
  };
}

function buildBenefitRefreshContext(contractId?: string) {
  return {
    contractId: contractId?.trim() || undefined,
    ybCardInfo: lastYbCardInfo.value || undefined,
    ybCardSn: lastYbCardSn.value || undefined,
    ybCertno: lastYbCertno.value || undefined,
    ybMediumType: lastYbMediumType.value || undefined,
    ybPsnName: lastYbPsnName.value || undefined,
  };
}

/** 已选患者档案 ID（提交/待遇/历史用，与搜索框解耦） */
const selectedPatientId = ref('');
/** 患者搜索下拉的 v-model；选中回填后立即清空，避免还要手动清 */
const patientSearchId = ref('');
const selectedPatientLabel = ref('');
const selectedSlotId = ref('');
/** 省/市医保下是否用医保支付挂号费；浏览器 localStorage 记住上次选择。勾上后预结算固定允许个账（能统筹则统筹，否则扣个账）。 */
const useYbRegisterFee = useLocalStorage('outpatient-register:use-yb-register-fee', false);
const currentContractCategory = ref('');
const patientSelectColumns = [
  { prop: 'patientBusNo', label: '病历号', width: 120 },
  { prop: 'name', label: '姓名', width: 100 },
  { prop: 'genderText', label: '性别', width: 72 },
  { prop: 'birthDate', label: '出生日期', width: 112 },
  { prop: 'age', label: '年龄', width: 64 },
  { prop: 'phoneMasked', label: '联系电话', width: 140 },
  { prop: 'idCardNoMasked', label: '身份证号', width: 190 },
];

const patientRowById = ref<Record<string, PatientItemDto>>({});
const loading = ref(false);

const slotOrganizationId = ref<BookingEntityId | undefined>();
const slotPractitionerId = ref<BookingEntityId | undefined>();
const slotHealthcareServiceId = ref<BookingEntityId | undefined>();

const isInsuranceRegister = computed(() =>
  isInsuranceContractCategory(currentContractCategory.value),
);

const isWorkInjuryRegister = computed(() =>
  isWorkInjuryContractCategory(currentContractCategory.value),
);

/** 当前费用性质 id，供跨省挂号费按合同就医地判定。 */
const currentContractId = ref('');

/** 读卡/匹配得到的参保地，供跨省挂号费门禁。 */
const currentInsuplcAdmdvs = computed(
  () => lastYbPreview.value?.insuplcAdmdvs || lastContractMatch.value?.patientInsuplcAdmdvs || '',
);

/** 当前合同就医地：优先待遇区 areaHint，否则合同 profile。 */
const currentMdtrtareaAdmdvs = computed(() => {
  const fromHint = lastYbPreview.value?.areaHint?.mdtrtareaAdmdvs;
  if (fromHint) {
    return fromHint;
  }
  const contractId = currentContractId.value;
  if (!contractId) {
    return '';
  }
  return registerFormAreaRef.value?.getContractTreatmentAreaCode(contractId) ?? '';
});

/**
 * 跨省参保（相对合同就医地）：强制挂号费自费，勾选灰掉。
 * 优先用后端 areaHint.areaKind；无提示时再比参保地/就医地前两位。
 */
const isCrossProvinceRegisterFee = computed(() => {
  if (!isInsuranceRegister.value) {
    return false;
  }
  const areaKind = lastYbPreview.value?.areaHint?.areaKind;
  if (areaKind === 'CROSS_PROVINCE') {
    return true;
  }
  if (areaKind === 'LOCAL' || areaKind === 'IN_PROVINCE' || areaKind === 'UNKNOWN') {
    return false;
  }
  return isCrossProvinceInsuplc(currentInsuplcAdmdvs.value, currentMdtrtareaAdmdvs.value);
});

watch(
  isCrossProvinceRegisterFee,
  (cross) => {
    if (cross) {
      useYbRegisterFee.value = false;
    }
  },
  { immediate: true },
);

/** 工伤预结算后保留 encounter/contract，供待遇区与确认框 2301 入口。 */
const workInjuryPreEncounterId = ref<string | number | undefined>(undefined);
const workInjuryPreContractId = ref<string | number | undefined>(undefined);
/** 工伤待遇预查序号：切换费用性质时作废进行中的回写。 */
let workInjuryBenefitProbeSeq = 0;

function clearWorkInjuryPreContext() {
  workInjuryPreEncounterId.value = undefined;
  workInjuryPreContractId.value = undefined;
}

function handleContractCategoryChange(category: string) {
  workInjuryBenefitProbeSeq += 1;
  benefitSyncing.value = false;

  // 工伤：允许直接选「工伤保险」，待遇区经 Win 做工伤 1101→9102（不必先省医保读卡）
  resetBenefitPreviewCache();
  registerFormAreaRef.value?.clearBenefitPreview();
  clearWorkInjuryPreContext();
  currentContractCategory.value = category;
  void (async () => {
    await syncBenefitPreview();
  })();
}

/**
 * 待遇区改选参保行后，预结算和确认弹窗都用这一条险种，而不是 1101 默认的第一条。
 */
function handleInsuSelect(payload: { insuplcAdmdvs?: string; insutype: string }) {
  const preview = lastYbPreview.value;
  const insutype = payload.insutype?.trim() ?? '';
  // 尚未读卡时没有人员预览，不能改险种
  if (!preview || !insutype) {
    return;
  }
  preview.insutype = insutype;
  const admdvs = payload.insuplcAdmdvs?.trim() ?? '';
  // 选中行带了参保地才覆盖，避免空串冲掉 1101 区划
  if (admdvs) {
    preview.insuplcAdmdvs = admdvs;
  }
}

async function syncBenefitPreview(options?: { autoApplyRecommend?: boolean }) {
  const area = registerFormAreaRef.value;
  if (!area) {
    return;
  }
  await refreshContractCategoryFromForm();
  const values = await area.getSubmitValues();
  let contractId = String(values.contractId ?? '').trim();
  let requirement = resolveBenefitRequirement(currentContractCategory.value);
  // 读卡后：空或自费 → 自动切医保费用性质再 1101；已选工伤/公费不覆盖
  if (!requirement && lastYbCardInfo.value) {
    const bootstrapId = lastYbIssuingAreaCode.value
      ? area.findBootstrapInsuranceContractIdByInsuplc(lastYbIssuingAreaCode.value)
      : area.findBootstrapInsuranceContractId();
    if (bootstrapId) {
      contractId = bootstrapId;
      requirement = 'INSURANCE';
      const formContractId = String(values.contractId ?? '').trim();
      const canAutoSwitch =
        !formContractId || isSelfPayContractCategory(currentContractCategory.value);
      if (canAutoSwitch && formContractId !== bootstrapId) {
        await area.applyContractId(bootstrapId, { emitChange: false });
        currentContractId.value = bootstrapId;
        currentContractCategory.value = area.getContractCategory(bootstrapId) ?? '';
        const label = area.getContractLabel(bootstrapId)?.trim();
        ElMessage.success(label ? `已切换费用性质为：${label}` : '已切换为医保费用性质');
      }
    }
  }
  if (!contractId) {
    if (lastYbCardInfo.value) {
      ElMessage.warning('请先选择医保类费用性质，以便拉取待遇信息');
    }
    return;
  }
  if (requirement === 'INSURANCE') {
    const applyInsurancePreview = async (
      preview: import('#/api/outpatient-registration').YbRegisterBenefitPreviewDto,
      contractMatch?: import('#/api/outpatient-registration').RegisterContractMatchDto | null,
    ) => {
      const patientFallback = await buildPatientBenefitFallback();
      const enrichedPreview = enrichInsuranceBenefitPreview(preview, patientFallback);
      area.applyBenefitPreview(
        buildInsuranceBenefitDisplay(enrichedPreview, patientFallback),
        enrichedPreview,
        buildBenefitRefreshContext(contractId),
      );
      if (contractMatch !== undefined) {
        area.applyContractMatch(contractMatch ?? lastContractMatch.value);
      }
    };
    const result = await syncInsuranceBenefit({
      contractBusNo: area.getContractBusNo(contractId),
      contractId,
      patientId: selectedPatientId.value || undefined,
      onTreatmentReady: async (preview) => {
        await applyInsurancePreview(preview);
      },
    });
    if (result?.preview) {
      await applyInsurancePreview(result.preview, result.contractMatch ?? lastContractMatch.value);
      // 身份证读卡可能未带回姓名，或主档/表单姓名被外设楔入脏后缀：用 1101 干净姓名纠偏
      const psnName = String(result.preview.psnName ?? '').trim();
      if (psnName) {
        const current = await area.getSubmitValues();
        const curName = String(current.patientName ?? '').trim();
        if (!curName || hasTrailingDeviceDigitSuffix(curName)) {
          area.applyPatientRecord(
            {
              patientAge: String(current.medicalInsuranceNo ?? ''),
              patientBirthday: String(current.patientBirthday ?? ''),
              patientGender: String(current.patientGender ?? ''),
              patientIdCard: String(current.patientIdCard ?? ''),
              patientName: psnName,
              patientPhone: String(current.patientPhone ?? ''),
              // 不传 patientAddress：保留读卡已写入的地址默认值
            },
            { rebind: false },
          );
        }
      }
      if (options?.autoApplyRecommend) {
        await maybeApplyResolvedOrRecommendedContract(result.preview, result.contractMatch, true);
      }
    }
    return;
  }
  if (requirement === 'STUDENT' && selectedPatientId.value) {
    const student = await syncStudentBenefit({
      contractId,
      patientId: selectedPatientId.value,
    });
    if (student?.record) {
      area.applyBenefitPreview(toStudentBenefitDisplay(student.record, student.eligibility));
    }
    return;
  }
  if (requirement === 'WORK_INJURY') {
    // 直接选工伤：经 Win 工伤 1101→9102 预查（不依赖省医保读卡）
    const probeSeq = ++workInjuryBenefitProbeSeq;
    area.applyBenefitPreview({
      kind: 'WORK_INJURY',
      eligibilityMessage: '正在查询工伤备案…',
      workInjury: { statusLabel: '查询中' },
    });
    benefitSyncing.value = true;
    try {
      const { probeWorkInjuryFilingViaWin } = await import(
        '#/chs/work-injury/probe-work-injury-filing'
      );
      const { isWorkInjuryPluginOnline } = await import('#/chs/work-injury/work-injury-plugin');
      if (!(await isWorkInjuryPluginOnline())) {
        if (probeSeq !== workInjuryBenefitProbeSeq) {
          return;
        }
        area.applyBenefitPreview({
          kind: 'WORK_INJURY',
          eligibilityMessage: '请先启动 Zxplat.Win 后再查询工伤备案',
          workInjury: {
            errorMessage: '请先启动 Zxplat.Win 后再查询工伤备案',
            statusLabel: '查询失败',
          },
        });
        ElMessage.warning('请先启动 Zxplat.Win 后再查询工伤备案');
        return;
      }
      const result = await probeWorkInjuryFilingViaWin();
      if (probeSeq !== workInjuryBenefitProbeSeq) {
        return;
      }
      const validCount = result.rows.length;
      const statusLabel = result.hasValidFiling
        ? `审批 ${validCount} 条`
        : result.psnNo
          ? '暂无审批（须备案后才能完成挂号）'
          : '未查询';
      area.applyBenefitPreview({
        kind: 'WORK_INJURY',
        eligibilityMessage: statusLabel,
        psnName: result.psnName,
        psnNo: result.psnNo,
        workInjury: {
          hasValidFiling: result.hasValidFiling,
          injureAffirmId: result.injureAffirmId,
          psnName: result.psnName,
          psnNo: result.psnNo,
          rows: result.rows,
          statusLabel,
        },
      });
      // 工伤 1101 回写患者信息（空/未知则补全；优先平台字段，其次身份证解析）
      {
        const current = await area.getSubmitValues();
        const certno = String(result.certno ?? current.patientIdCard ?? '').trim();
        const { parseChineseIdCard18, calcAgeFromBirthDate } = await import(
          '#/utils/format/id-card-cn'
        );
        const fromId = certno ? parseChineseIdCard18(certno) : null;
        const curBirthday = String(current.patientBirthday ?? '').trim();
        const curGender = String(current.patientGender ?? '').trim();
        const curAge = String(current.medicalInsuranceNo ?? '').trim();
        const curPhone = String(current.patientPhone ?? '').trim();
        const curName = String(current.patientName ?? '').trim();
        const birthDate = result.birthDate || fromId?.birthDate || curBirthday;
        const genderCode =
          result.genderCode ||
          fromId?.genderCode ||
          (curGender && curGender !== 'UNKNOWN' ? curGender : '');
        const age = result.age || (birthDate ? calcAgeFromBirthDate(birthDate) : '') || curAge;
        const phone = result.phone || curPhone;
        const name = result.psnName || curName;
        if (result.psnNo || name || birthDate || genderCode || age || phone || certno) {
          area.applyPatientRecord(
            {
              patientAge: age,
              patientBirthday: birthDate,
              patientGender: genderCode || curGender,
              patientIdCard: certno || String(current.patientIdCard ?? ''),
              patientName: name,
              patientPhone: phone,
            },
            { rebind: false },
          );
        }
      }
      if (!result.hasValidFiling && result.psnNo) {
        ElMessage.warning('暂无有效工伤备案：点「确认挂号」后系统会引导备案，未备案不能完成挂号');
      }
    } catch (error) {
      if (probeSeq !== workInjuryBenefitProbeSeq) {
        return;
      }
      const detail = error instanceof Error ? error.message : '查询失败';
      area.applyBenefitPreview({
        kind: 'WORK_INJURY',
        eligibilityMessage: detail,
        workInjury: {
          errorMessage: detail,
          statusLabel: '查询失败',
        },
      });
      ElMessage.warning(detail);
    } finally {
      if (probeSeq === workInjuryBenefitProbeSeq) {
        benefitSyncing.value = false;
      }
    }
  }
}

async function maybeApplyResolvedOrRecommendedContract(
  preview: import('#/api/outpatient-registration').YbRegisterBenefitPreviewDto | null | undefined,
  match: null | RegisterContractMatchDto | undefined,
  autoApply: boolean,
) {
  const area = registerFormAreaRef.value;
  if (!area || !autoApply) {
    return;
  }
  const values = await area.getSubmitValues();
  const currentId = String(values.contractId ?? '');
  const currentCategory = area.getContractCategory(values.contractId) ?? '';
  const resolvedId = String(preview?.resolvedContractId ?? '').trim();
  // 1101 已切省通道：表单费用性质同步到实际通道，避免后续挂号/结算仍用市医保
  if (resolvedId && resolvedId !== currentId) {
    await area.applyContractId(resolvedId);
    ElMessage.success(`已切换费用性质为：${match?.recommendedContractName ?? '省医保'}`);
    await syncBenefitPreview();
    return;
  }
  if (!match?.recommendedContractId) {
    return;
  }
  const shouldApply =
    match.recommendedContractId !== currentId &&
    (currentCategory === CHARGE_TYPE_CATEGORY.SELF_PAY ||
      !currentCategory ||
      match.matchStatus !== 'MATCH');
  if (!shouldApply) {
    return;
  }
  await area.applyContractId(match.recommendedContractId);
  ElMessage.success(`已切换费用性质为：${match.recommendedContractName ?? '推荐项'}`);
  await syncBenefitPreview();
}

async function maybeApplyRecommendedContract(
  match: null | RegisterContractMatchDto | undefined,
  autoApply: boolean,
) {
  await maybeApplyResolvedOrRecommendedContract(lastYbPreview.value, match, autoApply);
}

async function bootstrapBenefitAfterCardRead() {
  await syncBenefitPreview({ autoApplyRecommend: true });
}

async function refreshContractCategoryFromForm() {
  const area = registerFormAreaRef.value;
  if (!area) {
    currentContractCategory.value = '';
    currentContractId.value = '';
    return;
  }
  const values = await area.getSubmitValues();
  currentContractId.value = String(values.contractId ?? '').trim();
  currentContractCategory.value = area.getContractCategory(values.contractId) ?? '';
}

/** 按关键字与分页拉取患者列表，供顶栏患者下拉表格展示 */
const queryPatientOptions = async ({
  pageNo = 1,
  pageSize = 20,
  keyword = '',
}: {
  keyword?: string;
  pageNo?: number;
  pageSize?: number;
}) => {
  const { content, totalElements } = await pageRegisterPatientsForSelect({
    pageNo,
    pageSize,
    keyword,
  });
  const next = { ...patientRowById.value };
  for (const row of content) {
    next[row.patientId] = row;
  }
  patientRowById.value = next;
  return {
    content,
    totalElements,
  };
};

/**
 * 挂号员改了姓名/证件/性别/生日后不再提交上一次患者主键。
 * 身份证变了同时丢掉读卡待遇，避免新人沿用失败那次的医保凭证。
 */
function handlePatientIdentityDetach(payload: { idCardChanged: boolean }) {
  selectedPatientId.value = '';
  selectedPatientLabel.value = '';
  if (!payload.idCardChanged) {
    return;
  }
  resetBenefitState();
  clearWorkInjuryPreContext();
  registerFormAreaRef.value?.clearBenefitPreview();
}

/** 处理患者下拉变更：清空选择时同步表单；选中时回填患者信息并清空搜索框 */
const handlePatientSelect = async (
  value: string | string[],
  options?: { preserveInsuranceRead?: boolean },
) => {
  if (options?.preserveInsuranceRead) {
    resetBenefitPreviewCache();
  } else {
    resetBenefitState();
  }
  registerFormAreaRef.value?.clearBenefitPreview();
  const patientId = Array.isArray(value) ? value[0] : value;
  const area = registerFormAreaRef.value;
  if (!patientId) {
    selectedPatientId.value = '';
    patientSearchId.value = '';
    selectedPatientLabel.value = '';
    area?.clearPatientFields();
    return;
  }
  selectedPatientId.value = patientId;
  const selectedPatient = patientRowById.value[patientId];
  if (!selectedPatient) return;
  const p = selectedPatient;
  const patientAge =
    p.age === undefined || p.age === null || String(p.age).trim() === '' ? '' : String(p.age);
  // 现住址与姓名等同理：主档有则回显；空串表示主档无地址
  area?.applyPatientRecord({
    patientAge,
    patientAddress: String(p.address ?? '').trim(),
    patientBirthday: String(p.birthDate ?? ''),
    patientGender: String(p.genderCode ?? ''),
    patientIdCard: String(p.idCardNoMasked ?? ''),
    patientName: p.name,
    patientPhone: String(p.phoneMasked ?? ''),
  });
  // 等下拉先关闭，再清空搜索框，避免同 tick 清空触发点击穿透重开
  await nextTick();
  patientSearchId.value = '';
  selectedPatientLabel.value = '';
  // 选中档案后聚焦电话等补全项，避免焦点落在姓名被外设追加数字
  await area?.focusAfterIdentityFill();
  if (!options?.preserveInsuranceRead) {
    void syncBenefitPreview();
  }
};

const { cardReadAction, isCardReadDisabled, isCardReadLoading, readPatientIdentity } =
  useRegisterPatientIdentity({
    registerFormAreaRef,
    patientRowById,
    selectedPatientId,
    selectedPatientLabel,
    applyInsuranceSnapshot,
    fillPatientNameIfEmpty: fillInsurancePatientNameIfEmpty,
    resetBenefitState,
    onPatientSelect: handlePatientSelect,
    onBootstrapBenefit: bootstrapBenefitAfterCardRead,
  });

/** 读卡前清空搜索框，避免残留上次检索文案 */
async function handleReadIdentity(source: 'id' | 'yb-card' | 'yb-ec' | 'yb-face') {
  patientSearchId.value = '';
  selectedPatientLabel.value = '';
  await readPatientIdentity(source);
}

const benefitPanelLoading = computed(() => benefitSyncing.value || cardReadAction.value !== null);

const cardReadDisabledMap = computed(() => ({
  'yb-card': isCardReadDisabled('yb-card'),
  id: isCardReadDisabled('id'),
  'yb-ec': isCardReadDisabled('yb-ec'),
  'yb-face': isCardReadDisabled('yb-face'),
}));

const cardReadLoadingMap = computed(() => ({
  'yb-card': isCardReadLoading('yb-card'),
  id: isCardReadLoading('id'),
  'yb-ec': isCardReadLoading('yb-ec'),
  'yb-face': isCardReadLoading('yb-face'),
}));

const benefitLoadingText = computed(() => {
  const action = cardReadAction.value;
  if (action) {
    return `正在读取${PATIENT_IDENTITY_SOURCE_LABEL[action]}…`;
  }
  if (benefitSyncing.value) {
    return isWorkInjuryRegister.value
      ? '正在查询工伤备案（1101→9102）…'
      : '正在拉取人员与省市医保信息…';
  }
  return '';
});

/** 一键清空：挂号表单、患者下拉及患者行缓存 */
const handleClear = () => {
  workInjuryBenefitProbeSeq += 1;
  benefitSyncing.value = false;
  resetBenefitState();
  clearWorkInjuryPreContext();
  registerFormAreaRef.value?.resetForClear();
  selectedSlotId.value = '';
  selectedPatientId.value = '';
  patientSearchId.value = '';
  selectedPatientLabel.value = '';
  patientRowById.value = {};
  currentContractCategory.value = '';
  currentContractId.value = '';
};

/** 科室变更：同步号源查询并通知外层 */
function handleDepartmentChange(organizationId: string) {
  slotOrganizationId.value = toBookingId(organizationId);
  slotPractitionerId.value = undefined;
  slotHealthcareServiceId.value = undefined;
  emit('departmentChange', organizationId);
}

/** 医师变更：同步号源筛选 */
function handleDoctorChange(practitionerId: string) {
  slotPractitionerId.value = toBookingId(practitionerId);
  emit('doctorChange', practitionerId);
}

/** 号源类型变更：同步号源筛选 */
function handleServiceTypeChange(serviceTypeId: string) {
  slotHealthcareServiceId.value = toBookingId(serviceTypeId);
  emit('serviceTypeChange', serviceTypeId);
}

/** 号源点选：预填挂号三要素 */
async function applySlotSelection(payload: RegisterSlotSelectionPayload) {
  selectedSlotId.value = String(payload.slotId ?? '');
  await registerFormAreaRef.value?.applySlotSelection(payload);
  ElMessage.success('已带入挂号信息');
}

defineExpose({
  applySlotSelection,
});

async function onRegisterPaidSuccess() {
  workInjuryBenefitProbeSeq += 1;
  benefitSyncing.value = false;
  resetBenefitState();
  clearWorkInjuryPreContext();
  await registerFormAreaRef.value?.resetForSubmitSuccess();
  selectedSlotId.value = '';
  selectedPatientId.value = '';
  patientSearchId.value = '';
  selectedPatientLabel.value = '';
  currentContractCategory.value = '';
  currentContractId.value = '';
  await slotPanelRef.value?.refresh();
  emit('registerSuccess');
}

async function onRegisterConfirmCancelled() {
  // 银联失败整单撤销后号源已释放：刷新号源面板，便于立即重新挂号
  await slotPanelRef.value?.refresh();
  emit('registerCancelled');
}

/**
 * 按当前介质重读就诊凭证并刷新挂号费医保预结算（01 展码 / 02 身份证 / 03 社保卡）。
 *
 * @param pre 当前预结算结果（须含 paymentDraftId）
 * @returns 合并后的预结算；读卡失败或刷新失败时返回 null
 */
async function rescanEcAndRefreshPreSettlement(
  pre: PreRegisterSettlementResult,
): Promise<null | PreRegisterSettlementResult> {
  if (!pre.paymentDraftId) {
    return null;
  }
  // 按介质重读：卡密有短时效，禁止继续用旧 SignBuff 刷 2207
  const medium = String(lastYbMediumType.value ?? '').trim();
  let identitySource: 'id' | 'yb-card' | 'yb-ec' = 'yb-ec';
  let failHint = '重新扫医保码未获取有效凭证，请重试';
  if (medium === '02') {
    identitySource = 'id';
    failHint = '重新读身份证未获取有效卡密，请重试';
  } else if (medium === '03') {
    identitySource = 'yb-card';
    failHint = '重新刷社保卡未获取有效凭证，请重试';
  }
  await readPatientIdentity(identitySource);
  if (!lastYbCardInfo.value || !lastYbPreview.value?.psnNo) {
    ElMessage.warning(failHint);
    return null;
  }
  const refresh = await refreshRegisterFeeInsurancePreSettle({
    paymentDraftId: pre.paymentDraftId,
    ybUseAcctPay: true,
    ybMediumType: lastYbMediumType.value || undefined,
    ybCardInfo: lastYbCardInfo.value || undefined,
    psnNo: lastYbPreview.value.psnNo || undefined,
    insuplcAdmdvs:
      lastYbPreview.value.insuplcAdmdvs ||
      lastContractMatch.value?.patientInsuplcAdmdvs ||
      undefined,
    insutype: lastYbPreview.value.insutype || undefined,
    // 挂号费刷新预结算同样固定 med_type=11（普通门诊）
    medType: '11',
  });
  return mergeRefreshIntoPreSettlement(pre, refresh);
}

/** 提交挂号：预结算成功后打开核对弹窗 */
const handleSubmit = async () => {
  const area = registerFormAreaRef.value;
  if (!area) {
    return;
  }
  const valid = await area.validateForSubmit();
  if (!valid) {
    ElMessage.warning('请填写完整的挂号信息');
    return;
  }

  const values = await area.getSubmitValues();
  const released = area.releaseBoundPatientIfIdentityChanged(values);
  if (released) {
    handlePatientIdentityDetach(released);
  }
  await refreshContractCategoryFromForm();

  const deptLabel = area.getDepartmentLabel(values.departmentId) ?? '';
  const doctorLabel = area.getDoctorLabel(values.doctorId) ?? '';
  const contractLabel = area.getContractLabel(values.contractId) ?? '';
  const serviceTypeLabel = area.getServiceTypeLabel(values.serviceTypeId) ?? '';
  const submitPatientId = selectedPatientId.value || undefined;
  const patientName = String(values.patientName ?? '');
  const patientGender = String(values.patientGender ?? '');
  const patientIdCard = String(values.patientIdCard ?? '');
  const patientPhone = String(values.patientPhone ?? '');
  const patientBirthday = String(values.patientBirthday ?? '');
  const contractId = String(values.contractId ?? '');
  const organizationId = String(values.departmentId ?? '');
  const serviceTypeId = String(values.serviceTypeId ?? '');
  // 未选医生时不传 practitionerId（挂到科室）；禁止传空串导致后端 Long 反序列化失败
  const doctorRaw = String(values.doctorId ?? '').trim();
  const practitionerId = doctorRaw !== '' ? doctorRaw : undefined;

  // 医保合同预结算会走平台 2201，与是否勾选「医保支付挂号费」无关，须先读卡拿到 psnNo
  if (isInsuranceRegister.value && !lastYbPreview.value?.psnNo) {
    ElMessage.warning('医保挂号须先读卡获取人员编号');
    return;
  }
  // 工伤：须已通过 Win 工伤 1101→9102 预查拿到人员/备案（不必先省医保读卡）
  if (isWorkInjuryRegister.value) {
    const wiBenefit = area.getWorkInjuryBenefitSummary?.();
    if (!wiBenefit || wiBenefit.statusLabel === '未查询' || wiBenefit.statusLabel === '查询中') {
      ElMessage.warning('请先完成工伤备案查询后再确认挂号');
      return;
    }
    if (wiBenefit.errorMessage && !wiBenefit.psnNo) {
      ElMessage.warning(wiBenefit.errorMessage || '工伤备案查询失败，请重试');
      return;
    }
    if (!wiBenefit.psnNo?.trim()) {
      ElMessage.warning('未识别到工伤人员信息，请确认 Zxplat.Win 已启动并放置工伤卡后再查备案');
      return;
    }
  }

  loading.value = true;
  try {
    // 表单地址为真源（读卡默认 / 挂号员手填）；空串不上送，后端不覆盖主档（BR-REG-019）
    const addressForSubmit = String(values.patientAddress ?? '').trim();
    // 跨省强制自费；省内才允许勾选医保支付挂号费
    const requestedYbRegisterFee =
      isInsuranceRegister.value &&
      !isCrossProvinceRegisterFee.value &&
      Boolean(useYbRegisterFee.value);

    const buildPreRegisterBody = (ybRegisterFee: boolean) => ({
      birthDate: patientBirthday,
      contractId,
      gender: patientGender,
      idCardNo: patientIdCard,
      name: patientName,
      organizationId,
      patientId: submitPatientId,
      phone: patientPhone,
      ...(addressForSubmit ? { address: addressForSubmit } : {}),
      practitionerId,
      serviceTypeId,
      slotId: selectedSlotId.value || undefined,
      ...(isInsuranceRegister.value
        ? {
            // 医保建档（2201）始终需要读卡字段；挂号费是否走医保由 ybRegisterFee 控制
            psnNo: lastYbPreview.value?.psnNo || undefined,
            insuplcAdmdvs:
              lastYbPreview.value?.insuplcAdmdvs ||
              lastContractMatch.value?.patientInsuplcAdmdvs ||
              undefined,
            insutype: lastYbPreview.value?.insutype || undefined,
            ybMediumType: lastYbMediumType.value || undefined,
            ybCardInfo: lastYbCardInfo.value || undefined,
            ybRegisterFee,
            ...(ybRegisterFee
              ? {
                  ybUseAcctPay: true,
                  // 挂号费医保：med_type=11（普通门诊）；2201 仅在预结算 map miss 时触发
                  medType: '11',
                }
              : {}),
          }
        : {}),
    });

    let pre: PreRegisterSettlementResult;
    try {
      pre = await preRegisterSettlement(buildPreRegisterBody(requestedYbRegisterFee));
    } catch (error) {
      // 任意患者：挂号费医保预结算失败 → 弹窗确认后自费重试并同流程继续
      if (!requestedYbRegisterFee) {
        throw error;
      }
      const detail = error instanceof Error ? error.message : '挂号费医保预结算失败';
      try {
        await ElMessageBox.confirm(`${detail}\n\n是否改为自费完成挂号？`, '医保支付挂号费失败', {
          confirmButtonText: '改自费挂号',
          cancelButtonText: '取消',
          type: 'warning',
          distinguishCancelAndClose: true,
        });
      } catch {
        return;
      }
      useYbRegisterFee.value = false;
      pre = await preRegisterSettlement(buildPreRegisterBody(false));
      ElMessage.success('已改为自费挂号');
    }
    const preRaw = pre as unknown;
    const chargeItems: ChargeItemPreviewDto[] = Array.isArray(preRaw)
      ? preRaw
      : (pre.chargeItems ?? []);
    if (chargeItems.length === 0) {
      ElMessage.error('预结算未返回费用明细，请联系管理员检查接口返回体');
      return;
    }
    // 勾了医保挂号费但未返回 2206 分摊：多半被后端跨省门禁静默改自费，或模块未装配
    if (requestedYbRegisterFee && !pre.insurancePreSettled) {
      useYbRegisterFee.value = false;
      ElMessage.warning(
        '医保支付挂号费未生效（未完成 2206 预结算），本次按自费收取挂号费；请确认后端已按就医地判定跨省并已重启',
      );
    }

    if (isWorkInjuryRegister.value && pre.encounterId) {
      workInjuryPreEncounterId.value = pre.encounterId;
      workInjuryPreContractId.value = contractId;
      await runWorkInjuryRegister9102({
        encounterId: pre.encounterId,
        contractId,
      });
      // 无有效备案不打开确认窗：先尝试用待遇区已查到的审批静默绑定，再引导弹窗
      let wiCtx = await httpWorkInjuryLoadEncounterContext(pre.encounterId);
      if (!wiCtx?.qualificationValid) {
        const wiBenefit = area.getWorkInjuryBenefitSummary?.();
        const rows = wiBenefit?.rows ?? [];
        const preferred = rows.find((r) => String(r.approveType ?? '').trim() === '12') ?? rows[0];
        if (preferred?.qualificationId) {
          try {
            const { bindWorkInjuryQualification } = await import(
              '#/chs/work-injury/use-work-injury-register'
            );
            await bindWorkInjuryQualification({
              encounterId: pre.encounterId,
              contractId,
              qualificationId: preferred.qualificationId,
            });
            wiCtx = await httpWorkInjuryLoadEncounterContext(pre.encounterId);
            if (wiCtx?.qualificationValid) {
              ElMessage.success(`已自动绑定工伤审批 ${preferred.qualificationId}`);
            }
          } catch {
            // 静默失败则走弹窗引导
          }
        }
      }
      if (!wiCtx?.qualificationValid) {
        loading.value = false;
        await nextTick();
        const filed = await area.ensureWorkInjuryFilingReady();
        if (!filed) {
          ElMessage.warning('未完成工伤备案，已取消本次挂号确认');
          return;
        }
        wiCtx = await httpWorkInjuryLoadEncounterContext(pre.encounterId);
        if (!wiCtx?.qualificationValid) {
          ElMessage.warning('未完成工伤备案，已取消本次挂号确认');
          return;
        }
      }
    }

    let amountFromItems = 0;
    for (const item of chargeItems) {
      const amount = Number(item.amount);
      amountFromItems += Number.isFinite(amount) ? amount : 0;
    }
    const totalNumRaw = Array.isArray(preRaw) ? amountFromItems : Number(pre.totalAmount);
    const totalNum = Number.isFinite(totalNumRaw) ? totalNumRaw : amountFromItems;

    const medicalRecordNo =
      submitPatientId && patientRowById.value[submitPatientId]
        ? patientRowById.value[submitPatientId].patientBusNo
        : '';

    let confirmInsutype: string | undefined;
    // 自费、工伤确认窗不展示职工/居民
    if (isInsuranceRegister.value) {
      const picked = lastYbPreview.value?.insutype?.trim() ?? '';
      if (picked) {
        confirmInsutype = picked;
      }
    }

    const nextDetail: RegisterConfirmDetail = {
      contractLabel,
      insutype: confirmInsutype,
      departmentLabel: deptLabel,
      doctorLabel,
      medicalRecordNo,
      patientAge: String(values.medicalInsuranceNo ?? ''),
      patientBirthday,
      patientGender,
      patientIdCard,
      patientName,
      patientPhone,
      serviceTypeLabel,
      totalAmount: totalNum,
    };
    confirmDialogRef.value?.open(nextDetail, pre, {
      insuranceMediumType: lastYbMediumType.value || undefined,
      ybCredentialReadAt: lastYbCredentialReadAt.value,
      rescanAndRefresh: (currentPre) => rescanEcAndRefreshPreSettlement(currentPre),
      workInjuryRegister: isWorkInjuryRegister.value,
      workInjuryContractId: isWorkInjuryRegister.value ? contractId : undefined,
      workInjuryInjureAffirmId: area.getWorkInjuryBenefitSummary?.()?.injureAffirmId,
    });
  } finally {
    loading.value = false;
  }
};
</script>

<template>
  <!-- 单根：承接父级 register-page__workspace 的 grid-area / 分隔线 -->
  <div class="register-left-panel">
  <RegisterFormArea
    ref="registerFormAreaRef"
    class="register-left-panel__form-area"
    layout="split"
    :slots-enabled="showSlotPanel"
    :active-patient-id="selectedPatientId"
    :benefit-loading="benefitPanelLoading"
    :benefit-loading-text="benefitLoadingText"
    :treatment-loading="treatmentSyncing"
    :work-injury-selected="isWorkInjuryRegister"
    :work-injury-pre-encounter-id="workInjuryPreEncounterId"
    :work-injury-pre-contract-id="workInjuryPreContractId"
    @patient-identity-detach="handlePatientIdentityDetach"
    @contract-change="handleContractCategoryChange"
    @insu-select="handleInsuSelect"
    @department-change="handleDepartmentChange"
    @doctor-change="handleDoctorChange"
    @service-type-change="handleServiceTypeChange"
  >
    <template #patient-identity>
      <RegisterTopToolbar
        v-model:selected-patient-id="patientSearchId"
        :selected-patient-label="selectedPatientLabel"
        :patient-select-columns="patientSelectColumns"
        :query-patient-options="queryPatientOptions"
        :card-read-disabled="cardReadDisabledMap"
        :card-read-loading="cardReadLoadingMap"
        variant="identity"
        @read-identity="handleReadIdentity"
      />
    </template>
    <template #patient-toolbar>
      <RegisterTopToolbar
        v-model:selected-patient-id="patientSearchId"
        :selected-patient-label="selectedPatientLabel"
        :patient-select-columns="patientSelectColumns"
        :query-patient-options="queryPatientOptions"
        variant="patient"
        @patient-change="(value) => handlePatientSelect(value)"
        @clear="handleClear"
      />
    </template>
    <template v-if="showSlotPanel" #slots-toolbar>
      <div class="register-slot-toolbar">
        <span class="register-slot-toolbar__date">{{ slotTodayDateLabel }}</span>
        <ElButton
          class="register-slot-toolbar__refresh ml-auto"
          :icon="Refresh"
          circle
          text
          title="刷新今日号源"
          @click="handleSlotPanelRefresh"
        />
      </div>
    </template>
    <template v-if="showSlotPanel" #slots>
      <DailySlotPanel
        ref="slotPanelRef"
        variant="horizontal"
        hide-toolbar
        :show-filters="false"
        :organization-id="slotOrganizationId"
        :practitioner-id="slotPractitionerId"
        :healthcare-service-id="slotHealthcareServiceId"
        @slot-selected="applySlotSelection"
      />
    </template>
    <template #actions>
      <ElCheckbox
        v-if="isInsuranceRegister"
        v-model="useYbRegisterFee"
        class="shrink-0 whitespace-nowrap"
        :disabled="isCrossProvinceRegisterFee"
        :title="isCrossProvinceRegisterFee ? '跨省挂号费仅支持自费' : undefined"
      >
        医保支付挂号费
        <span
          v-if="isCrossProvinceRegisterFee"
          class="ml-1 text-xs text-[var(--el-text-color-secondary)]"
        >
          （跨省仅自费）
        </span>
      </ElCheckbox>
      <ElButton
        type="primary"
        class="register-workspace__confirm-btn"
        :loading="loading"
        @click="handleSubmit"
      >
        确认挂号
      </ElButton>
    </template>
  </RegisterFormArea>

  <RegisterConfirmDialog
    ref="confirmDialogRef"
    @success="onRegisterPaidSuccess"
    @cancel="onRegisterConfirmCancelled"
  />
  </div>
</template>

<style scoped>
.register-left-panel {
  display: block;
  width: 100%;
  height: auto;
  min-height: 0;
}

/* 录入按内容高度，不把上区撑成空白带 */
.register-left-panel__form-area {
  display: block;
  width: 100%;
  height: auto;
  min-height: 0;
}

.register-workspace__confirm-btn {
  min-width: 120px;
  padding: 0 24px;
}

.register-slot-toolbar {
  display: flex;
  gap: 8px;
  align-items: center;
  width: 100%;
}

.register-slot-toolbar__date {
  flex-shrink: 0;
  font-size: 12px;
  font-weight: 400;
  color: var(--el-text-color-secondary);
}

.register-slot-placeholder {
  display: flex;
  flex: 1 1 auto;
  flex-direction: column;
  gap: 8px;
  align-items: center;
  justify-content: center;
  min-height: 180px;
  padding: 24px 16px;
  background: color-mix(in srgb, var(--el-color-primary) 4%, #fff);
  border: 1px dashed color-mix(in srgb, var(--el-color-primary) 28%, #b0b5bf);
  border-radius: 6px;
}

.register-slot-placeholder__title {
  font-size: 15px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.register-slot-placeholder__text {
  max-width: 280px;
  font-size: 13px;
  line-height: 1.6;
  color: var(--el-text-color-regular);
  text-align: center;
}
</style>
