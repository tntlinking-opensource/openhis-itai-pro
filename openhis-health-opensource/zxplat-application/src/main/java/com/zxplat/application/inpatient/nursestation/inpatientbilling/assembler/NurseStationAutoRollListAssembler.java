/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.nursestation.inpatientbilling.assembler;

import com.zxplat.application.inpatient.nursestation.inpatientbilling.dto.NurseStationAutoRollConfigRowDto;
import com.zxplat.application.inpatient.nursestation.inpatientbilling.dto.NurseStationAutoRollNursingReadonlyDto;
import com.zxplat.application.inpatient.nursestation.inpatientbilling.dto.NurseStationAutoRollPostedChargeRowDto;
import com.zxplat.application.shared.option.TerminologyOptionLoader;
import com.zxplat.application.shared.product.ProductDefinitionCatalogUnitBandsAssembler;
import com.zxplat.domain.administration.chargeitem.entity.ChargeItem;
import com.zxplat.domain.administration.chargeitemdefinition.entity.ChargeItemDefinition;
import com.zxplat.domain.custom.chargeitemautogen.queries.model.ChargeItemAutoGenRuleQueryModel;
import com.zxplat.domain.share.constants.TerminologyCodeSystemNameConstants;
import com.zxplat.domain.share.enums.ChargeItemStatus;
import com.zxplat.domain.share.enums.PublicationStatus;
import com.zxplat.domain.share.enums.RequestStatus;
import com.zxplat.domain.share.utils.EnumUtil;
import com.zxplat.domain.workflow.activitydefinition.entity.ActivityDefinition;
import com.zxplat.domain.workflow.servicerequest.queries.model.InpatientAutoRollNursingLevelQueryModel;
import com.zxplat.framework.core.application.util.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * IF-IP-ARG-02/09：自动计费配置列表、护理只读区与已滚费用行装配（AS-IP-NUR-013）。
 *
 * <p>列表单价仅用批量预取的 {@code ChargeItemDefinition.priceValue}，禁止按行再查价。
 * 数量单位展示名经 {@code UNIT_CODE} 术语翻译，禁止把字典码直接塞给前端拼接。</p>
 */
@Component
@RequiredArgsConstructor
public class NurseStationAutoRollListAssembler {

    /** 单位术语预热（配置/护理/已滚费用数量列共用）。 */
    private final TerminologyOptionLoader terminologyOptionLoader;

    /**
     * 预热 UNIT_CODE 码→文案映射（列表循环外调用一次）。
     *
     * @return 单位展示映射；永不为 null
     */
    public Map<String, String> buildUnitLabelMap() {
        return terminologyOptionLoader.buildLabelMap(TerminologyCodeSystemNameConstants.UNIT_CODE);
    }

    /**
     * 装配配置列表行（含 INACTIVE；展示名来自批量预取的 activity/定价 Map）。
     *
     * @param rules                         规则读模型
     * @param activityById                  床位服务定义
     * @param definitionById                定价定义
     * @param organizationId                机构主键（兼容入参；列表展示不再二次择优）
     * @param billingPractitionerNameById   计费人姓名（可空 Map）
     * @return 列表 DTO
     */
    public List<NurseStationAutoRollConfigRowDto> assembleConfigRows(
        List<ChargeItemAutoGenRuleQueryModel> rules,
        Map<Long, ActivityDefinition> activityById,
        Map<Long, ChargeItemDefinition> definitionById,
        Long organizationId,
        Map<Long, String> billingPractitionerNameById) {
        List<NurseStationAutoRollConfigRowDto> rows = new ArrayList<>();
        if (rules == null || rules.isEmpty()) {
            return rows;
        }
        Map<Long, String> nameById = billingPractitionerNameById;
        if (nameById == null) {
            nameById = Map.of();
        }
        // Pre：单位术语一次预热，禁止按行打字典
        Map<String, String> unitLabelByCode = this.buildUnitLabelMap();
        for (ChargeItemAutoGenRuleQueryModel rule : rules) {
            if (rule == null) {
                continue;
            }
            NurseStationAutoRollConfigRowDto dto = new NurseStationAutoRollConfigRowDto();
            dto.setRuleId(rule.getId());
            dto.setRuleName(rule.getRuleName());
            dto.setStatusEnum(rule.getStatusEnum());
            dto.setStatusDictText(this.resolvePublicationDisplay(rule.getStatusEnum()));
            dto.setEncounterId(rule.getEncounterId());
            dto.setTriggerSourceTable(rule.getTriggerSourceTable());
            dto.setTriggerSourceId(rule.getTriggerSourceId());
            dto.setQuantityValue(rule.getQuantityValue());
            dto.setPerformingOrgId(rule.getPerformingOrgId());
            dto.setPriority(rule.getPriority());
            dto.setRemark(rule.getRemark());
            dto.setBusinessTime(rule.getBusinessTime());
            dto.setBillingPractitionerId(rule.getBillingPractitionerId());
            if (rule.getBillingPractitionerId() != null) {
                dto.setBillingPractitionerName(nameById.get(rule.getBillingPractitionerId()));
            }
            dto.setChargeDefinitionId(rule.getChargeDefinitionId());
            // Pre：展示名来自批量 Map，避免列表 N+1
            ActivityDefinition activity = activityById.get(rule.getTriggerSourceId());
            if (activity != null) {
                dto.setActivityName(activity.getName());
                // Asm：数量单位取诊疗包装单位并翻译展示名
                String unitCode = StringUtils.trimToNull(activity.getPackageUnitCode());
                dto.setUnitCode(unitCode);
                dto.setUnitName(this.resolveUnitDisplayName(unitLabelByCode, unitCode));
            }
            ChargeItemDefinition definition = definitionById.get(rule.getChargeDefinitionId());
            if (definition != null) {
                dto.setChargeDefinitionName(definition.getChargeName());
                // Asm：列表展示单价取批量预取的定价行，禁止再走 resolveAutoRollChargeLine（避免按行查库）
                if (definition.getPriceValue() != null) {
                    dto.setUnitPrice(definition.getPriceValue());
                }
            }
            rows.add(dto);
        }
        return rows;
    }

