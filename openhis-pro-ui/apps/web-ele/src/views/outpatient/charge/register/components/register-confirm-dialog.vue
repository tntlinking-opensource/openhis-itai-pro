<script setup lang="ts">
import type { PreRegisterSettlementResult, RegisterConfirmDetail } from '../services';

import { computed, nextTick, ref, watch } from 'vue';

import { ElAlert, ElButton, ElInput, ElMessage } from 'element-plus';

import { httpConfirmOutpatientInsuranceBeforeScan } from '#/api/outpatient-charge/outpatient-charge.http';
import { httpAbortRegisterAfterUnionPayFailure } from '#/api/outpatient-registration';
import InsutypeCashierTag from '#/chs/components/insutype-cashier-tag.vue';
import AppDialog from '#/components/app-dialog.vue';
import MultiPaymentDetailRows from '#/components/payment/multi-payment-detail-rows.vue';
import { formatMoneyDisplay } from '#/utils/format/money-scale';
import {
  alignCashPaymentRowsToReceivable,
  buildRegisterPaymentDetailsForSubmit,
  type CashPaymentDetailRow,
  hasScanPayInCashPaymentRows,
  resolveExclusiveScanPayRowAmount,
  seedCashPaymentDetailRows,
  validateCashPaymentDetailsAgainstReceivable,
} from '#/utils/payment/multi-payment-details';
import { resolveCollectPayChannelCode } from '#/utils/payment/payment-channel-options';
import {
  clearCachedClientScanResult,
  hasCachedClientScanSuccess,
} from '#/utils/payment/scan-settle-cache';
import {
  ScanSettleIncompleteError,
  ScanSettleRefundedError,
  settleWithScanRecovery,
} from '#/utils/payment/scan-settle-recovery';
import { submitScanPayment } from '#/utils/payment/submit-scan-payment';
import {
  isUncertainUnionPayScanFailure,
  REGISTER_ABORT_AFTER_UNION_PAY_FAILURE_MESSAGE,
  UNION_PAY_SCAN_UNCERTAIN_MESSAGE,
} from '#/utils/payment/union-pay-scan-failure';
import {
  schedulePrintRegistrationReceipt,
  shouldSkipAutoPrintRegistrationReceipt,
} from '#/utils/print/print-registration-receipt';

import { useRegisterPayChannels } from '../composables/use-register-pay-channels';

import {
  formatCredentialRescanButtonLabel,
  formatInsuranceCredentialExpiredHint,
  isCredentialStale,
  isInsuranceCredentialExpiredError,
  needsCredentialRefreshBeforePay,
} from '../services/register-insurance-credential';
import { payRegisterFee } from '../services/register.service';

import WorkInjuryFilingDetailAction from '#/chs/work-injury/work-injury-filing-detail-action.vue';
import { httpWorkInjuryLoadEncounterContext } from '#/chs/work-injury/work-injury.http';
import { isWorkInjuryUiEnabled } from '#/utils/project-optional-modules';

defineOptions({
  name: 'RegisterConfirmDialog',
});

const emit = defineEmits<{
  cancel: [];
  success: [];
}>();

type RescanRefreshHandler = (
  currentPre: PreRegisterSettlementResult,
) => Promise<null | PreRegisterSettlementResult>;

const visible = ref(false);
const payLoading = ref(false);
/** 本窗口已因扫码失败整单撤销：禁止再扫（须重新挂号） */
const insuranceReversedLock = ref(false);
const refreshLoading = ref(false);
const credentialExpiredHint = ref(false);
/** 组合收款明细行（合计须等于个人现金应收） */
const paymentDetailRows = ref<CashPaymentDetailRow[]>([]);
const scanCode = ref('');
const scanStatusText = ref('');
const scanCodeInputRef = ref<{ focus?: () => void } | null>(null);

const {
  scanPayEnabled,
  hasScanPayChannel,
  effectivePayChannelOptions,
  refreshPayChannelsForDialog,
  refreshUnionPayCapabilities,
} = useRegisterPayChannels();

