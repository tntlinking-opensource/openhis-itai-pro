/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.shared.catalog;

import com.zxplat.application.shared.setting.MedicationDeviceSalePricingStrategyResolver;
import com.zxplat.domain.administration.devicedefinition.entity.DeviceDefinition;
import com.zxplat.domain.administration.devicedefinition.service.DeviceDefinitionQueryService;
import com.zxplat.domain.administration.patient.service.PatientQueryService;
import com.zxplat.domain.administration.practitioner.entity.Practitioner;
import com.zxplat.domain.administration.practitioner.service.PractitionerQueryService;
import com.zxplat.domain.custom.priceadjustment.service.PriceAdjustmentQueryService;
import com.zxplat.domain.medication.medicationdefinition.entity.MedicationDefinition;
import com.zxplat.domain.medication.medicationdefinition.service.MedicationDefinitionQueryService;
import com.zxplat.domain.medication.medicationrequest.queries.model.StaleUnsignedMedicationRequestDraftQueryModel;
import com.zxplat.domain.medication.medicationrequest.service.MedicationRequestQueryService;
import com.zxplat.domain.share.constants.TableNameConstants;
import com.zxplat.domain.workflow.devicerequest.queries.model.StaleUnsignedDeviceRequestDraftQueryModel;
import com.zxplat.domain.workflow.devicerequest.service.DeviceRequestQueryService;
import com.zxplat.framework.core.application.exception.ValidationException;
import com.zxplat.framework.core.application.util.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 目录售价策略（设置 {@code 1}）下药/耗维护态 {@code SALE} 改价门禁。
 *
 * <p>对齐 {@code DD-药耗售价策略-批号与目录互斥-2026-11} / {@code BR-CAT-017}：
 * 仅在<strong>售价确实变更并保存</strong>时调用；无待签发草稿、无 pending 调价单方可改；
 * 不记盈亏、不走调价单、不自动废弃医生草稿。待签发 tip 与调价侧同款（开立医生/患者/项目名）。
 * 打开编辑不预拦。有库存/历史开立不在此拦截。</p>
 */
@Component
@RequiredArgsConstructor
public class CatalogSalePriceEditSupport {

    /** 全院药耗售价策略解析。 */
    private final MedicationDeviceSalePricingStrategyResolver medicationDeviceSalePricingStrategyResolver;

    /** 药品未签发草稿读侧。 */
    private final MedicationRequestQueryService medicationRequestQueryService;

    /** 耗材未签发草稿读侧。 */
    private final DeviceRequestQueryService deviceRequestQueryService;

    /** pending 调价单互斥。 */
    private final PriceAdjustmentQueryService priceAdjustmentQueryService;

    /** 开立医生姓名。 */
    private final PractitionerQueryService practitionerQueryService;

    /** 患者姓名。 */
    private final PatientQueryService patientQueryService;

    /** 药品定义名称。 */
    private final MedicationDefinitionQueryService medicationDefinitionQueryService;

    /** 耗材定义名称。 */
    private final DeviceDefinitionQueryService deviceDefinitionQueryService;

    /**
     * 解析药品目录售价是否可编辑（详情 {@code salePriceEditable} 权威）。
     *
     * <p>策略非 {@code 1} → 不可改；策略 {@code 1} 时再判 pending 调价与待签发草稿。</p>
     *
     * @param medicationId 药品定义主键
     * @return 可改判定与阻断文案
     */
    public CatalogSalePriceEditDecision resolveMedicationSalePriceEditability(Long medicationId) {
        // Gate：仅目录售价策略才放开 SALE
        if (!this.medicationDeviceSalePricingStrategyResolver.isCatalogSaleStrategy()) {
            return CatalogSalePriceEditDecision.deny(null);
        }
        if (medicationId == null) {
            return CatalogSalePriceEditDecision.deny(null);
        }
        // Gate：pending 调价夹心
        String pendingMessage = this.pendingPriceAdjustmentBlockMessage(
            TableNameConstants.MED_MEDICATION_DEFINITION, medicationId, "更新药品目录失败");
        if (pendingMessage != null) {
            return CatalogSalePriceEditDecision.deny(pendingMessage);
        }
        // Gate：待签发 DRAFT（同调价 listUnsignedDrafts 口径，目录侧不废弃仅拦改）
        List<StaleUnsignedMedicationRequestDraftQueryModel> drafts =
            this.medicationRequestQueryService.listUnsignedDraftsByMedicationId(medicationId);
        if (!drafts.isEmpty()) {
            return CatalogSalePriceEditDecision.deny(
                this.buildMedicationUnsignedDraftBlockMessage(drafts, "更新药品目录失败"));
        }
        return CatalogSalePriceEditDecision.allow();
    }

