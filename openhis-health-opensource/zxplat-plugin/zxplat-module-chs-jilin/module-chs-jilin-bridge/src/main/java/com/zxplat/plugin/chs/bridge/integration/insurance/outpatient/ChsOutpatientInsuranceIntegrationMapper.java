/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.bridge.integration.insurance.outpatient;

import com.zxplat.plugin.chs.domain.outpatient.command.OpConfirmSettleCommand;
import com.zxplat.plugin.chs.domain.outpatient.result.OpConfirmSettleResult;
import com.zxplat.plugin.chs.domain.outpatient.command.OpCorrectSettleCommand;
import com.zxplat.plugin.chs.domain.outpatient.command.OpPlatformRegistrationCommand;
import com.zxplat.plugin.chs.domain.outpatient.result.OpPlatformRegistrationResult;
import com.zxplat.plugin.chs.domain.outpatient.command.OpPreSettleBatchCommand;
import com.zxplat.plugin.chs.domain.outpatient.result.OpPreSettleBatchResult;
import com.zxplat.plugin.chs.domain.outpatient.command.OpPreSettleCommand;
import com.zxplat.plugin.chs.domain.outpatient.result.OpFeeLineCutResult;
import com.zxplat.plugin.chs.domain.outpatient.result.OpPreSettleGroupResult;
import com.zxplat.plugin.chs.domain.outpatient.result.OpPreSettleResult;
import com.zxplat.plugin.chs.domain.outpatient.command.OpRevokeFeeDetailCommand;
import com.zxplat.plugin.chs.domain.outpatient.command.OpRevokePlatformRegistrationCommand;
import com.zxplat.plugin.chs.domain.outpatient.result.OpRevokePlatformRegistrationResult;
import com.zxplat.plugin.chs.domain.outpatient.command.OpRevokeSettleCommand;
import com.zxplat.plugin.chs.domain.outpatient.result.OpRevokeSettleResult;
import com.zxplat.plugin.chs.domain.outpatient.command.OpSelfPayRollup;
import com.zxplat.plugin.chs.domain.outpatient.result.OpSettleRecordResult;
import com.zxplat.plugin.chs.domain.settlement.entity.YbSettlementRecord;
import com.zxplat.domain.infrastructure.integration.insurance.outpatient.ExtensionIn.OutpatientChargeConfirmExtensionIn;
import com.zxplat.domain.infrastructure.integration.insurance.outpatient.ExtensionIn.OutpatientChargeCorrectSettleExtensionIn;
import com.zxplat.domain.infrastructure.integration.insurance.outpatient.ExtensionIn.OutpatientChargePreSettleBatchExtensionIn;
import com.zxplat.domain.infrastructure.integration.insurance.outpatient.ExtensionIn.OutpatientChargePreSettleExtensionIn;
import com.zxplat.domain.infrastructure.integration.insurance.outpatient.ExtensionIn.OutpatientChargeRevokeFeeDetailExtensionIn;
import com.zxplat.domain.infrastructure.integration.insurance.outpatient.ExtensionIn.OutpatientChargeRevokeSettleExtensionIn;
import com.zxplat.domain.infrastructure.integration.insurance.outpatient.ExtensionIn.OutpatientRegistrationPlatformExtensionIn;
import com.zxplat.domain.infrastructure.integration.insurance.outpatient.ExtensionOut.OutpatientChargeConfirmExtensionOut;
import com.zxplat.domain.infrastructure.integration.insurance.outpatient.ExtensionOut.OutpatientChargeFeeLineCutExtensionOut;
import com.zxplat.domain.infrastructure.integration.insurance.outpatient.ExtensionOut.OutpatientChargePreSettleBatchExtensionOut;
import com.zxplat.domain.infrastructure.integration.insurance.outpatient.ExtensionOut.OutpatientChargePreSettleGroupExtensionOut;
import com.zxplat.domain.infrastructure.integration.insurance.outpatient.ExtensionOut.OutpatientChargePreSettleExtensionOut;
import com.zxplat.domain.infrastructure.integration.insurance.outpatient.ExtensionOut.OutpatientChargeRevokeSettleExtensionOut;
import com.zxplat.domain.infrastructure.integration.insurance.outpatient.ExtensionOut.OutpatientChargeSelfPayRollupExtensionOut;
import com.zxplat.domain.infrastructure.integration.insurance.outpatient.ExtensionOut.OutpatientChargeSettlementRecordExtensionOut;
import com.zxplat.domain.infrastructure.integration.insurance.outpatient.ExtensionOut.OutpatientRegistrationPlatformExtensionOut;