/**
 * 按应收现金预填一条支付明细。
 *
 * @param cash 个人现金应收
 */
function seedPaymentDetailRows(cash: number) {
  paymentDetailRows.value = seedCashPaymentDetailRows(
    cash,
    resolveCollectPayChannelCode(cash, effectivePayChannelOptions.value),
  );
}

function focusScanCodeInput() {
  void nextTick(() => {
    requestAnimationFrame(() => {
      scanCodeInputRef.value?.focus?.();
    });
  });
}

function onConfirmDialogOpened() {
  if (showScanPaySection.value) {
    focusScanCodeInput();
  }
}

watch(
  () => hasScanPayInCashPaymentRows(paymentDetailRows.value),
  (hasScan) => {
    // 含扫码行时自动聚焦付款码，便于窗口打开后直接扫
    if (visible.value && hasScan) {
      focusScanCodeInput();
    }
  },
);

const pendingPreSettlement = ref<null | PreRegisterSettlementResult>(null);
const detail = ref<null | RegisterConfirmDetail>(null);
const insuranceMediumType = ref('');
const ybCredentialReadAt = ref<null | number>(null);
const rescanAndRefreshHandler = ref<null | RescanRefreshHandler>(null);
const workInjuryRegister = ref(false);
const workInjuryContractId = ref<string | number | undefined>(undefined);
const workInjuryInjureAffirmId = ref<string | undefined>(undefined);

const insurancePreSettled = computed(() =>
  Boolean(
    (pendingPreSettlement.value as null | { insurancePreSettled?: boolean })?.insurancePreSettled,
  ),
);
const insuranceFundPay = computed(() =>
  Number(
    (pendingPreSettlement.value as null | { ybFundPaySumamt?: unknown })?.ybFundPaySumamt ?? 0,
  ),
);
const insuranceAcctPay = computed(() =>
  Number((pendingPreSettlement.value as null | { ybAcctPay?: unknown })?.ybAcctPay ?? 0),
);
/** 实际支付起付线（2206 展示透传） */
const insuranceActPayDedc = computed(() =>
  Number((pendingPreSettlement.value as null | { ybActPayDedc?: unknown })?.ybActPayDedc ?? 0),
);
/** 公务员医疗补助资金支出（2206 展示透传） */
const insuranceCvlservPay = computed(() =>
  Number((pendingPreSettlement.value as null | { ybCvlservPay?: unknown })?.ybCvlservPay ?? 0),
);
/** 公务员标志原文（0/1） */
const insuranceCvlservFlagRaw = computed(() => {
  const flag = (pendingPreSettlement.value as null | { ybCvlservFlag?: unknown })?.ybCvlservFlag;
  return String(flag ?? '').trim();
});

/** 仅公务员（平台 cvlserv_flag=1）才回显公务员待遇/补助 */
const showConfirmCvlservBenefit = computed(() => insuranceCvlservFlagRaw.value === '1');
const workInjuryEncounterId = computed(
  () => (pendingPreSettlement.value as null | { encounterId?: string | number })?.encounterId,
);
const showWorkInjuryFiling = computed(
  () =>
    isWorkInjuryUiEnabled() &&
    workInjuryRegister.value &&
    workInjuryEncounterId.value != null &&
    workInjuryEncounterId.value !== '' &&
    workInjuryContractId.value != null &&
    workInjuryContractId.value !== '',
);