    /**
     * 装配护理级别只读区（BR-IP-ARG-005：只读，不入配置表）。
     *
     * @param nursing           护理级别读模型
     * @param billDate          业务日
     * @param activityById      活动定义
     * @param definitionById    护理分支解析出的定价（App 传入单项 Map，key=chargeDefinitionId）
     * @param organizationId    机构主键（兼容入参；列表展示不再二次择优）
     * @param unitLabelByCode   UNIT_CODE 预热映射（列表循环外构建一次）
     * @return 只读 DTO；无有效护理时为 null
     */
    public NurseStationAutoRollNursingReadonlyDto assembleNursingReadonly(
        Optional<InpatientAutoRollNursingLevelQueryModel> nursing,
        LocalDate billDate,
        Map<Long, ActivityDefinition> activityById,
        Map<Long, ChargeItemDefinition> definitionById,
        Long organizationId,
        Map<String, String> unitLabelByCode) {
        if (nursing == null || nursing.isEmpty()) {
            return null;
        }
        InpatientAutoRollNursingLevelQueryModel model = nursing.get();
        NurseStationAutoRollNursingReadonlyDto dto = new NurseStationAutoRollNursingReadonlyDto();
        dto.setServiceRequestId(model.getServiceRequestId());
        dto.setActivityId(model.getActivityId());
        dto.setQuantity(model.getQuantity());
        dto.setUnitCode(model.getUnitCode());
        dto.setCheckTime(model.getCheckTime());
        dto.setStatusEnum(model.getStatusEnum());
        dto.setStatusDictText(this.resolveRequestStatusDisplay(model.getStatusEnum()));
        dto.setBillDate(billDate);
        ActivityDefinition activity = activityById.get(model.getActivityId());
        if (activity != null) {
            dto.setActivityName(activity.getName());
            // Asm：医嘱无单位时回落活动包装单位
            if (StringUtils.isEmpty(dto.getUnitCode())
                && StringUtils.isNotEmpty(activity.getPackageUnitCode())) {
                dto.setUnitCode(activity.getPackageUnitCode());
            }
        }
        // Asm：UNIT_CODE 翻译展示名；禁止把字典码塞进 unitName
        dto.setUnitName(this.resolveUnitDisplayName(unitLabelByCode, dto.getUnitCode()));
        // Asm：护理定价展示取自 App 预解析的单项 map（列表禁止再 resolveAutoRollChargeLine）
        if (definitionById != null && !definitionById.isEmpty()) {
            for (Map.Entry<Long, ChargeItemDefinition> entry : definitionById.entrySet()) {
                ChargeItemDefinition definition = entry.getValue();
                // 取 map 中首个可用定价行作为本护理行展示价
                if (definition == null) {
                    continue;
                }
                dto.setChargeDefinitionId(definition.getId());
                dto.setChargeDefinitionName(definition.getChargeName());
                if (definition.getPriceValue() != null) {
                    dto.setUnitPrice(definition.getPriceValue());
                }
                break;
            }
        }
        return dto;
    }