import java.util.ArrayList;
import java.util.List;

/**
 * Health 门诊结算/挂号 ExtensionIn/Out ↔ chs domain Command/Result 双向映射。
 *
 * <p>入向：{@code OutpatientCharge*ExtensionIn} / {@code OutpatientRegistration*ExtensionIn}
 * → {@code Op*Command}；出向：{@code Op*Result} → {@code OutpatientCharge*ExtensionOut} /
 * {@code OutpatientRegistration*ExtensionOut}。</p>
 */
public final class ChsOutpatientInsuranceIntegrationMapper {

    private ChsOutpatientInsuranceIntegrationMapper() {
    }

    public static OpPreSettleCommand toPartialPreSettleCommand(OutpatientChargePreSettleExtensionIn command) {
        if (command == null) {
            return null;
        }
        return new OpPreSettleCommand()
            .setEncounterId(command.getEncounterId())
            .setChargeItemIds(command.getChargeItemIds())
            .setContractId(command.getContractId())
            .setPaymentDraftId(command.getPaymentDraftId())
            .setMdtrtCertType(command.getPayerCertType())
            .setMdtrtCertNo(command.getPayerCertNo())
            .setPsnNo(command.getInsuredPersonNo())
            .setInsuplcAdmdvs(command.getInsuplcAdmdvs())
            .setInsutype(command.getInsutype())
            .setMedType(command.getMedType())
            .setAcctUsedFlag(command.getAcctUsedFlag());
    }

    public static OpPreSettleBatchCommand toPreSettleBatchCommand(OutpatientChargePreSettleBatchExtensionIn command) {
        if (command == null) {
            return null;
        }
        return new OpPreSettleBatchCommand()
            .setEncounterId(command.getEncounterId())
            .setChargeItemIds(command.getChargeItemIds())
            .setContractId(command.getContractId())
            .setPaymentDraftId(command.getPaymentDraftId())
            .setMdtrtCertType(command.getPayerCertType())
            .setMdtrtCertNo(command.getPayerCertNo())
            .setPsnNo(command.getInsuredPersonNo())
            .setInsuplcAdmdvs(command.getInsuplcAdmdvs())
            .setInsutype(command.getInsutype());
    }

    public static OutpatientChargePreSettleExtensionOut toExtensionPreSettleOut(OpPreSettleResult result) {
        OutpatientChargePreSettleExtensionOut out = new OutpatientChargePreSettleExtensionOut();
        if (result == null) {
            return out;
        }
        out.setPreSettleId(result.getPreSettleId());
        out.setChargeBatchNo(result.getChrgBchno());
        out.setEncounterPlatformId(result.getMdtrtId());
        out.setMedfeeSumamt(result.getMedfeeSumamt());
        out.setFundPaySumamt(result.getFundPaySumamt());
        out.setAcctPay(result.getAcctPay());
        out.setAcctMulaidPay(result.getAcctMulaidPay());
        out.setPsnCashPay(result.getPsnCashPay());
        // 展示透传：起付线/共济/公务员标志与补助（不参与 health 应收重算）
        out.setActPayDedc(result.getActPayDedc());
        out.setCvlservFlag(result.getCvlservFlag());
        out.setCvlservPay(result.getCvlservPay());
        out.setHifpPay(result.getHifpPay());
        out.setOthPay(result.getOthPay());
        // 展示透传：大病/救助等基金与政策口径（不参与 health 应收重算）
        out.setHifesPay(result.getHifesPay());
        out.setHifmiPay(result.getHifmiPay());
        out.setHifobPay(result.getHifobPay());
        out.setMafPay(result.getMafPay());
        out.setHifdmPay(result.getHifdmPay());
        out.setFulamtOwnpayAmt(result.getFulamtOwnpayAmt());
        out.setOverlmtSelfpay(result.getOverlmtSelfpay());
        out.setPreselfpayAmt(result.getPreselfpayAmt());
        out.setInscpScpAmt(result.getInscpScpAmt());
        out.setPsnPartAmt(result.getPsnPartAmt());
        out.setHospPartAmt(result.getHospPartAmt());
        return out;
    }