const payableCashAmount = computed(() => {
  const raw = pendingPreSettlement.value as null | {
    totalAmount?: unknown;
    ybPsnCashPay?: unknown;
  };
  if (insurancePreSettled.value) {
    const cash = Number(raw?.ybPsnCashPay ?? 0);
    return Number.isFinite(cash) ? Math.max(0, cash) : 0;
  }
  const total = Number(raw?.totalAmount ?? detail.value?.totalAmount ?? 0);
  return Number.isFinite(total) ? Math.max(0, total) : 0;
});
const showCashPaySection = computed(() => payableCashAmount.value > 0.001);
const showScanPaySection = computed(
  () =>
    showCashPaySection.value &&
    hasScanPayChannel.value &&
    hasScanPayInCashPaymentRows(paymentDetailRows.value),
);
const zeroPayHint = computed(() =>
  insurancePreSettled.value ? '医保已全额覆盖，无需额外现金支付' : '本单金额为 0，无需支付',
);
/** 读卡/展码超过建议时效 → 缴费前须重读凭证 */
const credentialStale = computed(
  () =>
    insurancePreSettled.value &&
    isCredentialStale(ybCredentialReadAt.value, insuranceMediumType.value),
);
const showRescanSection = computed(
  () =>
    insurancePreSettled.value && needsCredentialRefreshBeforePay(insuranceMediumType.value),
);
const credentialRescanButtonLabel = computed(() =>
  formatCredentialRescanButtonLabel(insuranceMediumType.value),
);
const credentialExpiredHintText = computed(() =>
  formatInsuranceCredentialExpiredHint(insuranceMediumType.value),
);

function formatGenderShort(code: string): string {
  const c = String(code ?? '').trim();
  if (c === 'MALE' || c === '1') {
    return '男';
  }
  if (c === 'FEMALE' || c === '2') {
    return '女';
  }
  if (c === 'UNKNOWN') {
    return '未知';
  }
  return c || '—';
}

function displayDash(value: null | string | undefined): string {
  const t = String(value ?? '').trim();
  return t || '—';
}

/** 收款员一眼核对：姓名 · 性别 · 年龄 */
const patientSummary = computed(() => {
  const d = detail.value;
  if (!d) {
    return '—';
  }
  const parts = [
    displayDash(d.patientName),
    formatGenderShort(d.patientGender),
    displayDash(d.patientAge),
  ].filter((p) => p && p !== '—');
  return parts.length > 0 ? parts.join(' · ') : '—';
});

const deptDoctorSummary = computed(() => {
  const d = detail.value;
  if (!d) {
    return '—';
  }
  const dept = displayDash(d.departmentLabel);
  const doctor = displayDash(d.doctorLabel);
  if (dept === '—' && doctor === '—') {
    return '—';
  }
  if (doctor === '—') {
    return dept;
  }
  if (dept === '—') {
    return doctor;
  }
  return `${dept} / ${doctor}`;
});

function applyPreSettlement(pre: PreRegisterSettlementResult) {
  pendingPreSettlement.value = pre;
  let cash = Number(pre.totalAmount ?? 0);
  if (pre.insurancePreSettled) {
    const psnCash = Number((pre as { ybPsnCashPay?: unknown }).ybPsnCashPay ?? 0);
    cash = Number.isFinite(psnCash) ? psnCash : cash;
  }
  if (detail.value) {
    detail.value = { ...detail.value, totalAmount: Number.isFinite(cash) ? cash : 0 };
  }
  seedPaymentDetailRows(Number.isFinite(cash) ? cash : 0);
  credentialExpiredHint.value = false;
}

async function open(
  nextDetail: RegisterConfirmDetail,
  pre: PreRegisterSettlementResult,
  options?: {
    insuranceMediumType?: string;
    rescanAndRefresh?: RescanRefreshHandler;
    ybCredentialReadAt?: null | number;
    workInjuryRegister?: boolean;
    workInjuryContractId?: string | number;
    workInjuryInjureAffirmId?: string;
  },
) {
  detail.value = nextDetail;
  pendingPreSettlement.value = pre;
  insuranceMediumType.value = options?.insuranceMediumType ?? '';
  ybCredentialReadAt.value = options?.ybCredentialReadAt ?? null;
  rescanAndRefreshHandler.value = options?.rescanAndRefresh ?? null;
  workInjuryRegister.value = Boolean(options?.workInjuryRegister);
  workInjuryContractId.value = options?.workInjuryContractId;
  workInjuryInjureAffirmId.value = options?.workInjuryInjureAffirmId;
  credentialExpiredHint.value = false;
  scanCode.value = '';
  scanStatusText.value = '';
  applyPreSettlement(pre);
  await refreshPayChannelsForDialog();
  applyPreSettlement(pre);
  visible.value = true;
}

