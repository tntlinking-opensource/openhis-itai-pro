/**
 * 医保半退「重收」：先自动重开签发 →（短时效院点先 3101）→ 读卡后立刻预结算 → 确认收费 → 收口。
 * 卡密/展码有平台短时效，禁止在读卡后再做重开或其它慢活。
 */
import type { ComputedRef, Ref } from 'vue';

import type {
  PendingChargeItemRowDto,
  PreSettleOutpatientChargesResponse,
} from '#/api/outpatient-charge/outpatient-charge.types';
import type { OutpatientRefundQueueRowDto } from '#/api/outpatient-refund/outpatient-refund.types';

import { nextTick, ref, unref } from 'vue';

import dayjs from 'dayjs';
import { ElMessage } from 'element-plus';

import {
  httpConfirmOutpatientChargeSettlement,
  httpConfirmOutpatientInsuranceBeforeScan,
  httpPreSettleOutpatientCharges,
} from '#/api/outpatient-charge/outpatient-charge.http';
import {
  httpCompleteOutpatientHalfRefundRecharge,
  httpPrepareOutpatientHalfRefundRecharge,
} from '#/api/outpatient-refund/outpatient-refund.http';
import { runOpDetailAuditGate } from '#/chs/composables/use-detail-audit-gate';
import type { DetailAuditRemindDialogExpose } from '#/chs/composables/use-detail-audit-gate';
import { resolveInsuranceContractById } from '#/chs/utils/resolve-insurance-contract-bus-no';
import {
  alignCashPaymentRowsToReceivable,
  buildCashPaymentDetailsForSubmit,
  hasScanPayInCashPaymentRows,
  resolveExclusiveScanPayRowAmount,
  seedCashPaymentDetailRows,
  type CashPaymentDetailRow,
  validateCashPaymentDetailsAgainstReceivable,
} from '#/utils/payment/multi-payment-details';
import {
  FALLBACK_DEFAULT_PAY_CHANNEL,
  resolveCollectPayChannelCode,
  type PayChannelOption,
} from '#/utils/payment/payment-channel-options';
import {
  clearCachedClientScanResult,
  hasCachedClientScanSuccess,
} from '#/utils/payment/scan-settle-cache';
import { submitScanPayment } from '#/utils/payment/submit-scan-payment';
import { isChsJilinUi, isChsTongliaoUi } from '#/utils/project-optional-modules';
import { YB_CARD_CIPHER_PLATFORM_TTL_SECONDS } from '#/views/outpatient/charge/register/services/register-insurance-credential';

import type { ChargeProgressStep } from '../charge/charge-progress-dialog.vue';
import { OUTPATIENT_CHARGE_SETTLE_OUTCOME_COMPLETED } from '../charge/outpatient-charge.constants';
import {
  chooseOutpatientChargeInsuranceMedium,
  outpatientChargeReadCredentialFailHint,
  outpatientChargeReadCredentialHint,
  outpatientChargeReadCredentialLabel,
  resolveOutpatientChargeInsuranceContext,
  type OutpatientChargeInsuranceMedium,
} from '../charge/use-outpatient-charge-insurance';