    public static OutpatientChargePreSettleBatchExtensionOut toExtensionPreSettleBatchOut(OpPreSettleBatchResult result) {
        OutpatientChargePreSettleBatchExtensionOut out = new OutpatientChargePreSettleBatchExtensionOut();
        if (result == null) {
            return out;
        }
        out.setTotalPsnCashPay(result.getTotalPsnCashPay());
        if (result.getSelfPayRollup() != null) {
            OpSelfPayRollup rollup = result.getSelfPayRollup();
            OutpatientChargeSelfPayRollupExtensionOut neutralRollup = new OutpatientChargeSelfPayRollupExtensionOut();
            neutralRollup.setAccountId(rollup.getAccountId());
            neutralRollup.setChargeItemIds(rollup.getChargeItemIds());
            neutralRollup.setTotalAmount(rollup.getTotalAmount());
            out.setSelfPayRollup(neutralRollup);
        }
        if (result.getGroups() != null) {
            List<OutpatientChargePreSettleGroupExtensionOut> groups = new ArrayList<>();
            for (OpPreSettleGroupResult group : result.getGroups()) {
                groups.add(toExtensionGroupOut(group));
            }
            out.setGroups(groups);
        }
        return out;
    }

    public static OutpatientChargePreSettleGroupExtensionOut toExtensionGroupOut(OpPreSettleGroupResult group) {
        OutpatientChargePreSettleGroupExtensionOut out = new OutpatientChargePreSettleGroupExtensionOut();
        if (group == null) {
            return out;
        }
        out.setPreSettleId(group.getPreSettleId());
        out.setChargeBatchNo(group.getChrgBchno());
        out.setEncounterPlatformId(group.getMdtrtId());
        out.setMedfeeSumamt(group.getMedfeeSumamt());
        out.setFundPaySumamt(group.getFundPaySumamt());
        out.setAcctPay(group.getAcctPay());
        out.setAcctMulaidPay(group.getAcctMulaidPay());
        out.setPsnCashPay(group.getPsnCashPay());
        out.setActPayDedc(group.getActPayDedc());
        out.setCvlservFlag(group.getCvlservFlag());
        out.setCvlservPay(group.getCvlservPay());
        out.setHifpPay(group.getHifpPay());
        out.setOthPay(group.getOthPay());
        out.setHifesPay(group.getHifesPay());
        out.setHifmiPay(group.getHifmiPay());
        out.setHifobPay(group.getHifobPay());
        out.setMafPay(group.getMafPay());
        out.setHifdmPay(group.getHifdmPay());
        out.setFulamtOwnpayAmt(group.getFulamtOwnpayAmt());
        out.setOverlmtSelfpay(group.getOverlmtSelfpay());
        out.setPreselfpayAmt(group.getPreselfpayAmt());
        out.setInscpScpAmt(group.getInscpScpAmt());
        out.setPsnPartAmt(group.getPsnPartAmt());
        out.setHospPartAmt(group.getHospPartAmt());
        out.setGroupIndex(group.getGroupIndex());
        out.setMedType(group.getMedType());
        out.setDiseCodg(group.getDiseCodg());
        out.setAccountId(group.getAccountId());
        out.setChargeItemIds(group.getChargeItemIds());
        // Asm：行级 2204 分割透传，供收银估算行报销权重
        if (group.getFeeLineCuts() != null && !group.getFeeLineCuts().isEmpty()) {
            List<OutpatientChargeFeeLineCutExtensionOut> cuts = new ArrayList<>(group.getFeeLineCuts().size());
            for (OpFeeLineCutResult cut : group.getFeeLineCuts()) {
                if (cut == null || cut.getChargeItemId() == null) {
                    continue;
                }
                cuts.add(new OutpatientChargeFeeLineCutExtensionOut()
                    .setChargeItemId(cut.getChargeItemId())
                    .setDetItemFeeSumamt(cut.getDetItemFeeSumamt())
                    .setSelfpayProp(cut.getSelfpayProp())
                    .setFulamtOwnpayAmt(cut.getFulamtOwnpayAmt())
                    .setOverlmtAmt(cut.getOverlmtAmt())
                    .setPreselfpayAmt(cut.getPreselfpayAmt())
                    .setInscpScpAmt(cut.getInscpScpAmt())
                    .setChrgitmLv(cut.getChrgitmLv()));
            }
            out.setFeeLineCuts(cuts);
        }
        return out;
    }

    public static OpConfirmSettleCommand toConfirmCommand(OutpatientChargeConfirmExtensionIn command) {
        if (command == null) {
            return null;
        }
        return new OpConfirmSettleCommand()
            .setPaymentDraftId(command.getPaymentDraftId())
            .setChrgBchno(command.getChargeBatchNo());
    }