function resetState() {
  visible.value = false;
  detail.value = null;
  pendingPreSettlement.value = null;
  rescanAndRefreshHandler.value = null;
  insuranceReversedLock.value = false;
  credentialExpiredHint.value = false;
  workInjuryRegister.value = false;
  workInjuryContractId.value = undefined;
  workInjuryInjureAffirmId.value = undefined;
}

function handleCancelDialog() {
  visible.value = false;
  emit('cancel');
}

function onDialogClosed() {
  detail.value = null;
  pendingPreSettlement.value = null;
  rescanAndRefreshHandler.value = null;
  payLoading.value = false;
  refreshLoading.value = false;
  scanCode.value = '';
  scanStatusText.value = '';
  insuranceReversedLock.value = false;
  credentialExpiredHint.value = false;
}

function resolvePayError(error: unknown): { code?: string; message: string } {
  if (error && typeof error === 'object') {
    const row = error as {
      code?: string;
      message?: string;
      response?: { data?: { code?: string; message?: string } };
    };
    const data = row.response?.data;
    return {
      code: data?.code ?? row.code,
      message: String(data?.message ?? row.message ?? ''),
    };
  }
  return { message: String(error ?? '') };
}

async function handleRescanAndRefresh() {
  // 防连点：刷新中或缴费中忽略二次点击
  if (refreshLoading.value || payLoading.value) {
    return;
  }
  const handler = rescanAndRefreshHandler.value;
  const pre = pendingPreSettlement.value;
  if (!handler || !pre) {
    ElMessage.warning('当前无法刷新预结算，请关闭弹窗后重新确认挂号');
    return;
  }
  refreshLoading.value = true;
  try {
    const nextPre = await handler(pre);
    if (!nextPre) {
      return;
    }
    applyPreSettlement(nextPre);
    ybCredentialReadAt.value = Date.now();
    ElMessage.success('已刷新医保预结算');
  } finally {
    refreshLoading.value = false;
  }
}

/**
 * 缴费前凭证时效门禁：过期则阻断并提示重读。
 *
 * @returns true 可继续缴费
 */
function ensureCredentialFreshBeforePay(): boolean {
  if (credentialStale.value) {
    credentialExpiredHint.value = true;
    ElMessage.warning(credentialExpiredHintText.value);
    return false;
  }
  return true;
}