    /**
     * 解析耗材目录售价是否可编辑（详情 {@code salePriceEditable} 权威）。
     *
     * @param deviceDefinitionId 耗材定义主键
     * @return 可改判定与阻断文案
     */
    public CatalogSalePriceEditDecision resolveDeviceSalePriceEditability(Long deviceDefinitionId) {
        // Gate：仅目录售价策略
        if (!this.medicationDeviceSalePricingStrategyResolver.isCatalogSaleStrategy()) {
            return CatalogSalePriceEditDecision.deny(null);
        }
        if (deviceDefinitionId == null) {
            return CatalogSalePriceEditDecision.deny(null);
        }
        // Gate：pending 调价
        String pendingMessage = this.pendingPriceAdjustmentBlockMessage(
            TableNameConstants.ADM_DEVICE_DEFINITION, deviceDefinitionId, "更新耗材失败");
        if (pendingMessage != null) {
            return CatalogSalePriceEditDecision.deny(pendingMessage);
        }
        // Gate：待签发 DRAFT 耗材申请
        List<StaleUnsignedDeviceRequestDraftQueryModel> drafts =
            this.deviceRequestQueryService.listUnsignedDraftsByDeviceDefId(deviceDefinitionId);
        if (!drafts.isEmpty()) {
            return CatalogSalePriceEditDecision.deny(
                this.buildDeviceUnsignedDraftBlockMessage(drafts, "更新耗材失败"));
        }
        return CatalogSalePriceEditDecision.allow();
    }

    /**
     * 药品目录改 {@code SALE} 前门禁：待签发草稿或 pending 调价则拒绝。
     *
     * @param medicationId 药品定义主键
     * @throws ValidationException 存在待签发或 pending 调价
     */
    public void assertMayEditMedicationCatalogSale(Long medicationId) {
        CatalogSalePriceEditDecision decision = this.resolveMedicationSalePriceEditability(medicationId);
        // Gate：不可改则抛用户可见 tip（同款调价文案）
        if (!decision.isEditable()) {
            String message = decision.getBlockMessage();
            if (StringUtils.isEmpty(message)) {
                message = "更新药品目录失败：当前售价策略不允许改目录售价";
            }
            throw new ValidationException(message);
        }
    }

    /**
     * 耗材目录改 {@code SALE} 前门禁：待签发草稿或 pending 调价则拒绝。
     *
     * @param deviceDefinitionId 耗材定义主键
     * @throws ValidationException 存在待签发或 pending 调价
     */
    public void assertMayEditDeviceCatalogSale(Long deviceDefinitionId) {
        CatalogSalePriceEditDecision decision = this.resolveDeviceSalePriceEditability(deviceDefinitionId);
        // Gate：不可改则抛 tip
        if (!decision.isEditable()) {
            String message = decision.getBlockMessage();
            if (StringUtils.isEmpty(message)) {
                message = "更新耗材失败：当前售价策略不允许改目录售价";
            }
            throw new ValidationException(message);
        }
    }

    /**
     * 同品 pending 调价单互斥文案；无 pending 返回 null。
     *
     * @param itemTable     实例表名
     * @param itemId        品规主键
     * @param failurePrefix 失败前缀（药/耗文案）
     * @return 阻断文案；无 pending 为 null
     */
    private String pendingPriceAdjustmentBlockMessage(String itemTable, Long itemId, String failurePrefix) {
        if (itemId == null) {
            return null;
        }
        Boolean pending = this.priceAdjustmentQueryService.existsPendingByItem(itemTable, itemId);
        // 业务分支：无 pending 放行
        if (!Boolean.TRUE.equals(pending)) {
            return null;
        }
        return failurePrefix + "：该品规存在待审批调价单，请先处理后再改售价";
    }