    public static OutpatientChargeConfirmExtensionOut toExtensionConfirmOut(OpConfirmSettleResult result) {
        OutpatientChargeConfirmExtensionOut out = new OutpatientChargeConfirmExtensionOut();
        if (result == null) {
            return out;
        }
        out.setSettlementId(result.getSetlId());
        out.setChargeBatchNo(result.getChrgBchno());
        out.setSettlementRecordId(result.getSettlementRecordId());
        out.setMdtrtId(result.getMdtrtId());
        out.setAccountId(result.getAccountId());
        out.setMedfeeSumamt(result.getMedfeeSumamt());
        out.setFundPaySumamt(result.getFundPaySumamt());
        out.setAcctPay(result.getAcctPay());
        out.setPsnCashPay(result.getPsnCashPay());
        return out;
    }

    public static OutpatientChargeSettlementRecordExtensionOut toExtensionSettlementRecord(OpSettleRecordResult result) {
        OutpatientChargeSettlementRecordExtensionOut out = new OutpatientChargeSettlementRecordExtensionOut();
        if (result == null) {
            return out;
        }
        out.setSettlementRecordId(result.getSettlementRecordId());
        out.setPaymentId(result.getPaymentId());
        out.setPreSettleId(result.getPreSettleId());
        out.setContractId(result.getContractId());
        out.setAccountId(result.getAccountId());
        out.setChargeBatchNo(result.getChrgBchno());
        out.setSettlementId(result.getSetlId());
        out.setEncounterPlatformId(result.getMdtrtId());
        out.setMsgid2207(result.getMsgid2207());
        out.setStatus(result.getStatus());
        out.setMedfeeSumamt(result.getMedfeeSumamt());
        out.setFulamtOwnpayAmt(result.getFulamtOwnpayAmt());
        out.setOverlmtSelfpay(result.getOverlmtSelfpay());
        out.setPreselfpayAmt(result.getPreselfpayAmt());
        out.setInscpScpAmt(result.getInscpScpAmt());
        out.setActPayDedc(result.getActPayDedc());
        out.setHifpPay(result.getHifpPay());
        out.setPoolPropSelfpay(result.getPoolPropSelfpay());
        out.setCvlservFlag(result.getCvlservFlag());
        out.setCvlservPay(result.getCvlservPay());
        out.setHifesPay(result.getHifesPay());
        out.setHifmiPay(result.getHifmiPay());
        out.setHifobPay(result.getHifobPay());
        out.setMafPay(result.getMafPay());
        out.setHifdmPay(result.getHifdmPay());
        out.setOthPay(result.getOthPay());
        out.setFundPaySumamt(result.getFundPaySumamt());
        out.setPsnPartAmt(result.getPsnPartAmt());
        out.setAcctPay(result.getAcctPay());
        out.setPsnCashPay(result.getPsnCashPay());
        out.setHospPartAmt(result.getHospPartAmt());
        out.setBalc(result.getBalc());
        out.setAcctMulaidPay(result.getAcctMulaidPay());
        out.setClrOptins(result.getClrOptins());
        out.setClrWay(result.getClrWay());
        out.setClrType(result.getClrType());
        return out;
    }

    /**
     * {@code yb_settlement_record} → 门诊结算回执摘要（含 2206/2207 setlinfo 金额）。
     *
     * @param row 结算回执实体
     * @return 领域结果；row 为 null 时返回空对象
     */
    public static OpSettleRecordResult toSettleRecordResult(YbSettlementRecord row) {
        OpSettleRecordResult result = new OpSettleRecordResult();
        if (row == null) {
            return result;
        }
        return result
            .setSettlementRecordId(row.getId())
            .setPaymentId(row.getPaymentId())
            .setPreSettleId(row.getPreSettleId())
            .setContractId(row.getContractId())
            .setAccountId(row.getAccountId())
            .setChrgBchno(row.getChrgBchno())
            .setSetlId(row.getSetlId())
            .setMdtrtId(row.getMdtrtId())
            .setMsgid2207(row.getMsgid2207())
            .setStatus(row.getStatus())
            .setMedfeeSumamt(row.getMedfeeSumamt())
            .setFulamtOwnpayAmt(row.getFulamtOwnpayAmt())
            .setOverlmtSelfpay(row.getOverlmtSelfpay())
            .setPreselfpayAmt(row.getPreselfpayAmt())
            .setInscpScpAmt(row.getInscpScpAmt())
            .setActPayDedc(row.getActPayDedc())
            .setHifpPay(row.getHifpPay())
            .setPoolPropSelfpay(row.getPoolPropSelfpay())
            .setCvlservFlag(row.getCvlservFlag())
            .setCvlservPay(row.getCvlservPay())
            .setHifesPay(row.getHifesPay())
            .setHifmiPay(row.getHifmiPay())
            .setHifobPay(row.getHifobPay())
            .setMafPay(row.getMafPay())
            .setHifdmPay(row.getHifdmPay())
            .setOthPay(row.getOthPay())
            .setFundPaySumamt(row.getFundPaySumamt())
            .setPsnPartAmt(row.getPsnPartAmt())
            .setAcctPay(row.getAcctPay())
            .setPsnCashPay(row.getPsnCashPay())
            .setHospPartAmt(row.getHospPartAmt())
            .setBalc(row.getBalc())
            .setAcctMulaidPay(row.getAcctMulaidPay())
            .setClrOptins(row.getClrOptins())
            .setClrWay(row.getClrWay())
            .setClrType(row.getClrType());
    }