async function executeRegisterPayment() {
  // 防连点：loading 中忽略二次点击与回车
  if (payLoading.value || refreshLoading.value) {
    return;
  }
  const pre = pendingPreSettlement.value;
  const d = detail.value;
  if (!pre?.paymentDraftId || !d) {
    return;
  }
  // 扫码失败已整单撤销：禁止同窗再扫，须重新挂号
  if (insuranceReversedLock.value) {
    ElMessage.warning(REGISTER_ABORT_AFTER_UNION_PAY_FAILURE_MESSAGE);
    return;
  }
  if (!ensureCredentialFreshBeforePay()) {
    return;
  }
  // 工伤双保险：缴费前再校验有效备案
  if (workInjuryRegister.value && workInjuryEncounterId.value) {
    try {
      const wiCtx = await httpWorkInjuryLoadEncounterContext(workInjuryEncounterId.value);
      if (!wiCtx?.qualificationValid) {
        ElMessage.warning('无有效工伤备案，无法确认缴费；请先完成一键备案');
        return;
      }
    } catch (error) {
      ElMessage.error(error instanceof Error ? error.message : '工伤备案校验失败');
      return;
    }
  }
  const needScanPay =
    showCashPaySection.value && hasScanPayInCashPaymentRows(paymentDetailRows.value);
  const halfSuccessLocked = hasCachedClientScanSuccess(pre.paymentDraftId);
  if (needScanPay && !halfSuccessLocked && !scanCode.value.trim()) {
    ElMessage.warning('请输入付款码');
    return;
  }
  /** 医保预结算 + 扫码：先 2207 再 Win */
  const chsBeforeScan = Boolean(insurancePreSettled.value) && needScanPay;
  payLoading.value = true;
  scanStatusText.value = '';
  let chs2207BeforeScanDone = false;
  let payCash = payableCashAmount.value;
  try {
    if (chsBeforeScan) {
      const ybConfirm = await httpConfirmOutpatientInsuranceBeforeScan({
        paymentDraftId: String(pre.paymentDraftId),
        encounterId:
          pre.encounterId === null || pre.encounterId === undefined
            ? undefined
            : String(pre.encounterId),
      });
      if ((ybConfirm?.confirmedBatchCount ?? 0) < 1) {
        insuranceReversedLock.value = true;
        ElMessage.error('医保结算未确认，请关闭后重新挂号，勿扫码');
        return;
      }
      if (ybConfirm?.patientCashAmount != null && ybConfirm.patientCashAmount !== '') {
        const ybCash = Number(ybConfirm.patientCashAmount);
        if (Number.isFinite(ybCash)) {
          payCash = Math.max(0, ybCash);
        }
      }
      // 2207 后个人现金可能变动：单行改写金额，多行须已对齐否则阻断
      if (!alignCashPaymentRowsToReceivable(paymentDetailRows.value, payCash)) {
        ElMessage.warning('医保确认后个人现金已变，请关闭后重新预结算并调整支付明细');
        return;
      }
      chs2207BeforeScanDone = true;
    }

    // Gate：明细合计=应收；扫码至多一条
    const detailError = validateCashPaymentDetailsAgainstReceivable(
      paymentDetailRows.value,
      payCash,
    );
    if (detailError) {
      ElMessage.warning(detailError);
      return;
    }

    const scanRowAmount = resolveExclusiveScanPayRowAmount(paymentDetailRows.value);
    let clientScanResult;
    if (needScanPay && scanRowAmount != null && scanRowAmount > 0.001) {
      await refreshUnionPayCapabilities();
      if (!scanPayEnabled.value) {
        ElMessage.error('请启动本地客户端（Zxplat.Win）并确认银联组件已安装');
        return;
      }
      scanStatusText.value = halfSuccessLocked ? '银联已扣款，正在补结算…' : '等待支付结果…';
      try {
        const scanOutcome = await submitScanPayment({
          paymentDraftId: pre.paymentDraftId,
          amount: scanRowAmount,
          scanCode: scanCode.value,
        });
        clientScanResult = scanOutcome.clientScanResult;
      } catch (scanError) {
        if (chs2207BeforeScanDone) {
          // 超时/查单未决：禁止整单回滚，避免已扣款却拆号
          if (isUncertainUnionPayScanFailure(scanError)) {
            insuranceReversedLock.value = true;
            ElMessage.error(UNION_PAY_SCAN_UNCERTAIN_MESSAGE);
            throw scanError;
          }
          try {
            const abortResult = await httpAbortRegisterAfterUnionPayFailure({
              encounterId: String(pre.encounterId),
              paymentDraftId: String(pre.paymentDraftId),
            });
            insuranceReversedLock.value = true;
            clearCachedClientScanResult(pre.paymentDraftId);
            const tip =
              abortResult?.message?.trim() || REGISTER_ABORT_AFTER_UNION_PAY_FAILURE_MESSAGE;
            ElMessage.error(tip);
            visible.value = false;
            emit('cancel');
            return;
          } catch {
            ElMessage.error(
              '网银收款失败，且本单撤销未完成，请联系信息科/医保办，勿重复扫码或重复收费',
            );
          }
        }
        throw scanError;
      }
    }

    const cashDetails =
      payCash > 0.001 ? buildRegisterPaymentDetailsForSubmit(paymentDetailRows.value) : [];
    const result = clientScanResult
      ? await settleWithScanRecovery(
          clientScanResult,
          () =>
            payRegisterFee({
              appointmentId:
                pre.appointmentId === null || pre.appointmentId === undefined
                  ? undefined
                  : String(pre.appointmentId),
              paymentDetails: cashDetails,
              paymentDraftId: pre.paymentDraftId,
              clientScanResult,
            }),
          {
            paymentDraftId: pre.paymentDraftId,
            // 银联退货仅扫码段金额，勿把现金/微信分摊打进退货
            refundAmountYuan: scanRowAmount ?? payCash,
          },
        )
      : await payRegisterFee({
          appointmentId:
            pre.appointmentId === null || pre.appointmentId === undefined
              ? undefined
              : String(pre.appointmentId),
          paymentDetails: cashDetails,
          paymentDraftId: pre.paymentDraftId,
        });
    clearCachedClientScanResult(pre.paymentDraftId);
    // 须在关窗清空预结状态前判定：零元号才跳过；医保全报后现金 0 仍打
    const skipAutoPrint = shouldSkipAutoPrintRegistrationReceipt({
      chargeItems: pre.chargeItems,
      originalFeeAmount: pre.totalAmount,
      insurancePreSettled: pre.insurancePreSettled,
      ybFundPaySumamt: pre.ybFundPaySumamt,
      ybAcctPay: pre.ybAcctPay,
      ybMedfeeSumamt: pre.ybMedfeeSumamt,
    });
    ElMessage.success('挂号成功！');
    finishAfterPay();
    if (!skipAutoPrint) {
      schedulePrintRegistrationReceipt({
        encounterId: result?.encounterId ?? pre.encounterId,
        paymentId: result?.paymentId,
        jobName: '挂号小票',
      });
    }
  } catch (error) {
    if (error instanceof ScanSettleRefundedError) {
      ElMessage.warning(error.message);
      scanStatusText.value = '';
      return;
    }
    if (error instanceof ScanSettleIncompleteError) {
      ElMessage.error(error.message);
      scanStatusText.value = '银联已扣款，请补结算或银联退货，勿重复扫码';
      return;
    }
    const { code, message } = resolvePayError(error);
    // INS-015 由本页提示并展示重读区；拦截器已跳过重复 toast
    if (isInsuranceCredentialExpiredError(code, message)) {
      credentialExpiredHint.value = true;
      ElMessage.warning(message || credentialExpiredHintText.value);
    } else if (message) {
      ElMessage.error(message);
    }
  } finally {
    payLoading.value = false;
  }
}

