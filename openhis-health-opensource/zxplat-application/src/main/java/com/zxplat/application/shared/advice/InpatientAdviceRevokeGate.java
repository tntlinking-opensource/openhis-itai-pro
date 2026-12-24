/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.shared.advice;

import com.zxplat.application.shared.advice.policy.InpatientPendingRefundClinicalBindingPolicy;
import com.zxplat.domain.administration.chargeitem.entity.ChargeItem;
import com.zxplat.domain.administration.chargeitem.query.ChargeItemQueryCommand;
import com.zxplat.domain.administration.chargeitem.service.ChargeItemQueryService;
import com.zxplat.domain.clinical.procedure.queries.model.ProcedureRecordQueryModel;
import com.zxplat.domain.clinical.procedure.service.ProcedureQueryService;
import com.zxplat.domain.medication.medicationdispense.entity.MedicationDispense;
import com.zxplat.domain.medication.medicationdispense.service.MedicationDispenseQueryService;
import com.zxplat.domain.share.constants.InpatientAdviceRevokeConstants;
import com.zxplat.domain.share.constants.TableNameConstants;
import com.zxplat.domain.share.enums.ChargeItemStatus;
import com.zxplat.domain.share.enums.DispenseStatus;
import com.zxplat.domain.share.enums.MedicationDispenseType;
import com.zxplat.framework.core.application.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 住院医嘱签退/校对退回只读门控（AS-IP-DOR-003 EX-IP-ORD-103、AS-IP-NUR-003 BR-IP-AUD-013 共用）。
 *
 * <p>跨聚合断言经各 DM {@code *QueryService} 完成（B.6.4）：净剩 COMPLETED 执行、阻塞性发药（含净发药数量）、不可回退费用。</p>
 *
 * <p>发药口径对齐 DM-MED-002 §6.1.4：正向 {@code COMPLETED} 不改态。净额对冲默认仅认 {@code REFUND+REFUNDED}；
 * 若 {@link InpatientPendingRefundClinicalBindingPolicy#treatPendingRefundAsClosedForRevoke()} 为 true，
 * 则 {@code PENDING_REFUND}/{@code PART_REFUND} 亦计入对冲且不单独硬拦（院点后置退药）。</p>
 *
 * <p>费用口径：{@code SETTLED}/{@code REFUNDING} 仍硬拦；{@code PENDING_SETTLEMENT} 按 {@code total_price}
 * 代数净额——取消执行已核发冲销留痕（正负成对轧净，见 AS-IP-NUR-012 BR-IP-CXL-008）后净额≤0 不拦，
 * 与出院校对费用净生效精神（BR-IP-AUD-017）同轴，禁止「见待结算行就拦」误伤留痕账。</p>
 *
 * <p>用户提示按原因拆分（已执行 / 待发药 / 已发药未退完 / 费用），并尽量带上业务日，避免「执行+待发+待退」一把梭。</p>
 */
@Component
@RequiredArgsConstructor
public class InpatientAdviceRevokeGate {

    /** 执行记录只读查询（净剩 COMPLETED 断言）。 */
    private final ProcedureQueryService procedureQueryService;
    /** 药品发放只读查询（阻塞性发药断言）。 */
    private final MedicationDispenseQueryService medicationDispenseQueryService;
    /** 费用行只读查询（已结算/退款中硬拦；待结算按金额轧差）。 */
    private final ChargeItemQueryService chargeItemQueryService;
    /** 待退是否与退回医嘱强绑定（院点可 @Primary 放开）。 */
    private final InpatientPendingRefundClinicalBindingPolicy pendingRefundClinicalBindingPolicy;

    /** 提示日期格式化器（常量模式）。 */
    private static final DateTimeFormatter DATE_DISPLAY =
        DateTimeFormatter.ofPattern(InpatientAdviceRevokeConstants.DATE_DISPLAY_PATTERN);

    /**
     * 断言药品申请可签退/校对退回：无净剩余执行、无在途/净已发/待发退发药、无不可回退费用
     * （已结算/退款中硬拦；待结算须冲销轧差后净额&gt;0）。
     *
     * @param encounterId 就诊主键
     * @param medReqIds   药品申请主键列表
     * @param errorCode   业务语义码（如 EX-IP-ORD-103、EX-IP-AUD-301）
     * @param actionVerb  动作词（{@link InpatientAdviceRevokeConstants#ACTION_REJECT} /
     *                    {@link InpatientAdviceRevokeConstants#ACTION_SIGN_OFF}）
     */
    public void assertMedicationWithdrawAllowed(
        Long encounterId,
        List<Long> medReqIds,
        String errorCode,
        String actionVerb
    ) {
        if (medReqIds == null || medReqIds.isEmpty()) {
            // 调用方分批 Gate 时允许空列表跳过，避免 NPE
            return;
        }
        for (Long medReqId : medReqIds) {
            this.assertOneMedicationWithdrawAllowed(encounterId, medReqId, errorCode, actionVerb);
        }
    }

    /**
     * 断言诊疗申请可签退/校对退回：无净剩余执行、无不可回退费用
     * （已结算/退款中硬拦；待结算须冲销轧差后净额&gt;0）。
     *
     * @param encounterId   就诊主键
     * @param serviceReqIds 诊疗申请主键列表
     * @param errorCode     业务语义码（如 EX-IP-ORD-103、EX-IP-AUD-301）
     * @param actionVerb    动作词（退回 / 签退）
     */
    public void assertServiceRequestWithdrawAllowed(
        Long encounterId,
        List<Long> serviceReqIds,
        String errorCode,
        String actionVerb
    ) {
        if (serviceReqIds == null || serviceReqIds.isEmpty()) {
            return;
        }
        for (Long serviceReqId : serviceReqIds) {
            this.assertOneServiceRequestWithdrawAllowed(encounterId, serviceReqId, errorCode, actionVerb);
        }
    }

    /**
     * 对单条药品申请汇总阻塞原因并按需抛出分因提示。
     *
     * @param encounterId 就诊主键
     * @param medReqId    药品申请主键
     * @param errorCode   业务语义码
     * @param actionVerb  动作词
     */
    private void assertOneMedicationWithdrawAllowed(
        Long encounterId,
        Long medReqId,
        String errorCode,
        String actionVerb
    ) {
        Set<LocalDate> executedDates = this.collectNetExecutedDateMarkers(
            encounterId, medReqId, TableNameConstants.MED_MEDICATION_REQUEST);
        DispenseBlockSnapshot dispenseSnapshot = this.analyzeDispenseBlocks(medReqId);
        boolean lockedCharge = this.hasLockedCharge(
            encounterId, medReqId, TableNameConstants.MED_MEDICATION_REQUEST);
        String message = this.buildBlockedMessage(
            actionVerb,
            executedDates,
            dispenseSnapshot.pendingDispenseDates,
            dispenseSnapshot.netDispensedDates,
            dispenseSnapshot.pendingRefundDates,
            lockedCharge);
        if (message == null) {
            // 三类下游均已收口：允许签退/校对退回
            return;
        }
        throw new BusinessException(errorCode, message);
    }

    /**
     * 对单条诊疗申请汇总阻塞原因并按需抛出分因提示。
     *
     * @param encounterId    就诊主键
     * @param serviceReqId   诊疗申请主键
     * @param errorCode      业务语义码
     * @param actionVerb     动作词
     */
    private void assertOneServiceRequestWithdrawAllowed(
        Long encounterId,
        Long serviceReqId,
        String errorCode,
        String actionVerb
    ) {
        Set<LocalDate> executedDates = this.collectNetExecutedDateMarkers(
            encounterId, serviceReqId, TableNameConstants.WKF_SERVICE_REQUEST);
        boolean lockedCharge = this.hasLockedCharge(
            encounterId, serviceReqId, TableNameConstants.WKF_SERVICE_REQUEST);
        String message = this.buildBlockedMessage(
            actionVerb,
            executedDates,
            Set.of(),
            Set.of(),
            Set.of(),
            lockedCharge);
        if (message == null) {
            return;
        }
        throw new BusinessException(errorCode, message);
    }

    /**
     * 收集净剩 COMPLETED 执行阻塞标记：有业务日则入日；有净执行但无时刻则放入 {@code null} 占位，保证仍提示「已执行」。
     *
     * @param encounterId  就诊主键
     * @param requestId    来源请求主键
     * @param requestTable 来源表持久化名
     * @return 有序去重业务日（可含一个 null 占位）；无净执行时为空集
     */
    private Set<LocalDate> collectNetExecutedDateMarkers(
        Long encounterId,
        Long requestId,
        String requestTable
    ) {
        List<ProcedureRecordQueryModel> procedures = procedureQueryService.listNetRemainingCompletedProcedureRecords(
            encounterId, requestId, requestTable);
        Set<LocalDate> dates = new LinkedHashSet<>();
        if (procedures == null || procedures.isEmpty()) {
            return dates;
        }
        for (ProcedureRecordQueryModel procedure : procedures) {
            LocalDate day = this.resolveProcedureBusinessDay(procedure);
            if (day != null) {
                dates.add(day);
            }
        }
        // 有净执行行但均无 occurrence/recorded：仍阻塞，日期括号省略
        if (dates.isEmpty()) {
            dates.add(null);
        }
        return dates;
    }

    /**
     * 分析药品发放阻塞快照：待发日、净已发日、策略仍硬拦的待退日。
     *
     * @param medReqId 药品申请主键
     * @return 三类日期集合快照
     */
    private DispenseBlockSnapshot analyzeDispenseBlocks(Long medReqId) {
        List<MedicationDispense> dispenses = medicationDispenseQueryService.listByMedReqIds(List.of(medReqId));
        Set<LocalDate> pendingDispenseDates = new LinkedHashSet<>();
        Set<LocalDate> pendingRefundDates = new LinkedHashSet<>();
        BigDecimal forwardCompletedQty = BigDecimal.ZERO;
        BigDecimal refundClosedQty = BigDecimal.ZERO;
        Set<LocalDate> forwardCompletedDates = new LinkedHashSet<>();
        for (MedicationDispense dispense : dispenses) {
            if (this.isPendingDispenseInFlight(dispense)) {
                // 待取/配药中/已汇总等：按计划发药日提示「待发药」
                LocalDate day = this.resolveDispenseBusinessDay(dispense);
                if (day != null) {
                    pendingDispenseDates.add(day);
                } else {
                    pendingDispenseDates.add(null);
                }
                continue;
            }
            if (this.isPendingRefundHardBlock(dispense)) {
                // 产品默认：待退仍硬拦；院点放开后不进本分支
                LocalDate day = this.resolveDispenseBusinessDay(dispense);
                if (day != null) {
                    pendingRefundDates.add(day);
                } else {
                    pendingRefundDates.add(null);
                }
                continue;
            }
            if (isForwardCompletedDispense(dispense)) {
                // 正向 COMPLETED 累加数量与业务日，待与退药对冲
                forwardCompletedQty = forwardCompletedQty.add(resolveBusinessQuantity(dispense));
                LocalDate day = this.resolveDispenseBusinessDay(dispense);
                if (day != null) {
                    forwardCompletedDates.add(day);
                }
                continue;
            }
            if (this.isRefundClosedForRevoke(dispense)) {
                // 已确认退药（及策略开启时的待退）对冲行：冲减净已发
                refundClosedQty = refundClosedQty.add(resolveBusinessQuantity(dispense));
            }
        }
        Set<LocalDate> netDispensedDates = new LinkedHashSet<>();
        if (forwardCompletedQty.compareTo(refundClosedQty) > 0) {
            // 净已发仍大于 0：用正向已发业务日提示「已发药未退完」
            if (forwardCompletedDates.isEmpty()) {
                netDispensedDates.add(null);
            } else {
                netDispensedDates.addAll(forwardCompletedDates);
            }
        }
        return new DispenseBlockSnapshot(pendingDispenseDates, netDispensedDates, pendingRefundDates);
    }

    /**
     * 是否存在不可回退费用：已结算/退款中硬拦；待结算按 {@code total_price} 代数净额，轧净后≤0 不拦。
     *
     * <p>对齐取消执行已核发冲销留痕（原账保留+负向行，BR-IP-CXL-008）：正负待结算成对后不再误拦退回/签退。</p>
     *
     * @param encounterId  就诊主键
     * @param serviceId    费用锚点 service_id
     * @param serviceTable 费用锚点 service_table
     * @return 存在阻塞费用时为 true
     */
    private boolean hasLockedCharge(Long encounterId, Long serviceId, String serviceTable) {
        ChargeItemQueryCommand chargeCmd = new ChargeItemQueryCommand();
        chargeCmd.setServiceIds(List.of(serviceId));
        chargeCmd.setEncounterId(encounterId);
        chargeCmd.setExcludeSupersededSettledLines(true);
        List<ChargeItem> chargeItems = chargeItemQueryService.listChargeItemsByServiceIds(chargeCmd);
        if (chargeItems == null || chargeItems.isEmpty()) {
            return false;
        }
        BigDecimal pendingSettlementNet = BigDecimal.ZERO;
        for (ChargeItem chargeItem : chargeItems) {
            if (!isChargeAnchoredToRequest(chargeItem, serviceTable)) {
                // 非本请求锚点或已软删：不参与 Gate
                continue;
            }
            String status = chargeItem.getStatusEnum();
            // Gate：已结算仍占用结算事实，禁止退回/签退绕过
            if (ChargeItemStatus.SETTLED.getCode().equals(status)) {
                return true;
            }
            // Gate：退款中过程态不可逆流程打断
            if (ChargeItemStatus.REFUNDING.getCode().equals(status)) {
                return true;
            }
            // Pre：待结算行（含冲销负向）累加金额，供轧差
            if (ChargeItemStatus.PENDING_SETTLEMENT.getCode().equals(status)) {
                pendingSettlementNet = pendingSettlementNet.add(resolveChargeTotalPrice(chargeItem));
            }
        }
        // Gate：冲销留痕轧净后仍有正净占用 → 不可回退费用
        return pendingSettlementNet.compareTo(BigDecimal.ZERO) > 0;
    }

    /**
     * 费用行是否锚定本医嘱请求且未软删（参与退回/签退费用 Gate）。
     *
     * @param chargeItem   费用行
     * @param serviceTable 期望的 service_table 锚点
     * @return 可参与断言时为 true
     */
    private static boolean isChargeAnchoredToRequest(ChargeItem chargeItem, String serviceTable) {
        if (chargeItem == null || Boolean.TRUE.equals(chargeItem.getIsDeleted())) {
            return false;
        }
        if (!serviceTable.equals(chargeItem.getServiceTable())) {
            return false;
        }
        return true;
    }

    /**
     * 解析费用行总价（空按 0，保留正负号供待结算轧差）。
     *
     * @param chargeItem 费用行
     * @return 非空金额；空行或空价为 0
     */
    private static BigDecimal resolveChargeTotalPrice(ChargeItem chargeItem) {
        if (chargeItem == null || chargeItem.getTotalPrice() == null) {
            return BigDecimal.ZERO;
        }
        return chargeItem.getTotalPrice();
    }

    /**
     * 按阻塞原因拼装分因用户提示；无阻塞时返回 {@code null}。
     *
     * @param actionVerb           退回 / 签退
     * @param executedDates        已执行业务日
     * @param pendingDispenseDates 待发药业务日（可含 null 表示有行无日）
     * @param netDispensedDates    已发未退完业务日
     * @param pendingRefundDates   待退硬拦业务日
     * @param lockedCharge         是否有不可回退费用
     * @return 完整提示；无阻塞为 null
     */
    private String buildBlockedMessage(
        String actionVerb,
        Set<LocalDate> executedDates,
        Set<LocalDate> pendingDispenseDates,
        Set<LocalDate> netDispensedDates,
        Set<LocalDate> pendingRefundDates,
        boolean lockedCharge
    ) {
        List<String> reasons = new ArrayList<>();
        if (executedDates != null && !executedDates.isEmpty()) {
            reasons.add(InpatientAdviceRevokeConstants.MSG_REASON_EXECUTED
                + this.formatDateParen(executedDates));
        }
        if (pendingDispenseDates != null && !pendingDispenseDates.isEmpty()) {
            reasons.add(InpatientAdviceRevokeConstants.MSG_REASON_PENDING_DISPENSE
                + this.formatDateParen(pendingDispenseDates));
        }
        if (netDispensedDates != null && !netDispensedDates.isEmpty()) {
            reasons.add(InpatientAdviceRevokeConstants.MSG_REASON_NET_DISPENSED
                + this.formatDateParen(netDispensedDates));
        }
        if (pendingRefundDates != null && !pendingRefundDates.isEmpty()) {
            reasons.add(InpatientAdviceRevokeConstants.MSG_REASON_PENDING_REFUND
                + this.formatDateParen(pendingRefundDates));
        }
        if (lockedCharge) {
            reasons.add(InpatientAdviceRevokeConstants.MSG_REASON_LOCKED_CHARGE);
        }
        if (reasons.isEmpty()) {
            return null;
        }
        String verb = actionVerb;
        if (verb == null || verb.trim().isEmpty()) {
            verb = InpatientAdviceRevokeConstants.ACTION_REJECT;
        }
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(InpatientAdviceRevokeConstants.MSG_PREFIX_CANNOT, verb));
        for (int i = 0; i < reasons.size(); i++) {
            if (i > 0) {
                sb.append('；');
            }
            sb.append(reasons.get(i));
        }
        sb.append(String.format(InpatientAdviceRevokeConstants.MSG_SUFFIX_PLEASE_HANDLE, verb));
        return sb.toString();
    }

    /**
     * 将业务日集合格式化为「（10-24、10-25）」；全为 null / 空则返回空串。
     *
     * @param dates 业务日（可含 null）
     * @return 括号日期串或空串
     */
    private String formatDateParen(Set<LocalDate> dates) {
        if (dates == null || dates.isEmpty()) {
            return "";
        }
        List<String> parts = new ArrayList<>();
        int shown = 0;
        boolean hasMore = false;
        for (LocalDate day : dates) {
            if (day == null) {
                continue;
            }
            if (shown >= InpatientAdviceRevokeConstants.MAX_DATES_IN_MESSAGE) {
                hasMore = true;
                break;
            }
            parts.add(DATE_DISPLAY.format(day));
            shown++;
        }
        if (parts.isEmpty()) {
            // 有阻塞行但无解析出日期：不加括号，仅保留原因词
            return "";
        }
        String joined = String.join("、", parts);
        if (hasMore) {
            joined = joined + "等";
        }
        return "（" + joined + "）";
    }

    /**
     * 解析执行记录业务日：优先 occurrence，其次 recorded。
     *
     * @param procedure 执行记录
     * @return 业务日；均空则 null
     */
    private LocalDate resolveProcedureBusinessDay(ProcedureRecordQueryModel procedure) {
        if (procedure == null) {
            return null;
        }
        LocalDateTime occurrence = procedure.getOccurrenceTime();
        if (occurrence != null) {
            return occurrence.toLocalDate();
        }
        LocalDateTime recorded = procedure.getRecordedTime();
        if (recorded != null) {
            return recorded.toLocalDate();
        }
        return null;
    }

    /**
     * 解析发放业务日：优先计划发药，其次实发，再次状态变更。
     *
     * @param dispense 发放行
     * @return 业务日；均空则 null
     */
    private LocalDate resolveDispenseBusinessDay(MedicationDispense dispense) {
        if (dispense == null) {
            return null;
        }
        LocalDateTime planned = dispense.getPlannedDispenseTime();
        if (planned != null) {
            return planned.toLocalDate();
        }
        LocalDateTime dispensed = dispense.getDispenseTime();
        if (dispensed != null) {
            return dispensed.toLocalDate();
        }
        LocalDateTime statusChanged = dispense.getStatusChangedTime();
        if (statusChanged != null) {
            return statusChanged.toLocalDate();
        }
        return null;
    }

    /**
     * 是否为待发/在途发药行（不含待退；待退走策略分支）。
     *
     * @param dispense 发放行
     * @return 待发类阻塞时为 true
     */
    private boolean isPendingDispenseInFlight(MedicationDispense dispense) {
        if (dispense == null || dispense.getStatusEnum() == null) {
            return false;
        }
        DispenseStatus status = dispense.getStatusEnum();
        if (DispenseStatus.PREPARATION.equals(status)) {
            return true;
        }
        if (DispenseStatus.PREPARED.equals(status)) {
            return true;
        }
        if (DispenseStatus.IN_PROGRESS.equals(status)) {
            return true;
        }
        if (DispenseStatus.SUMMARIZED.equals(status)) {
            return true;
        }
        if (DispenseStatus.PART_COMPLETED.equals(status)) {
            return true;
        }
        if (DispenseStatus.ON_HOLD.equals(status)) {
            return true;
        }
        return false;
    }

    /**
     * 待退/部分退是否按产品默认策略硬拦（院点放开后返回 false）。
     *
     * @param dispense 发放行
     * @return 须硬拦时为 true
     */
    private boolean isPendingRefundHardBlock(MedicationDispense dispense) {
        if (dispense == null || dispense.getStatusEnum() == null) {
            return false;
        }
        DispenseStatus status = dispense.getStatusEnum();
        if (!DispenseStatus.PENDING_REFUND.equals(status) && !DispenseStatus.PART_REFUND.equals(status)) {
            return false;
        }
        // 院点 treatPendingRefundAsClosedForRevoke=true 时不硬拦
        return !this.pendingRefundClinicalBindingPolicy.treatPendingRefundAsClosedForRevoke();
    }

    /**
     * 是否为正向已发药行（非 REFUND 类型且 {@code COMPLETED}）。
     *
     * @param dispense 发放行
     * @return 正向已发时为 true
     */
    private static boolean isForwardCompletedDispense(MedicationDispense dispense) {
        if (dispense == null || dispense.getStatusEnum() == null) {
            return false;
        }
        if (!DispenseStatus.COMPLETED.equals(dispense.getStatusEnum())) {
            return false;
        }
        if (MedicationDispenseType.REFUND.equals(dispense.getDispenseEnum())) {
            // REFUND 类型不应落 COMPLETED；防御性排除，避免误计入正向已发
            return false;
        }
        return true;
    }

    /**
     * 是否计入签退/退回净已发对冲量的退药行。
     *
     * <p>恒认 {@code REFUND+REFUNDED}。策略开启时另认 {@code PENDING_REFUND}/{@code PART_REFUND}
     * （取消执行已生成待退即视为临床对冲，实物可由药房后置确认）。</p>
     *
     * @param dispense 发放行
     * @return 计入对冲时为 true
     */
    private boolean isRefundClosedForRevoke(MedicationDispense dispense) {
        if (dispense == null || dispense.getStatusEnum() == null) {
            return false;
        }
        if (!MedicationDispenseType.REFUND.equals(dispense.getDispenseEnum())) {
            return false;
        }
        DispenseStatus status = dispense.getStatusEnum();
        if (DispenseStatus.REFUNDED.equals(status)) {
            return true;
        }
        // 院点放开：待退/部分退计入对冲，避免「有待退仍净已发>0」误拦退回
        if (DispenseStatus.PENDING_REFUND.equals(status) || DispenseStatus.PART_REFUND.equals(status)) {
            return this.pendingRefundClinicalBindingPolicy.treatPendingRefundAsClosedForRevoke();
        }
        return false;
    }

    /**
     * 解析发放业务数量（优先 {@code dispense_quantity}，否则 {@code quantity}；取绝对值便于对冲）。
     *
     * @param dispense 发放行
     * @return 非负业务数量；空则 0
     */
    private static BigDecimal resolveBusinessQuantity(MedicationDispense dispense) {
        if (dispense == null) {
            return BigDecimal.ZERO;
        }
        BigDecimal qty = dispense.getDispenseQuantity();
        if (qty == null) {
            qty = dispense.getQuantity();
        }
        if (qty == null) {
            return BigDecimal.ZERO;
        }
        return qty.abs();
    }

    /**
     * 发药阻塞日期快照（待发 / 净已发 / 待退硬拦）。
     *
     * @param pendingDispenseDates 待发业务日
     * @param netDispensedDates    净已发业务日
     * @param pendingRefundDates   待退硬拦业务日
     */
    private static final class DispenseBlockSnapshot {
        /** 待发药业务日（可含 null）。 */
        private final Set<LocalDate> pendingDispenseDates;
        /** 已发药未退完业务日（可含 null）。 */
        private final Set<LocalDate> netDispensedDates;
        /** 待退药硬拦业务日（可含 null）。 */
        private final Set<LocalDate> pendingRefundDates;

        /**
         * @param pendingDispenseDates 待发
         * @param netDispensedDates    净已发
         * @param pendingRefundDates   待退硬拦
         */
        private DispenseBlockSnapshot(
            Set<LocalDate> pendingDispenseDates,
            Set<LocalDate> netDispensedDates,
            Set<LocalDate> pendingRefundDates
        ) {
            this.pendingDispenseDates = pendingDispenseDates;
            this.netDispensedDates = netDispensedDates;
            this.pendingRefundDates = pendingRefundDates;
        }
    }
}