export function useHalfRefundRechargeSettle(options: {
  currentQueueRow: ComputedRef<null | OutpatientRefundQueueRowDto> | Ref<null | OutpatientRefundQueueRowDto>;
  detailAuditDialogRef: Ref<DetailAuditRemindDialogExpose | null | undefined>;
  loadAfterSuccess: () => Promise<void>;
  payChannelOptions: Ref<PayChannelOption[]>;
  refreshUnionPayCapabilities: () => Promise<void>;
  scanPayEnabled: ComputedRef<boolean> | Ref<boolean>;
  selectedEncounterId: Ref<null | string | undefined>;
}) {
  const rechargeLoading = ref(false);
  const rechargeConfirmLoading = ref(false);
  const rechargeSettlementVisible = ref(false);
  const rechargeProgressVisible = ref(false);
  const rechargeProgressTitle = ref('重收处理中');
  const rechargeProgressSteps = ref<ChargeProgressStep[]>([]);
  const rechargeProgressActiveIndex = ref(0);
  const rechargeProgressDetail = ref('');
  const rechargePreSettleSnapshot = ref<null | PreSettleOutpatientChargesResponse>(null);
  const rechargePaymentDetailRows = ref<CashPaymentDetailRow[]>(
    seedCashPaymentDetailRows(0, FALLBACK_DEFAULT_PAY_CHANNEL),
  );
  const rechargeLockedChargeItemIds = ref<string[]>([]);
  const rechargeOriginalPaymentId = ref<null | string>(null);
  const rechargeInsuranceBalc = ref<null | number | string>(null);
  const rechargeScanCode = ref('');
  const rechargeScanStatusText = ref('');
  const rechargeInsuranceReversedLock = ref(false);

  const openRechargeProgress = (title: string, steps: ChargeProgressStep[], detail: string) => {
    rechargeProgressTitle.value = title;
    rechargeProgressSteps.value = steps;
    rechargeProgressActiveIndex.value = 0;
    rechargeProgressDetail.value = detail;
    rechargeProgressVisible.value = true;
  };

  const setRechargeProgressStep = (index: number, detail: string) => {
    rechargeProgressActiveIndex.value = index;
    rechargeProgressDetail.value = detail;
  };

  const closeRechargeProgress = () => {
    rechargeProgressVisible.value = false;
    rechargeProgressDetail.value = '';
  };

  /**
   * 构建读卡/预结算用的合成待收行（合同已解析）。
   */
  const buildInsuranceContextRows = (contractId: string): PendingChargeItemRowDto[] => [
    {
      accountId: '0',
      chargeItemId: '0',
      // 市医保合同类（CHARGE_TYPE_CATEGORY.MUNICIPAL_INSURANCE），供 selectionIncludesInsuranceItems
      contractCategoryCode: '4',
      contractId,
      feeNatureDisplay: '医保',
    },
  ];

  /** 吉林/通辽：卡密短时效，慢活（重开/3101）不得夹在读卡与预结算之间。 */
  const shouldDeferCardUntilPreSettle = () => isChsJilinUi() || isChsTongliaoUi();

  const readCardStepLabel = (medium: OutpatientChargeInsuranceMedium) => {
    const action = outpatientChargeReadCredentialLabel(medium);
    if (shouldDeferCardUntilPreSettle()) {
      return `${action}（卡密约 ${YB_CARD_CIPHER_PLATFORM_TTL_SECONDS} 秒，供预结算）`;
    }
    return action;
  };

  /**
   * 医保半退重收入口：自动重开签发利索 → 再读卡预结算 → 打开确认收费弹窗。
   */
  const handleHalfRefundRecharge = async (params: {
    insuranceContractId?: null | string;
    originalPaymentId: string;
  }) => {
    const eid = String(unref(options.selectedEncounterId) ?? '').trim();
    if (!eid) {
      ElMessage.warning('请先选择就诊');
      return;
    }
    if (!params.originalPaymentId) {
      ElMessage.warning('当前没有待重收的医保半退支付');
      return;
    }

    // Gate：先选介质（不占卡密），再开进度；读卡必须排在重开/3101 之后。
    const insuranceMedium = await chooseOutpatientChargeInsuranceMedium();
    if (!insuranceMedium) {
      return;
    }

    const deferCard = shouldDeferCardUntilPreSettle();
    const progressSteps: ChargeProgressStep[] = deferCard
      ? [
          { key: 'prepare', label: '自动重开签发' },
          { key: 'detail-audit', label: '医保事前提醒（3101）' },
          { key: 'read-card', label: readCardStepLabel(insuranceMedium) },
          { key: 'person-1101', label: '核验参保人员信息（1101）' },
          { key: 'pre-settle', label: '医保预结算通信（2201→2206）' },
          { key: 'open-dialog', label: '打开结算确认' },
        ]
      : [
          { key: 'prepare', label: '自动重开签发' },
          { key: 'read-card', label: outpatientChargeReadCredentialLabel(insuranceMedium) },
          { key: 'person-1101', label: '核验参保人员信息（1101）' },
          { key: 'detail-audit', label: '医保事前提醒（3101）' },
          { key: 'pre-settle', label: '医保预结算通信（2201→2206）' },
          { key: 'open-dialog', label: '打开结算确认' },
        ];

    const prepareStep = 0;
    const detailAuditStep = deferCard ? 1 : 3;
    const readCardStep = deferCard ? 2 : 1;
    const person1101Step = deferCard ? 3 : 2;
    const preSettleStep = 4;
    const openDialogStep = 5;

    rechargeLoading.value = true;
    let openSettlementAfterProgress = false;
    openRechargeProgress('医保半退 · 重收', progressSteps, '正在准备…');
    await nextTick();
    try {
      // Cmd：先把自动重开/签发做完，禁止读卡后再跑 regenerator（卡密会超时）。
      setRechargeProgressStep(prepareStep, '正在自动重开保留项并签发待收…');
      const prepared = await httpPrepareOutpatientHalfRefundRecharge({
        encounterId: eid,
        originalPaymentId: params.originalPaymentId,
      });
      const chargeItemIds = (prepared.rechargedChargeItemIds ?? [])
        .map((id) => String(id ?? '').trim())
        .filter((id) => id !== '');
      if (chargeItemIds.length === 0) {
        ElMessage.warning('自动重开未生成待收行');
        return;
      }
      const contractId = String(
        prepared.contractId ?? params.insuranceContractId ?? '',
      ).trim();
      if (!contractId) {
        ElMessage.warning('缺少医保合同，无法读卡重收');
        return;
      }
      setRechargeProgressStep(prepareStep, '自动重开签发完成');

      const resolved = await resolveInsuranceContractById(contractId);
      const insuranceRows = buildInsuranceContextRows(contractId);

      // 吉林/通辽：3101 仅带合同，慢活不占卡密；其它院点仍读卡后再 3101。
      if (deferCard) {
        setRechargeProgressStep(detailAuditStep, '医保事前提醒分析中（3101），请稍候…');
        try {
          const { continued } = await runOpDetailAuditGate({
            params: {
              encounterId: eid,
              chargeItemIds,
              contractId,
              contractBusNo: resolved?.contractBusNo,
              trigScen: '7',
            },
            dialogRef: options.detailAuditDialogRef,
          });
          if (!continued) {
            ElMessage.info('已按事前提醒返回修改，未继续预结算');
            return;
          }
        } catch (error) {
          const message = error instanceof Error ? error.message : '事前提醒失败';
          ElMessage.error(message);
          return;
        }
      }

      // 读卡+1101：卡密时效从此刻起算，后面只能立刻预结算。
      const insuranceCtx = await resolveOutpatientChargeInsuranceContext(insuranceRows, {
        medium: insuranceMedium,
        patient: {
          patientName: unref(options.currentQueueRow)?.patientName ?? undefined,
        },
        onPhase: (phase) => {
          if (phase === 'plugin' || phase === 'read-card') {
            setRechargeProgressStep(
              readCardStep,
              outpatientChargeReadCredentialHint(insuranceMedium),
            );
            return;
          }
          setRechargeProgressStep(person1101Step, '正在核验参保人员信息（1101）…');
        },
      });
      if (!insuranceCtx?.psnNo) {
        ElMessage.warning(outpatientChargeReadCredentialFailHint(insuranceMedium));
        return;
      }
      rechargeInsuranceBalc.value =
        insuranceCtx.balc === undefined || insuranceCtx.balc === null || insuranceCtx.balc === ''
          ? null
          : insuranceCtx.balc;

      if (!deferCard) {
        setRechargeProgressStep(detailAuditStep, '医保事前提醒分析中（3101），请稍候…');
        try {
          const { continued } = await runOpDetailAuditGate({
            params: {
              encounterId: eid,
              chargeItemIds,
              contractId: insuranceCtx.contractId,
              contractBusNo: resolved?.contractBusNo,
              trigScen: '7',
              psnNo: insuranceCtx.psnNo,
              insuplcAdmdvs: insuranceCtx.insuplcAdmdvs,
              insutype: insuranceCtx.insutype,
              mdtrtCertType: insuranceCtx.ybMediumType,
              mdtrtCertNo: insuranceCtx.ybCardInfo,
            },
            dialogRef: options.detailAuditDialogRef,
          });
          if (!continued) {
            ElMessage.info('已按事前提醒返回修改，未继续预结算');
            return;
          }
        } catch (error) {
          const message = error instanceof Error ? error.message : '事前提醒失败';
          ElMessage.error(message);
          return;
        }
      }

      // 读卡后立刻 2201→2206，中间禁止再插入重开/弹窗慢活。
      setRechargeProgressStep(preSettleStep, '医保预结算通信中（2201→2206），请稍候…');
      const preRes = await httpPreSettleOutpatientCharges({
        chargeItemIds,
        encounterId: eid,
        psnNo: insuranceCtx.psnNo,
        payerCertno: insuranceCtx.payerCertno,
        payerPsnName: insuranceCtx.payerPsnName,
        ybMediumType: insuranceCtx.ybMediumType,
        ybCardInfo: insuranceCtx.ybCardInfo,
        insuplcAdmdvs: insuranceCtx.insuplcAdmdvs,
        insutype: insuranceCtx.insutype,
        contractId: insuranceCtx.contractId,
      });
      rechargePreSettleSnapshot.value = preRes;
      rechargeLockedChargeItemIds.value = chargeItemIds;
      rechargeOriginalPaymentId.value = params.originalPaymentId;
      const cashPay = Number(preRes.displayAmount ?? 0);
      rechargePaymentDetailRows.value = seedCashPaymentDetailRows(
        cashPay,
        resolveCollectPayChannelCode(cashPay, options.payChannelOptions.value),
      );
      setRechargeProgressStep(openDialogStep, '预结算完成，即将打开确认窗口…');
      openSettlementAfterProgress = true;
    } catch (error: unknown) {
      const message = error instanceof Error ? error.message : '重收预结算失败';
      ElMessage.error(message);
    } finally {
      closeRechargeProgress();
      rechargeLoading.value = false;
    }
    if (openSettlementAfterProgress) {
      await nextTick();
      await new Promise((resolve) => window.setTimeout(resolve, 80));
      rechargeInsuranceReversedLock.value = false;
      rechargeSettlementVisible.value = true;
    }
  };

  /**
   * 确认收费弹窗：与门诊收费同构（2207→扫码→院内落账），成功后再收口半退标记。
   */
  const handleConfirmRechargeSettlement = async () => {
    const snap = rechargePreSettleSnapshot.value;
    const eid = String(unref(options.selectedEncounterId) ?? '').trim();
    const originalPaymentId = rechargeOriginalPaymentId.value;
    if (!snap || !eid || !originalPaymentId) {
      return;
    }
    if (rechargeInsuranceReversedLock.value) {
      ElMessage.warning('医保结算已冲正，请关闭后重新重收，勿再次扫码');
      return;
    }
    const cashPay = Number(snap.displayAmount ?? 0);
    let payableCash = Number.isFinite(cashPay) ? cashPay : 0;
    const needScanPay =
      payableCash > 0.001 && hasScanPayInCashPaymentRows(rechargePaymentDetailRows.value);
    const halfSuccessLocked = hasCachedClientScanSuccess(snap.paymentDraftId);
    if (needScanPay && !halfSuccessLocked && !rechargeScanCode.value.trim()) {
      ElMessage.warning('请输入付款码');
      return;
    }

    const hasChsInsuranceSettle = Boolean(
      snap.ybChrgBchno ||
        (snap.insuranceGroups?.some((g) => String(g.chrgBchno ?? '').trim()) ?? false),
    );
    const chsBeforeScan = hasChsInsuranceSettle && needScanPay;
    const progressSteps: ChargeProgressStep[] = [];
    if (chsBeforeScan) {
      progressSteps.push({ key: 'yb-2207', label: '医保正式结算（2207）' });
    }
    if (needScanPay) {
      progressSteps.push({ key: 'scan-pay', label: '银联扫码支付' });
    }
    if (hasChsInsuranceSettle && !chsBeforeScan) {
      progressSteps.push({ key: 'yb-2207', label: '医保正式结算（2207）' });
    }
    progressSteps.push({ key: 'local-settle', label: '院内落账' });
    progressSteps.push({ key: 'half-complete', label: '半退重收收口' });

    rechargeConfirmLoading.value = true;
    rechargeScanStatusText.value = '';
    openRechargeProgress('正在确认重收', progressSteps, '请稍候，勿重复点击…');
    await nextTick();
    let step = 0;
    let chs2207BeforeScanDone = false;
    try {
      const insuranceGroupBchnos =
        snap.insuranceGroups
          ?.map((group) => String(group.chrgBchno ?? '').trim())
          .filter((value) => value.length > 0) ?? [];

      if (chsBeforeScan) {
        setRechargeProgressStep(step, '医保正式结算通信中（2207）…');
        const expectedBatches =
          insuranceGroupBchnos.length > 0 ? insuranceGroupBchnos.length : snap.ybChrgBchno ? 1 : 0;
        const ybConfirm = await httpConfirmOutpatientInsuranceBeforeScan({
          paymentDraftId: String(snap.paymentDraftId),
          encounterId: eid,
          ...(insuranceGroupBchnos.length > 0
            ? { ybChrgBchnos: insuranceGroupBchnos }
            : snap.ybChrgBchno
              ? { ybChrgBchno: snap.ybChrgBchno }
              : {}),
        });
        if (expectedBatches > 0 && (ybConfirm?.confirmedBatchCount ?? 0) < expectedBatches) {
          ElMessage.error('医保结算批次不完整，请勿扫码，请重试确认收费');
          return;
        }
        if (ybConfirm?.patientCashAmount != null && ybConfirm.patientCashAmount !== '') {
          const ybCash = Number(ybConfirm.patientCashAmount);
          if (Number.isFinite(ybCash)) {
            payableCash = Math.max(0, ybCash);
          }
        }
        if (!alignCashPaymentRowsToReceivable(rechargePaymentDetailRows.value, payableCash)) {
          ElMessage.warning('医保确认后个人现金已变，请关闭后重新预结算并调整支付明细');
          return;
        }
        chs2207BeforeScanDone = true;
        step += 1;
      }

      if (payableCash > 0.001) {
        const detailError = validateCashPaymentDetailsAgainstReceivable(
          rechargePaymentDetailRows.value,
          payableCash,
        );
        if (detailError) {
          ElMessage.warning(detailError);
          return;
        }
      }

      let clientScanResult;
      const scanRowAmount = resolveExclusiveScanPayRowAmount(rechargePaymentDetailRows.value);
      if (needScanPay && scanRowAmount != null && scanRowAmount > 0.001) {
        await options.refreshUnionPayCapabilities();
        if (!unref(options.scanPayEnabled)) {
          ElMessage.error('请启动本地客户端（Zxplat.Win）并确认银联组件已安装');
          return;
        }
        setRechargeProgressStep(step, '等待银联支付结果…');
        rechargeScanStatusText.value = '等待支付结果…';
        const scanOutcome = await submitScanPayment({
          paymentDraftId: snap.paymentDraftId,
          amount: scanRowAmount,
          scanCode: rechargeScanCode.value,
        });
        clientScanResult = scanOutcome.clientScanResult;
        rechargeScanStatusText.value = `支付成功${
          scanOutcome.clientScanResult.tradeNo
            ? `，单号 ${scanOutcome.clientScanResult.tradeNo}`
            : ''
        }`;
        step += 1;
      }

      const paymentDetails =
        payableCash > 0.001
          ? buildCashPaymentDetailsForSubmit(rechargePaymentDetailRows.value)
          : [
              {
                amount: 0,
                payChannelCode: FALLBACK_DEFAULT_PAY_CHANNEL,
              },
            ];
      setRechargeProgressStep(step, '医保确认与院内落账中…');
      const settleBody = {
        billDate: dayjs().format('YYYY-MM-DD HH:mm:ss'),
        chargeItemIds: rechargeLockedChargeItemIds.value,
        encounterId: eid,
        outcomeEnum: OUTPATIENT_CHARGE_SETTLE_OUTCOME_COMPLETED,
        paymentDetails,
        paymentDraftId: snap.paymentDraftId,
        ...(insuranceGroupBchnos.length > 0
          ? { ybChrgBchnos: insuranceGroupBchnos }
          : snap.ybChrgBchno
            ? { ybChrgBchno: snap.ybChrgBchno }
            : {}),
        ...(clientScanResult ? { clientScanResult } : {}),
      };
      await httpConfirmOutpatientChargeSettlement(settleBody);
      clearCachedClientScanResult(snap.paymentDraftId);
      step += 1;

      setRechargeProgressStep(step, '半退重收收口中…');
      await httpCompleteOutpatientHalfRefundRecharge({
        encounterId: eid,
        originalPaymentId,
        rechargedChargeItemIds: rechargeLockedChargeItemIds.value,
      });

      ElMessage.success('重收完成（已自动重开并收费）');
      rechargeSettlementVisible.value = false;
      rechargeScanCode.value = '';
      rechargeScanStatusText.value = '';
      rechargePreSettleSnapshot.value = null;
      rechargeLockedChargeItemIds.value = [];
      rechargeOriginalPaymentId.value = null;
      await options.loadAfterSuccess();
    } catch (error: unknown) {
      if (chs2207BeforeScanDone) {
        // 与收费窗同口径：扫码/落账失败后禁止在本窗盲扫；具体冲正由收费域接口侧处理提示
        rechargeInsuranceReversedLock.value = true;
      }
      const message = error instanceof Error ? error.message : '重收确认收费失败';
      ElMessage.error(message);
    } finally {
      closeRechargeProgress();
      rechargeConfirmLoading.value = false;
    }
  };

  return {
    handleConfirmRechargeSettlement,
    handleHalfRefundRecharge,
    rechargeConfirmLoading,
    rechargeInsuranceBalc,
    rechargeLoading,
    rechargePaymentDetailRows,
    rechargePreSettleSnapshot,
    rechargeProgressActiveIndex,
    rechargeProgressDetail,
    rechargeProgressSteps,
    rechargeProgressTitle,
    rechargeProgressVisible,
    rechargeScanCode,
    rechargeScanStatusText,
    rechargeSettlementVisible,
    rechargeLockedChargeItemIds,
  };
}