function finishAfterPay() {
  resetState();
  emit('success');
}

defineExpose({
  open,
});
</script>

<template>
  <AppDialog
    v-model="visible"
    class="register-confirm-dialog"
    title="确认挂号"
    width="480px"
    top="8vh"
    append-to-body
    destroy-on-close
    @opened="onConfirmDialogOpened"
    @closed="onDialogClosed"
  >
    <div v-if="detail" class="register-confirm-dialog__body">
      <section class="register-confirm-dialog__block">
        <div class="register-confirm-dialog__section-title">应收金额</div>
        <div class="register-confirm-dialog__amount-value">
          ¥{{ formatMoneyDisplay(payableCashAmount) }}
        </div>
      </section>

      <section class="register-confirm-dialog__block">
        <div class="register-confirm-dialog__section-title">就诊信息</div>
        <div class="register-confirm-dialog__meta">
          <div class="register-confirm-dialog__meta-row">
            <span>患者</span>
            <span class="break-all font-medium">{{ patientSummary }}</span>
          </div>
          <div class="register-confirm-dialog__meta-row">
            <span>科室 / 医生</span>
            <span class="break-all">{{ deptDoctorSummary }}</span>
          </div>
          <div class="register-confirm-dialog__meta-row">
            <span>费用性质</span>
            <span class="inline-flex flex-wrap items-center gap-1 break-all">
              <span>{{ displayDash(detail.contractLabel) }}</span>
              <InsutypeCashierTag :insutype="detail.insutype" />
            </span>
          </div>
          <div class="register-confirm-dialog__meta-row">
            <span>挂号类型</span>
            <span class="break-all">{{ displayDash(detail.serviceTypeLabel) }}</span>
          </div>
        </div>
      </section>

      <section v-if="insurancePreSettled" class="register-confirm-dialog__block">
        <div class="register-confirm-dialog__section-title">医保分担</div>
        <div class="register-confirm-dialog__ins-grid">
          <div class="register-confirm-dialog__ins-cell">
            <span>基金支付</span>
            <span>¥{{ formatMoneyDisplay(insuranceFundPay) }}</span>
          </div>
          <div class="register-confirm-dialog__ins-cell">
            <span>个账支付</span>
            <span>¥{{ formatMoneyDisplay(insuranceAcctPay) }}</span>
          </div>
          <div class="register-confirm-dialog__ins-cell">
            <span>起付线</span>
            <span>¥{{ formatMoneyDisplay(insuranceActPayDedc) }}</span>
          </div>
          <div v-if="showConfirmCvlservBenefit" class="register-confirm-dialog__ins-cell">
            <span>公务员待遇</span>
            <span>是</span>
          </div>
          <div v-if="showConfirmCvlservBenefit" class="register-confirm-dialog__ins-cell">
            <span>公务员医疗补助</span>
            <span>¥{{ formatMoneyDisplay(insuranceCvlservPay) }}</span>
          </div>
        </div>
        <ElAlert
          v-if="showRescanSection && (credentialStale || credentialExpiredHint)"
          class="register-confirm-dialog__alert"
          type="warning"
          :closable="false"
          show-icon
          :title="credentialExpiredHintText"
        />
        <div v-if="showRescanSection" class="register-confirm-dialog__rescan">
          <ElButton
            plain
            :loading="refreshLoading"
            :disabled="payLoading"
            @click="handleRescanAndRefresh"
          >
            {{ credentialRescanButtonLabel }}
          </ElButton>
        </div>
      </section>

      <section class="register-confirm-dialog__block">
        <div class="register-confirm-dialog__section-title">支付方式</div>
        <MultiPaymentDetailRows
          v-if="showCashPaySection"
          v-model="paymentDetailRows"
          :pay-channel-options="effectivePayChannelOptions"
          :receivable-amount="payableCashAmount"
          :disabled="payLoading"
        />
        <p v-else class="register-confirm-dialog__zero-hint">{{ zeroPayHint }}</p>
        <div v-if="showScanPaySection" class="register-confirm-dialog__scan">
          <ElInput
            ref="scanCodeInputRef"
            v-model="scanCode"
            clearable
            placeholder="请扫码或输入付款码（仅扫码行金额），回车确认缴费"
            @keyup.enter="executeRegisterPayment"
          />
          <p v-if="scanStatusText" class="register-confirm-dialog__scan-status">
            {{ scanStatusText }}
          </p>
        </div>
      </section>
    </div>

    <template #footer>
      <div class="register-confirm-dialog__footer">
        <WorkInjuryFilingDetailAction
          v-if="showWorkInjuryFiling"
          link
          :encounter-id="workInjuryEncounterId"
          :contract-id="workInjuryContractId"
          :injure-affirm-id-hint="workInjuryInjureAffirmId"
        />
        <div v-else class="register-confirm-dialog__footer-spacer" />
        <div class="register-confirm-dialog__footer-actions">
          <ElButton :disabled="payLoading || refreshLoading" @click="handleCancelDialog">
            取消
          </ElButton>
          <ElButton
            type="primary"
            :loading="payLoading"
            :disabled="refreshLoading"
            @click="executeRegisterPayment"
          >
            确认缴费
          </ElButton>
        </div>
      </div>
    </template>
  </AppDialog>
