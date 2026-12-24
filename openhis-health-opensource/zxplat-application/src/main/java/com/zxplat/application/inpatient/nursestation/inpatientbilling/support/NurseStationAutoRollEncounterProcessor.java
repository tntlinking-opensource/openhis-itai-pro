/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.nursestation.inpatientbilling.support;

import com.zxplat.application.inpatient.nursestation.inpatientbilling.assembler.NurseStationAutoRollWriteAssembler;
import com.zxplat.application.inpatient.nursestation.inpatientbilling.dto.AutoRollChargeLineResolved;
import com.zxplat.application.inpatient.nursestation.inpatientbilling.dto.AutoRollEncounterProcessResult;
import com.zxplat.application.inpatient.nursestation.inpatientbilling.dto.AutoRollLineContext;
import com.zxplat.application.shared.financial.SelfPayCatalogChargePolicy;
import com.zxplat.domain.administration.account.service.AccountQueryService;
import com.zxplat.domain.administration.chargeitem.service.ChargeItemQueryService;
import com.zxplat.domain.share.constants.TableNameConstants;
import com.zxplat.domain.share.query.ProductDefinitionBatchLookup;
import com.zxplat.domain.share.utils.ProductDefinitionKeyUtil;
import com.zxplat.domain.administration.encounter.queries.model.InpatientAutoRollEncounterQueryModel;
import com.zxplat.domain.custom.chargeitemautogen.queries.model.ChargeItemAutoGenActiveRuleQueryModel;
import com.zxplat.domain.custom.chargeitemautogen.queries.model.ChargeItemAutoGenRuleQueryModel;
import com.zxplat.domain.custom.chargeitemautogen.service.ChargeItemAutoGenQueryService;
import com.zxplat.domain.share.constants.InpatientNurseStationConstants;
import com.zxplat.domain.workflow.servicerequest.queries.model.InpatientAutoRollNursingLevelQueryModel;
import com.zxplat.domain.workflow.servicerequest.service.ServiceRequestQueryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * IF-IP-ARG-08：单 encounter 住院滚费处理器（长期医嘱执行轨 IF-IP-EXE-02，非划价轨）。
 *
 * <p>单条落账事务由 {@link NurseStationAutoRollLinePoster} 保证 Procedure+Charge 同提交。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NurseStationAutoRollEncounterProcessor {

    private final ChargeItemAutoGenQueryService chargeItemAutoGenQueryService;
    private final ChargeItemQueryService chargeItemQueryService;
    private final ServiceRequestQueryService serviceRequestQueryService;
    private final NurseStationAutoRollWriteAssembler nurseStationAutoRollWriteAssembler;
    private final NurseStationAutoRollLinePoster nurseStationAutoRollLinePoster;

    /** 目录医保等级=自费的滚费行挂自费户。 */
    private final SelfPayCatalogChargePolicy selfPayCatalogChargePolicy;

    /** 读就诊个人现金自费户。 */
    private final AccountQueryService accountQueryService;

    /**
     * 处理单个在院 encounter 的滚费（床位配置 + 护理分支）。
     *
     * @param ctx               滚费就诊上下文
     * @param billDate          业务日
     * @param primaryNurseId    责任护士（配置未配计费人、护理分支的回落；禁止写死种子 admin）
     * @return 本 encounter 计数
     */
    public AutoRollEncounterProcessResult processEncounter(
        InpatientAutoRollEncounterQueryModel ctx,
        LocalDate billDate,
        Long primaryNurseId) {
        AutoRollEncounterProcessResult result = new AutoRollEncounterProcessResult();
        if (ctx == null || ctx.getEncounterId() == null) {
            return result;
        }
        // Pre：规则创建日索引，供 BR-IP-ARG-013 过滤 billDate 之前未生效的配置
        Map<Long, LocalDateTime> createdAtByRuleId = this.loadCreatedAtByRuleId(ctx.getEncounterId());
        List<ChargeItemAutoGenActiveRuleQueryModel> activeRules =
            chargeItemAutoGenQueryService.findActiveRulesByEncounter(ctx.getEncounterId(), ctx.getOrganizationId());
        if (activeRules.isEmpty()) {
            log.debug(
                "住院滚费无激活床位配置 encounterId={} organizationId={}",
                ctx.getEncounterId(),
                ctx.getOrganizationId());
        }
        Set<Long> ruleActivityIds = new LinkedHashSet<>();
        // Pre：收集本就诊全部床位配置的诊疗活动主键，目录医保等级一次读取（避免逐规则读库）
        for (ChargeItemAutoGenActiveRuleQueryModel rule : activeRules) {
            // 空规则不贡献活动主键
            if (rule != null) {
                ruleActivityIds.add(rule.getTriggerSourceId());
            }
        }
        Map<String, Integer> ruleChrgitmLvByKey = this.loadActivityChrgitmLvByKey(ruleActivityIds);
        // Loop：床位服务 ACTIVE 配置逐条执行长期 SR（与护理分支串行、非互斥）
        for (ChargeItemAutoGenActiveRuleQueryModel rule : activeRules) {
            if (rule == null || rule.getChargeDefinitionId() == null) {
                continue;
            }
            LocalDateTime createdAt = createdAtByRuleId.get(rule.getId());
            // Gate：配置创建日晚于 billDate 则本规则不参与（BR-IP-ARG-013）
            if (createdAt != null && createdAt.toLocalDate().isAfter(billDate)) {
                result.setSkippedCount(result.getSkippedCount() + 1);
                continue;
            }
            // Pre：仅查 IF-IP-ARG-03 新建配置时已 ensure 的长期床位 SR；缺失计失败，任务侧不补建
            Optional<Long> bedServiceRequestId =
                serviceRequestQueryService.findAutoRollBedServiceRequestIdByRuleId(rule.getId());
            if (bedServiceRequestId.isEmpty()) {
                log.warn(
                    "住院滚费跳过：配置缺少长期床位 SR ruleId={} encounterId={}",
                    rule.getId(),
                    ctx.getEncounterId());
                result.setFailedCount(result.getFailedCount() + 1);
                continue;
            }
            Long serviceRequestId = bedServiceRequestId.get();
            // Pre：同日同 SR 幂等（BR-IP-ARG-010）
            if (chargeItemQueryService.existsOrderExecuteChargeForServiceRequestBillDate(
                serviceRequestId, billDate)) {
                result.setSkippedCount(result.getSkippedCount() + 1);
                continue;
            }
            AutoRollChargeLineResolved priceLine = nurseStationAutoRollWriteAssembler.resolveAutoRollChargeLine(
                rule.getChargeDefinitionId(),
                rule.getTriggerSourceId(),
                rule.getQuantityValue(),
                ctx.getOrganizationId());
            if (!priceLine.isResolved()) {
                result.setFailedCount(result.getFailedCount() + 1);
                continue;
            }
            AutoRollLineContext line = this.buildExecutionLineContext(
                ctx,
                billDate,
                serviceRequestId,
                rule.getTriggerSourceId(),
                rule.getChargeDefinitionId(),
                rule.getQuantityValue(),
                priceLine.getUnitCode(),
                rule.getBusinessTime(),
                ruleChrgitmLvByKey);
            // 配置计费人优先；存量空仅回落责任护士（BR-IP-ARG-019；禁止种子 admin）
            Long billingPractitionerId = rule.getBillingPractitionerId();
            if (billingPractitionerId == null) {
                billingPractitionerId = primaryNurseId;
            }
            if (billingPractitionerId == null) {
                log.warn(
                    "住院滚费跳过：配置无计费人且无责任护士 ruleId={} encounterId={}",
                    rule.getId(),
                    ctx.getEncounterId());
                result.setFailedCount(result.getFailedCount() + 1);
                continue;
            }
            if (this.postAutoRollLine(line, billingPractitionerId, result)) {
                result.setProcessedEncounter(true);
            }
        }
        // Pre：护理级别分支（与配置表无关，BR-IP-ARG-009）
        Optional<InpatientAutoRollNursingLevelQueryModel> nursing =
            serviceRequestQueryService.findLastEffectiveNursingLevelForAutoRoll(ctx.getEncounterId(), billDate);
        if (nursing.isPresent()) {
            InpatientAutoRollNursingLevelQueryModel nursingModel = nursing.get();
            Long nursingServiceRequestId = nursingModel.getServiceRequestId();
            if (nursingServiceRequestId == null) {
                result.setFailedCount(result.getFailedCount() + 1);
            } else if (chargeItemQueryService.existsOrderExecuteChargeForServiceRequestBillDate(
                nursingServiceRequestId, billDate)) {
                result.setSkippedCount(result.getSkippedCount() + 1);
            } else {
                Long nursingChargeDefinitionId =
                    nurseStationAutoRollWriteAssembler.resolveNursingChargeDefinitionId(nursingModel.getActivityId());
                if (nursingChargeDefinitionId == null) {
                    result.setFailedCount(result.getFailedCount() + 1);
                } else {
                    BigDecimal nursingQty = nursingModel.getQuantity();
                    if (nursingQty == null || nursingQty.compareTo(BigDecimal.ZERO) <= 0) {
                        nursingQty = BigDecimal.ONE;
                    }
                    AutoRollChargeLineResolved priceLine = nurseStationAutoRollWriteAssembler.resolveAutoRollChargeLine(
                        nursingChargeDefinitionId,
                        nursingModel.getActivityId(),
                        nursingQty,
                        ctx.getOrganizationId());
                    if (!priceLine.isResolved()) {
                        result.setFailedCount(result.getFailedCount() + 1);
                    } else if (primaryNurseId == null) {
                        log.warn(
                            "住院滚费护理跳过：无责任护士 encounterId={} serviceRequestId={}",
                            ctx.getEncounterId(),
                            nursingServiceRequestId);
                        result.setFailedCount(result.getFailedCount() + 1);
                    } else {
                        AutoRollLineContext line = this.buildExecutionLineContext(
                            ctx,
                            billDate,
                            nursingServiceRequestId,
                            nursingModel.getActivityId(),
                            nursingChargeDefinitionId,
                            nursingQty,
                            nursingModel.getUnitCode(),
                            null,
                            this.loadActivityChrgitmLvByKey(Collections.singletonList(nursingModel.getActivityId())));
                        // 护理分支：时刻写死日末；计费人=责任护士（BR-IP-ARG-019）
                        if (this.postAutoRollLine(line, primaryNurseId, result)) {
                            result.setProcessedEncounter(true);
                        }
                    }
                }
            }
        }
        return result;
    }

    /**
     * 加载规则创建时刻索引（BR-IP-ARG-013 创建日过滤）。
     *
     * @param encounterId 就诊 id
     * @return ruleId → createdAt
     */
    private Map<Long, LocalDateTime> loadCreatedAtByRuleId(Long encounterId) {
        Map<Long, LocalDateTime> map = new HashMap<>();
        List<ChargeItemAutoGenRuleQueryModel> allRules =
            chargeItemAutoGenQueryService.findRulesByEncounterId(encounterId);
        for (ChargeItemAutoGenRuleQueryModel row : allRules) {
            if (row == null || row.getId() == null) {
                continue;
            }
            map.put(row.getId(), row.getCreatedAt());
        }
        return map;
    }

    /**
     * 批量读取滚费诊疗活动的目录医保等级（一次装载，供多条滚费行复用）。
     *
     * @param activityIds 滚费诊疗活动定义主键集合；空元素忽略
     * @return 目录复合键 → 医保等级码；未维护等级的不在 Map 内
     */
    private Map<String, Integer> loadActivityChrgitmLvByKey(Collection<Long> activityIds) {
        List<ProductDefinitionBatchLookup> lookups = new ArrayList<>();
        // Pre：去空后组装活动定义目录键
        for (Long activityId : activityIds) {
            // 空主键无目录可读
            if (activityId == null) {
                continue;
            }
            ProductDefinitionBatchLookup lookup = new ProductDefinitionBatchLookup();
            lookup.setProductTableName(TableNameConstants.WKF_ACTIVITY_DEFINITION);
            lookup.setProductDefinitionId(activityId);
            lookups.add(lookup);
        }
        return selfPayCatalogChargePolicy.loadChrgitmLvByProductKey(lookups);
    }

    /**
     * 解析滚费行挂账账户：诊疗目录医保等级=自费时挂个人现金自费户（全程自费，不上传医保），否则沿用就诊默认挂账户。
     *
     * <p>目录等级由调用方按就诊一次批量读入，本方法仅查表；自费户仅在命中自费等级时才读。</p>
     *
     * @param ctx           滚费就诊上下文（含默认挂账户）
     * @param activityId    滚费诊疗活动定义主键；可空
     * @param chrgitmLvByKey 本就诊滚费活动的目录医保等级（复合键 → 等级码）
     * @return 挂账账户主键
     */
    private Long resolveAutoRollAccountId(
        InpatientAutoRollEncounterQueryModel ctx,
        Long activityId,
        Map<String, Integer> chrgitmLvByKey) {
        // 无活动定义无法读目录等级，沿用默认挂账户
        if (activityId == null) {
            return ctx.getAccountId();
        }
        Integer chrgitmLv = chrgitmLvByKey.get(
            ProductDefinitionKeyUtil.buildCompositeKey(TableNameConstants.WKF_ACTIVITY_DEFINITION, activityId));
        // 目录非自费等级：保持原挂账户
        if (!selfPayCatalogChargePolicy.isSelfPayLevel(chrgitmLv)) {
            return ctx.getAccountId();
        }
        Long selfPayAccountId = accountQueryService.getSelfPayAccount(ctx.getEncounterId());
        // 就诊无个人现金户时保持原挂账户，避免落空 account_id
        if (selfPayAccountId == null) {
            return ctx.getAccountId();
        }
        return selfPayAccountId;
    }

    /**
     * 组装滚费执行行（锚定已有长期 SR）。
     *
     * @param ctx                就诊上下文
     * @param billDate           业务日
     * @param serviceRequestId   长期 SR
     * @param activityId         活动 id
     * @param chargeDefinitionId 定价 id
     * @param quantity           数量
     * @param unitCode           单位
     * @param businessTime       配置业务时刻；空则日末（护理写死）
     * @param chrgitmLvByKey     本就诊滚费活动的目录医保等级（复合键 → 等级码）
     * @return 执行行
     */
    private AutoRollLineContext buildExecutionLineContext(
        InpatientAutoRollEncounterQueryModel ctx,
        LocalDate billDate,
        Long serviceRequestId,
        Long activityId,
        Long chargeDefinitionId,
        BigDecimal quantity,
        String unitCode,
        LocalTime businessTime,
        Map<String, Integer> chrgitmLvByKey) {
        AutoRollLineContext line = new AutoRollLineContext();
        line.setServiceRequestId(serviceRequestId);
        line.setEncounterId(ctx.getEncounterId());
        line.setPatientId(ctx.getPatientId());
        line.setAccountId(this.resolveAutoRollAccountId(ctx, activityId, chrgitmLvByKey));
        line.setOrganizationId(ctx.getOrganizationId());
        line.setActivityId(activityId);
        line.setChargeDefinitionId(chargeDefinitionId);
        BigDecimal qty = quantity;
        if (qty == null || qty.compareTo(BigDecimal.ZERO) <= 0) {
            qty = BigDecimal.ONE;
        }
        line.setQuantity(qty);
        line.setUnitCode(unitCode);
        line.setBillDate(billDate);
        LocalTime clock = businessTime;
        // 护理或未配时刻：日末，避免 00:00:00 早于入院
        if (clock == null) {
            clock = InpatientNurseStationConstants.DAY_END_CLOCK;
        }
        line.setOccurrenceTime(billDate.atTime(clock));
        return line;
    }

    /**
     * 单条滚费执行落账。
     *
     * @param line                  执行行
     * @param billingPractitionerId 计费人（操作人/执行人/审计 created_by 同源）
     * @param result                累计计数器
     * @return 新建 Charge 成功时 true
     */
    private boolean postAutoRollLine(
        AutoRollLineContext line,
        Long billingPractitionerId,
        AutoRollEncounterProcessResult result) {
        InpatientAutoRollOrderExecutionOrchestrator.Outcome outcome =
            nurseStationAutoRollLinePoster.postLine(line, billingPractitionerId);
        if (outcome == InpatientAutoRollOrderExecutionOrchestrator.Outcome.CREATED) {
            result.setCreatedChargeItemCount(result.getCreatedChargeItemCount() + 1);
            return true;
        }
        if (outcome == InpatientAutoRollOrderExecutionOrchestrator.Outcome.SKIPPED) {
            result.setSkippedCount(result.getSkippedCount() + 1);
            return false;
        }
        log.warn(
            "住院滚费落账失败 encounterId={} serviceRequestId={} chargeDefinitionId={} billDate={} billingPractitionerId={}",
            line.getEncounterId(),
            line.getServiceRequestId(),
            line.getChargeDefinitionId(),
            line.getBillDate(),
            billingPractitionerId);
        result.setFailedCount(result.getFailedCount() + 1);
        return false;
    }
}