    /**
     * 装配床位/护理已滚费用行（IF-IP-ARG-09；取消执行锚点取 procedureId）。
     *
     * <p>展开仅 {@code PENDING_SETTLEMENT}（**BR-IP-ARG-020**）：已结算/退费冻结行与待收费均不展示；
     * 取消执行对再生叶与普通待结算统一逻辑删，本列表不再出现「取消后变待收费」残留。</p>
     *
     * @param charges     order-execute 收费行（已按 occurrence 倒序）
     * @param encounterId 就诊主键；非空时过滤跨就诊脏数据
     * @return 展开列表 DTO（仅待结算可操作行）
     */
    public List<NurseStationAutoRollPostedChargeRowDto> assemblePostedChargeRows(
        List<ChargeItem> charges,
        Long encounterId) {
        List<NurseStationAutoRollPostedChargeRowDto> rows = new ArrayList<>();
        if (charges == null || charges.isEmpty()) {
            return rows;
        }
        String pendingCode = ChargeItemStatus.PENDING_SETTLEMENT.getCode();
        // Pre：单位术语一次预热
        Map<String, String> unitLabelByCode = this.buildUnitLabelMap();
        for (ChargeItem charge : charges) {
            if (charge == null || charge.getId() == null) {
                continue;
            }
            // 子项账单不进滚费已入账列表（只展示父项）
            if (charge.getParentId() != null) {
                continue;
            }
            // 仅本就诊费用；防止 SR 复用误挂其它就诊
            if (encounterId != null
                && charge.getEncounterId() != null
                && !encounterId.equals(charge.getEncounterId())) {
                continue;
            }
            // 仅待结算：已结算冻结/待收费残留不进本 Tab
            if (!pendingCode.equals(charge.getStatusEnum())) {
                continue;
            }
            NurseStationAutoRollPostedChargeRowDto dto = new NurseStationAutoRollPostedChargeRowDto();
            dto.setChargeItemId(charge.getId());
            dto.setProcedureId(charge.getProcedureId());
            dto.setOccurrenceTime(charge.getOccurrenceTime());
            dto.setQuantityValue(charge.getQuantityValue());
            dto.setQuantityUnit(charge.getQuantityUnit());
            // Asm：账单单位码 → 展示名（与费用明细 quantityUnitDisplay 同口径）
            dto.setQuantityUnitDisplay(
                this.resolveUnitDisplayName(unitLabelByCode, charge.getQuantityUnit()));
            dto.setUnitPrice(charge.getUnitPrice());
            dto.setTotalPrice(charge.getTotalPrice());
            dto.setStatusEnum(charge.getStatusEnum());
            ChargeItemStatus status = EnumUtil.fromCode(ChargeItemStatus.class, charge.getStatusEnum());
            if (status != null) {
                dto.setStatusDisplay(status.getDisplay());
            } else {
                dto.setStatusDisplay(charge.getStatusEnum());
            }
            // 取消执行写路径仅回退待结算 order-execute；无 procedure 不可发起
            boolean cancelable = charge.getProcedureId() != null;
            dto.setCancelable(Boolean.valueOf(cancelable));
            rows.add(dto);
        }
        return rows;
    }

    /**
     * 单位 code → 展示名（术语优先；未命中回落原码，兼容历史汉字缺省「次」）。
     *
     * @param unitLabelByCode 预热的 UNIT_CODE 映射
     * @param unitCode        持久化单位码
     * @return 展示名；码空时为 null
     */
    private String resolveUnitDisplayName(Map<String, String> unitLabelByCode, String unitCode) {
        if (StringUtils.isEmpty(unitCode)) {
            return null;
        }
        String display = ProductDefinitionCatalogUnitBandsAssembler.resolveUnitDisplayName(
            unitLabelByCode, unitCode, null);
        if (StringUtils.isNotEmpty(display)) {
            return display.trim();
        }
        // 回落原码：已是汉字「次」等历史值时可直接展示
        return unitCode.trim();
    }

    /**
     * 发布状态 code → 展示名。
     *
     * @param code 持久化码
     * @return 展示名
     */
    private String resolvePublicationDisplay(String code) {
        if (StringUtils.isEmpty(code)) {
            return code;
        }
        for (PublicationStatus status : PublicationStatus.values()) {
            if (code.equals(status.getCode())) {
                return status.getDisplay();
            }
        }
        return code;
    }

    /**
     * 医嘱状态 code → 展示名。
     *
     * @param code 持久化码
     * @return 展示名
     */
    private String resolveRequestStatusDisplay(String code) {
        if (StringUtils.isEmpty(code)) {
            return code;
        }
        for (RequestStatus status : RequestStatus.values()) {
            if (code.equals(status.getCode())) {
                return status.getDisplay();
            }
        }
        return code;
    }
}