</template>

<style scoped>
/* 样式基线：字 ≥13、间距 8/16、线框 #b0b5bf、圆角 6、字重 ≤600、无 small */
.register-confirm-dialog__body {
  max-height: min(520px, 64vh);
  overflow-x: hidden;
  overflow-y: auto;
  font-size: 14px;
  line-height: 22px;
  color: var(--el-text-color-primary);
  text-align: left;
}

.register-confirm-dialog__block {
  padding-bottom: 16px;
  margin-bottom: 16px;
  border-bottom: 1px solid #b0b5bf;
}

.register-confirm-dialog__block:last-child {
  padding-bottom: 0;
  margin-bottom: 0;
  border-bottom: 0;
}

.register-confirm-dialog__section-title {
  margin-bottom: 8px;
  font-size: 15px;
  font-weight: 600;
  line-height: 24px;
  color: var(--el-text-color-primary);
}

.register-confirm-dialog__amount-value {
  font-size: 22px;
  font-weight: 600;
  line-height: 28px;
  color: var(--el-color-primary);
  font-variant-numeric: tabular-nums;
}

.register-confirm-dialog__meta {
  display: grid;
  gap: 10px;
  padding: 0;
}

.register-confirm-dialog__meta-row {
  display: grid;
  grid-template-columns: 112px minmax(0, 1fr);
  gap: 12px;
  align-items: baseline;
  font-size: 14px;
  line-height: 22px;
}