    /**
     * 拼装药品待签发草稿阻断文案（对齐调价 tip：谁给谁开了什么）。
     *
     * @param drafts         未签发草稿
     * @param failurePrefix  失败前缀
     * @return 用户可见文案
     */
    private String buildMedicationUnsignedDraftBlockMessage(
        List<StaleUnsignedMedicationRequestDraftQueryModel> drafts,
        String failurePrefix
    ) {
        Set<Long> doctorIds = new HashSet<>();
        Set<Long> patientIds = new HashSet<>();
        Set<Long> medicationIds = new HashSet<>();
        for (StaleUnsignedMedicationRequestDraftQueryModel draft : drafts) {
            // 业务分支：空行跳过
            if (draft == null) {
                continue;
            }
            if (draft.getRequesterId() != null) {
                doctorIds.add(draft.getRequesterId());
            }
            if (draft.getPatientId() != null) {
                patientIds.add(draft.getPatientId());
            }
            if (draft.getMedicationId() != null) {
                medicationIds.add(draft.getMedicationId());
            }
        }
        Map<Long, String> doctorNames = this.mapDoctorNames(doctorIds);
        Map<Long, String> patientNames = this.patientQueryService.findPatientNamesByIds(patientIds);
        Map<Long, String> medicationNames = this.mapMedicationNames(medicationIds);
        List<String> tipParts = new ArrayList<>();
        for (StaleUnsignedMedicationRequestDraftQueryModel draft : drafts) {
            if (draft == null || draft.getId() == null) {
                continue;
            }
            String patientName = null;
            if (patientNames != null) {
                patientName = patientNames.get(draft.getPatientId());
            }
            tipParts.add(this.formatTipPart(
                doctorNames.get(draft.getRequesterId()),
                patientName,
                medicationNames.get(draft.getMedicationId())));
            // 业务分支：提示过长截断，避免弹窗爆长
            if (tipParts.size() >= 8) {
                break;
            }
        }
        return this.joinUnsignedDraftBlockMessage(failurePrefix, tipParts, tipParts.size() >= 8);
    }

    /**
     * 拼装耗材待签发草稿阻断文案。
     *
     * @param drafts         未签发草稿
     * @param failurePrefix  失败前缀
     * @return 用户可见文案
     */
    private String buildDeviceUnsignedDraftBlockMessage(
        List<StaleUnsignedDeviceRequestDraftQueryModel> drafts,
        String failurePrefix
    ) {
        Set<Long> doctorIds = new HashSet<>();
        Set<Long> patientIds = new HashSet<>();
        Set<Long> deviceDefIds = new HashSet<>();
        for (StaleUnsignedDeviceRequestDraftQueryModel draft : drafts) {
            if (draft == null) {
                continue;
            }
            if (draft.getRequesterId() != null) {
                doctorIds.add(draft.getRequesterId());
            }
            if (draft.getPatientId() != null) {
                patientIds.add(draft.getPatientId());
            }
            if (draft.getDeviceDefId() != null) {
                deviceDefIds.add(draft.getDeviceDefId());
            }
        }
        Map<Long, String> doctorNames = this.mapDoctorNames(doctorIds);
        Map<Long, String> patientNames = this.patientQueryService.findPatientNamesByIds(patientIds);
        Map<Long, String> deviceNames = this.mapDeviceNames(deviceDefIds);
        List<String> tipParts = new ArrayList<>();
        for (StaleUnsignedDeviceRequestDraftQueryModel draft : drafts) {
            if (draft == null || draft.getId() == null) {
                continue;
            }
            String patientName = null;
            if (patientNames != null) {
                patientName = patientNames.get(draft.getPatientId());
            }
            tipParts.add(this.formatTipPart(
                doctorNames.get(draft.getRequesterId()),
                patientName,
                deviceNames.get(draft.getDeviceDefId())));
            if (tipParts.size() >= 8) {
                break;
            }
        }
        return this.joinUnsignedDraftBlockMessage(failurePrefix, tipParts, tipParts.size() >= 8);
    }