    public static OpRevokeSettleCommand toRevokeSettleCommand(OutpatientChargeRevokeSettleExtensionIn command) {
        if (command == null) {
            return null;
        }
        return new OpRevokeSettleCommand()
            .setSettlementRecordId(command.getSettlementRecordId())
            .setPaymentId(command.getPaymentId())
            .setPreSettleId(command.getPreSettleId())
            .setSetlId(command.getSettlementId());
    }

    public static OutpatientChargeRevokeSettleExtensionOut toExtensionRevokeSettleOut(OpRevokeSettleResult result) {
        OutpatientChargeRevokeSettleExtensionOut out = new OutpatientChargeRevokeSettleExtensionOut();
        if (result == null) {
            return out;
        }
        out.setSettlementRecordId(result.getSettlementRecordId());
        out.setSettlementId(result.getSetlId());
        out.setEncounterPlatformId(result.getMdtrtId());
        return out;
    }

    public static OpRevokeFeeDetailCommand toRevokeFeeDetailCommand(OutpatientChargeRevokeFeeDetailExtensionIn command) {
        if (command == null) {
            return null;
        }
        return new OpRevokeFeeDetailCommand()
            .setChrgBchno(command.getChargeBatchNo())
            .setPaymentDraftId(command.getPaymentDraftId());
    }

    public static OpCorrectSettleCommand toCorrectSettleCommand(OutpatientChargeCorrectSettleExtensionIn command) {
        if (command == null) {
            return null;
        }
        return new OpCorrectSettleCommand()
            .setSettlementRecordId(command.getSettlementRecordId())
            .setOriginalInfno(command.getOriginalInfno());
    }

    public static OpPlatformRegistrationCommand toPlatformRegistrationCommand(
        OutpatientRegistrationPlatformExtensionIn command) {
        if (command == null) {
            return null;
        }
        return new OpPlatformRegistrationCommand()
            .setEncounterId(command.getEncounterId())
            .setContractId(command.getContractId())
            .setMdtrtCertType(command.getPayerCertType())
            .setMdtrtCertNo(command.getPayerCertNo())
            .setPsnNo(command.getInsuredPersonNo())
            .setInsuplcAdmdvs(command.getInsuplcAdmdvs())
            .setInsutype(command.getInsutype())
            .setMedType(command.getMedType())
            .setIdCardAsMdtrtCert(command.getIdCardAsMdtrtCert())
            .setPrescriberPractitionerId(command.getPrescriberPractitionerId());
    }

    public static OutpatientRegistrationPlatformExtensionOut toExtensionRegistrationOut(
        OpPlatformRegistrationResult result) {
        OutpatientRegistrationPlatformExtensionOut out = new OutpatientRegistrationPlatformExtensionOut();
        if (result != null) {
            out.setEncounterPlatformId(result.getMdtrtId());
        }
        return out;
    }

    public static OpRevokePlatformRegistrationCommand toRevokePlatformRegistrationCommand(
        OutpatientRegistrationPlatformExtensionIn command) {
        if (command == null) {
            return null;
        }
        return new OpRevokePlatformRegistrationCommand()
            .setEncounterId(command.getEncounterId())
            .setContractId(command.getContractId())
            .setContractBusNo(command.getContractBusNo())
            .setMedType(command.getMedType())
            .setInsuplcAdmdvs(command.getInsuplcAdmdvs())
            .setIdCardAsMdtrtCert(command.getIdCardAsMdtrtCert())
            .setAllowDeletedMap(command.getAllowDeletedMap());
    }

    public static OutpatientRegistrationPlatformExtensionOut toExtensionRevokeRegistrationOut(
        OpRevokePlatformRegistrationResult result) {
        OutpatientRegistrationPlatformExtensionOut out = new OutpatientRegistrationPlatformExtensionOut();
        if (result != null) {
            out.setEncounterPlatformId(result.getMdtrtId());
        }
        return out;
    }
}