.register-confirm-dialog__meta-row > span:first-child {
  font-size: 13px;
  font-weight: 500;
  color: var(--el-text-color-regular);
  text-align: left;
}

.register-confirm-dialog__meta-row > span:last-child {
  min-width: 0;
  color: var(--el-text-color-primary);
  text-align: left;
}

.register-confirm-dialog__ins-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px 16px;
}

.register-confirm-dialog__ins-cell {
  display: flex;
  gap: 8px;
  align-items: baseline;
  justify-content: space-between;
  min-width: 0;
  font-size: 14px;
  line-height: 22px;
}

.register-confirm-dialog__ins-cell > span:first-child {
  flex: 0 0 auto;
  font-size: 13px;
  font-weight: 500;
  color: var(--el-text-color-regular);
}

.register-confirm-dialog__ins-cell > span:last-child {
  min-width: 0;
  font-weight: 600;
  color: var(--el-text-color-primary);
  text-align: right;
  font-variant-numeric: tabular-nums;
  word-break: break-all;
}

@media (max-width: 420px) {
  .register-confirm-dialog__ins-grid {
    grid-template-columns: 1fr;
  }
}

.register-confirm-dialog__alert {
  margin-top: 12px;
}

.register-confirm-dialog__rescan {
  margin-top: 8px;
}

.register-confirm-dialog__zero-hint {
  margin: 0;
  font-size: 13px;
  line-height: 20px;
  color: var(--el-text-color-regular);
}

.register-confirm-dialog__scan {
  margin-top: 8px;
}

.register-confirm-dialog__scan-status {
  margin: 8px 0 0;
  font-size: 13px;
  line-height: 20px;
  color: var(--el-color-primary);
}

.register-confirm-dialog__footer {
  display: flex;
  gap: 8px;
  align-items: center;
  justify-content: space-between;
  width: 100%;
}

.register-confirm-dialog__footer-spacer {
  flex: 1 1 auto;
  min-width: 0;
}

.register-confirm-dialog__footer-actions {
  display: flex;
  flex-shrink: 0;
  gap: 8px;
  justify-content: flex-end;
}

/* 弹层内录入控件边框与全站表单统一 */
.register-confirm-dialog__body :deep(.el-input__wrapper),
.register-confirm-dialog__body :deep(.el-select__wrapper) {
  min-height: var(--form-control-height, var(--el-component-size));
  box-shadow: 0 0 0 1px #b0b5bf inset;
}

.register-confirm-dialog__body :deep(.el-input__wrapper:hover),
.register-confirm-dialog__body :deep(.el-select__wrapper:hover) {
  box-shadow: 0 0 0 1px var(--el-color-primary-light-5) inset;
}

.register-confirm-dialog__body :deep(.el-input__wrapper.is-focus),
.register-confirm-dialog__body :deep(.el-select__wrapper.is-focused) {
  box-shadow: 0 0 0 1px var(--el-color-primary) inset;
}

.register-confirm-dialog__body :deep(.multi-pay-rows__hint) {
  font-size: 13px;
  line-height: 20px;
  color: var(--el-text-color-regular);
}

.register-confirm-dialog__body :deep(.multi-pay-rows__footer) {
  gap: 8px;
}
</style>