    /**
     * 拼接「前缀：存在待签发…：tip；tip」文案。
     *
     * @param failurePrefix 失败前缀
     * @param tipParts      tip 片段
     * @param truncated     是否已截断
     * @return 完整文案
     */
    private String joinUnsignedDraftBlockMessage(
        String failurePrefix,
        List<String> tipParts,
        boolean truncated
    ) {
        StringBuilder builder = new StringBuilder(failurePrefix)
            .append("：存在待签发医嘱草稿，请联系开立医生自行删除后再改售价");
        // 业务分支：无 tip 明细时仅返回通用句
        if (tipParts == null || tipParts.isEmpty()) {
            return builder.toString();
        }
        builder.append("：");
        for (int index = 0; index < tipParts.size(); index++) {
            if (index > 0) {
                builder.append("；");
            }
            builder.append(tipParts.get(index));
        }
        if (truncated) {
            builder.append("…");
        }
        return builder.toString();
    }

    /**
     * 单条 tip：张三大夫给患者李四开的【阿莫西林】（与调价 {@code buildFreshDraftBlockMessage} 同款）。
     *
     * @param doctorName  医生名
     * @param patientName 患者名
     * @param itemName    项目名
     * @return tip 片段
     */
    private String formatTipPart(String doctorName, String patientName, String itemName) {
        String doctor = doctorName;
        if (StringUtils.isEmpty(doctor)) {
            doctor = "未知医生";
        }
        String patient = patientName;
        if (StringUtils.isEmpty(patient)) {
            patient = "未知患者";
        }
        String item = itemName;
        if (StringUtils.isEmpty(item)) {
            item = "未知项目";
        }
        return doctor + "大夫给患者" + patient + "开的【" + item + "】";
    }

    /**
     * 批量解析医生姓名；map 未命中时回落单条读。
     *
     * @param doctorIds 开立人主键
     * @return id → name
     */
    private Map<Long, String> mapDoctorNames(Set<Long> doctorIds) {
        Map<Long, String> names = new HashMap<>();
        if (doctorIds == null || doctorIds.isEmpty()) {
            return names;
        }
        Map<Long, String> batch = this.practitionerQueryService.mapNamesByIds(doctorIds);
        if (batch != null) {
            names.putAll(batch);
        }
        for (Long doctorId : doctorIds) {
            // 业务分支：批量未命中再单条补
            if (doctorId == null) {
                continue;
            }
            if (!StringUtils.isEmpty(names.get(doctorId))) {
                continue;
            }
            Practitioner practitioner = this.practitionerQueryService.findById(doctorId);
            if (practitioner != null) {
                names.put(doctorId, practitioner.getName());
            }
        }
        return names;
    }

    /**
     * 批量解析药品定义名称。
     *
     * @param medicationIds 药品定义主键
     * @return id → name
     */
    private Map<Long, String> mapMedicationNames(Set<Long> medicationIds) {
        Map<Long, String> names = new HashMap<>();
        if (medicationIds == null || medicationIds.isEmpty()) {
            return names;
        }
        List<MedicationDefinition> definitions =
            this.medicationDefinitionQueryService.findAllByIds(medicationIds);
        if (definitions == null) {
            return names;
        }
        for (MedicationDefinition definition : definitions) {
            if (definition == null || definition.getId() == null) {
                continue;
            }
            names.put(definition.getId(), definition.getName());
        }
        return names;
    }

    /**
     * 批量解析耗材定义名称。
     *
     * @param deviceDefIds 耗材定义主键
     * @return id → name
     */
    private Map<Long, String> mapDeviceNames(Set<Long> deviceDefIds) {
        Map<Long, String> names = new HashMap<>();
        if (deviceDefIds == null || deviceDefIds.isEmpty()) {
            return names;
        }
        List<DeviceDefinition> definitions =
            this.deviceDefinitionQueryService.getAllDeviceDefinitions(deviceDefIds);
        if (definitions == null) {
            return names;
        }
        for (DeviceDefinition definition : definitions) {
            if (definition == null || definition.getId() == null) {
                continue;
            }
            names.put(definition.getId(), definition.getName());
        }
        return names;
    }
}
