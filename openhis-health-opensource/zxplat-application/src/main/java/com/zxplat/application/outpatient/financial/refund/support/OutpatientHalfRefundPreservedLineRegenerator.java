/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.outpatient.financial.refund.support;

import com.zxplat.application.outpatient.doctorstation.advice.support.OrderRequestFifoSignContextLoader;
import com.zxplat.application.shared.product.DoctorStationAdviceFifoAllocationAssembler;
import com.zxplat.domain.administration.chargeitem.command.CreateChargeItemsLinkingRegeneratedAnchorsCommand;
import com.zxplat.domain.administration.chargeitem.entity.ChargeItem;
import com.zxplat.domain.administration.chargeitem.query.ChargeItemQueryCommand;
import com.zxplat.domain.administration.chargeitem.service.ChargeItemDomainService;
import com.zxplat.domain.administration.chargeitem.service.ChargeItemQueryService;
import com.zxplat.domain.medication.medicationdispense.command.ReplaceFifoMedicationDispenseDraftsCommand;
import com.zxplat.domain.medication.medicationdispense.service.MedicationDispenseDomainService;
import com.zxplat.domain.medication.medicationdispense.service.MedicationDispenseQueryService;
import com.zxplat.domain.medication.medicationrequest.command.CloneMedicationRequestForPreservedChargeRegenerationCommand;
import com.zxplat.domain.medication.medicationrequest.queries.model.MedicationRequestFifoSignContext;
import com.zxplat.domain.medication.medicationrequest.service.MedicationRequestDomainService;
import com.zxplat.domain.share.constants.ErrorCodeConstants;
import com.zxplat.domain.share.constants.TableNameConstants;
import com.zxplat.domain.share.enums.ChargeItemStatus;
import com.zxplat.domain.share.enums.GenerateSource;
import com.zxplat.domain.share.enums.MedicationDispenseType;
import com.zxplat.domain.workflow.devicedispense.command.ReplaceFifoDeviceDispenseDraftsCommand;
import com.zxplat.domain.workflow.devicedispense.service.DeviceDispenseDomainService;
import com.zxplat.domain.workflow.devicedispense.service.DeviceDispenseQueryService;
import com.zxplat.domain.workflow.devicerequest.command.CloneDeviceRequestForPreservedChargeRegenerationCommand;
import com.zxplat.domain.workflow.devicerequest.queries.model.DeviceRequestFifoSignContext;
import com.zxplat.domain.workflow.devicerequest.service.DeviceRequestDomainService;
import com.zxplat.domain.workflow.servicerequest.command.CloneServiceRequestForPreservedChargeRegenerationCommand;
import com.zxplat.domain.workflow.servicerequest.service.ServiceRequestDomainService;
import com.zxplat.framework.core.application.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * 门诊半退系统自动重开（执行侧 IF-REF-05 / BR-DRA-004 / BR-REF-007）。
 *
 * <p>业务等同医生重开：克隆上游为可收费 {@code ACTIVE}（来源仅 {@code half-refund-reopen} 与手开不同），
 * 再<strong>抄医生签发同构</strong> FIFO 落发放草稿，最后落库新 {@code PLANNED} 收费行并写 {@code refund_id} 血缘。
 * 原 SETTLED/REFUNDED 单据只留血缘、不参与再收费。</p>
 */
@Component
@RequiredArgsConstructor
public class OutpatientHalfRefundPreservedLineRegenerator {

    /** 收费明细写侧：落库保留链新行。 */
    private final ChargeItemDomainService chargeItemDomainService;

    /** 收费明细读侧：装载源行与已有再生叶。 */
    private final ChargeItemQueryService chargeItemQueryService;

    /** 药品申请写侧：保留链克隆。 */
    private final MedicationRequestDomainService medicationRequestDomainService;

    /** 药品发放写侧：签发同构 FIFO 草稿。 */
    private final MedicationDispenseDomainService medicationDispenseDomainService;

    /** 药品发放读侧：发放表锚点反查药嘱。 */
    private final MedicationDispenseQueryService medicationDispenseQueryService;

    /** 耗材请求写侧：保留链克隆。 */
    private final DeviceRequestDomainService deviceRequestDomainService;

    /** 耗材发放写侧：签发同构 FIFO 草稿。 */
    private final DeviceDispenseDomainService deviceDispenseDomainService;

    /** 耗材发放读侧：发放表锚点反查请求。 */
    private final DeviceDispenseQueryService deviceDispenseQueryService;

    /** 诊疗申请写侧：保留链克隆。 */
    private final ServiceRequestDomainService serviceRequestDomainService;

    /** 签发 FIFO 上下文装载（与医生站签发同口径）。 */
    private final OrderRequestFifoSignContextLoader orderRequestFifoSignContextLoader;

    /** 医生站 FIFO 分段装配（与签发同入口）。 */
    private final DoctorStationAdviceFifoAllocationAssembler doctorStationAdviceFifoAllocationAssembler;

    /**
     * 半退保留源规格：源收费行 + 可选保留数量（空=项目半退整行复刻）。
     */
    public static final class PreservedSourceSpec {
        /** 源收费明细主键。 */
        private final Long sourceChargeItemId;
        /** 数量半退保留量；空表示整行复刻。 */
        private final BigDecimal preservedQuantity;

        /**
         * @param sourceChargeItemId 源收费明细主键
         * @param preservedQuantity  保留量；空=整行复刻
         */
        public PreservedSourceSpec(Long sourceChargeItemId, BigDecimal preservedQuantity) {
            this.sourceChargeItemId = sourceChargeItemId;
            this.preservedQuantity = preservedQuantity;
        }

        /**
         * @return 源收费明细主键
         */
        public Long getSourceChargeItemId() {
            return sourceChargeItemId;
        }

        /**
         * @return 保留量；空=整行复刻
         */
        public BigDecimal getPreservedQuantity() {
            return preservedQuantity;
        }
    }

    /**
     * 按保留源规格再生：已有有效再生叶则复用，否则克隆上游 + 签发同构发放 + 落库新 PLANNED 行。
     *
     * @param encounterId 就诊主键
     * @param operatorId  操作人主键
     * @param sources     保留源规格（去重按源主键，后者覆盖）
     * @return 待再结算的新收费明细主键（含 FIFO 多段全叶）
     */
    public List<Long> regenerateOrReuse(Long encounterId, Long operatorId, List<PreservedSourceSpec> sources) {
        // Gate：无保留源则跳过。
        if (sources == null || sources.isEmpty()) {
            return Collections.emptyList();
        }
        if (encounterId == null || operatorId == null) {
            throw new BusinessException(ErrorCodeConstants.CHARGE_ITEM_INVALID_ARGUMENT, "半退保留再生就诊/操作人不能为空");
        }
        // Pre：同批按源主键去重，保留最后一次规格（数量半退优先于整行复刻时可覆盖）。
        LinkedHashMap<Long, PreservedSourceSpec> uniqueBySource = new LinkedHashMap<>();
        for (PreservedSourceSpec spec : sources) {
            if (spec == null || spec.getSourceChargeItemId() == null) {
                continue;
            }
            uniqueBySource.put(spec.getSourceChargeItemId(), spec);
        }
        if (uniqueBySource.isEmpty()) {
            return Collections.emptyList();
        }
        List<Long> sourceIds = new ArrayList<>(uniqueBySource.keySet());
        ChargeItemQueryCommand loadCmd = new ChargeItemQueryCommand();
        loadCmd.setIds(sourceIds);
        List<ChargeItem> sourceRows = this.chargeItemQueryService.loadChargeItemsByIds(loadCmd);
        Map<Long, ChargeItem> chargeById = new HashMap<>();
        for (ChargeItem row : sourceRows) {
            chargeById.put(row.getId(), row);
        }
        // Pre：已存在有效再生叶则复用，避免重复克隆。
        Map<Long, Long> existingLeafBySource =
            this.chargeItemQueryService.mapPreservedNewChargeItemIdBySourceId(encounterId, sourceIds);
        LinkedHashSet<Long> resultIds = new LinkedHashSet<>();
        List<Long> sourcesNeedingCreate = new ArrayList<>();
        for (Long sourceId : sourceIds) {
            Long existingLeaf = existingLeafBySource.get(sourceId);
            if (existingLeaf != null) {
                // Asm：复用已有叶；同源多段 FIFO 一并发齐。
                resultIds.addAll(this.listActiveRegenerationLeafIdsForSource(sourceId));
                continue;
            }
            sourcesNeedingCreate.add(sourceId);
        }
        List<CreateChargeItemsLinkingRegeneratedAnchorsCommand.Item> anchors = new ArrayList<>();
        for (Long sourceId : sourcesNeedingCreate) {
            ChargeItem src = chargeById.get(sourceId);
            if (src == null) {
                throw new BusinessException(ErrorCodeConstants.CHARGE_ITEM_NOT_FOUND, "半退保留源收费明细不存在");
            }
            if (!encounterId.equals(src.getEncounterId())) {
                throw new BusinessException(ErrorCodeConstants.CHARGE_ITEM_RULE_CONFLICT, "半退保留源不属于当前就诊");
            }
            // Pre：挂号费不可走半退保留链。
            if (TableNameConstants.ADM_HEALTHCARE_SERVICE.equals(src.getServiceTable())) {
                throw new BusinessException(
                    ErrorCodeConstants.CHARGE_ITEM_RULE_CONFLICT,
                    "挂号费请通过退号办理，不可半退保留重开"
                );
            }
            PreservedSourceSpec spec = uniqueBySource.get(sourceId);
            BigDecimal preservedQuantity = null;
            if (spec != null) {
                preservedQuantity = spec.getPreservedQuantity();
            }
            // Cmd：克隆上游后按医生签发同构落发放，再装配收费锚点。
            anchors.addAll(this.buildRegenerationAnchorsAfterDoctorEquivalentOpen(
                operatorId, src, preservedQuantity));
        }
        // Pre：无需新建则直接返回已复用主键。
        if (anchors.isEmpty()) {
            return new ArrayList<>(resultIds);
        }
        CreateChargeItemsLinkingRegeneratedAnchorsCommand cmd = new CreateChargeItemsLinkingRegeneratedAnchorsCommand();
        cmd.setOperatorId(operatorId);
        cmd.setItems(anchors);
        // Cmd：批量落库新账单行并链回源行。
        this.chargeItemDomainService.createChargeItemsLinkingRegeneratedAnchors(cmd);
        for (Long sourceId : sourcesNeedingCreate) {
            resultIds.addAll(this.listActiveRegenerationLeafIdsForSource(sourceId));
        }
        return new ArrayList<>(resultIds);
    }

    /**
     * 克隆上游并抄医生签发路径生成发放锚点（诊疗无发放则仅请求锚点）。
     *
     * @param operatorId        操作人主键
     * @param src               源收费行
     * @param preservedQuantity 数量半退保留量；空=整行复刻
     * @return 待落库收费锚点（FIFO 多段可多条）
     */
    private List<CreateChargeItemsLinkingRegeneratedAnchorsCommand.Item> buildRegenerationAnchorsAfterDoctorEquivalentOpen(
        Long operatorId,
        ChargeItem src,
        BigDecimal preservedQuantity
    ) {
        // Pre：药品路径（含发放表锚点）——克隆后 FIFO 发放再挂费。
        if (this.isMedicationAnchoredChargeItem(src)) {
            return this.buildMedicationAnchors(operatorId, src, preservedQuantity);
        }
        // Pre：耗材路径——克隆后 FIFO 发材再挂费。
        if (this.isDeviceAnchoredChargeItem(src)) {
            return this.buildDeviceAnchors(operatorId, src, preservedQuantity);
        }
        // Pre：诊疗路径——无发放，仅请求锚点。
        if (TableNameConstants.WKF_SERVICE_REQUEST.equals(src.getServiceTable())) {
            CloneServiceRequestForPreservedChargeRegenerationCommand command =
                new CloneServiceRequestForPreservedChargeRegenerationCommand();
            command.setSourceServiceRequestId(src.getServiceId());
            command.setOperatorId(operatorId);
            command.setPreservedQuantity(preservedQuantity);
            Long newServiceId =
                this.serviceRequestDomainService.cloneServiceRequestForPreservedChargeRegeneration(command);
            CreateChargeItemsLinkingRegeneratedAnchorsCommand.Item anchor =
                new CreateChargeItemsLinkingRegeneratedAnchorsCommand.Item();
            anchor.setSourceChargeItemId(src.getId());
            anchor.setNewServiceTable(TableNameConstants.WKF_SERVICE_REQUEST);
            anchor.setNewServiceId(newServiceId);
            anchor.setNewDispenseTable(null);
            anchor.setNewDispenseId(null);
            anchor.setPreservedQuantity(preservedQuantity);
            return Collections.singletonList(anchor);
        }
        throw new BusinessException(ErrorCodeConstants.CHARGE_ITEM_RULE_CONFLICT, "保留链暂不支持该业务来源表类型");
    }

    /**
     * 药品：克隆药嘱后抄签发 FIFO 落发放，按分段装配收费锚点。
     *
     * @param operatorId        操作人
     * @param src               源收费行
     * @param preservedQuantity 保留量；空=整行
     * @return 收费锚点列表
     */
    private List<CreateChargeItemsLinkingRegeneratedAnchorsCommand.Item> buildMedicationAnchors(
        Long operatorId,
        ChargeItem src,
        BigDecimal preservedQuantity
    ) {
        Long medicationRequestId = this.resolveMedicationRequestId(src);
        if (medicationRequestId == null) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_ITEM_RULE_CONFLICT,
                "保留链药品收费明细无法解析药品申请锚点"
            );
        }
        CloneMedicationRequestForPreservedChargeRegenerationCommand command =
            new CloneMedicationRequestForPreservedChargeRegenerationCommand();
        command.setSourceMedicationRequestId(medicationRequestId);
        command.setOperatorId(operatorId);
        command.setPreservedQuantity(preservedQuantity);
        Long newMedReqId =
            this.medicationRequestDomainService.cloneMedicationRequestForPreservedChargeRegeneration(command);
        // Pre：与医生站签发同口径装 FIFO 上下文。
        MedicationRequestFifoSignContext fifoCtx =
            this.orderRequestFifoSignContextLoader.loadMedicationFifoSignContextOrThrow(newMedReqId);
        Long orgId = src.getOrgId();
        if (orgId == null) {
            orgId = src.getRequestingOrgId();
        }
        if (orgId == null) {
            throw new BusinessException(ErrorCodeConstants.CHARGE_ITEM_RULE_CONFLICT, "半退重开药品缺少机构，无法 FIFO 定批");
        }
        // Pre：半退自动化视为医生已确认跨批（线下流程已发生过一次）。
        boolean outpatientSkinTestPreferSingleLot = Boolean.TRUE.equals(fifoCtx.getSkinTestFlag());
        List<ReplaceFifoMedicationDispenseDraftsCommand.Segment> segments =
            this.doctorStationAdviceFifoAllocationAssembler.allocateMedicationFifo(
                orgId,
                fifoCtx.getEncounterId(),
                fifoCtx.getMedicationId(),
                fifoCtx.getCatalogCategoryCode(),
                fifoCtx.getMethodCode(),
                fifoCtx.getUnitCode(),
                fifoCtx.getQuantity(),
                outpatientSkinTestPreferSingleLot,
                true);
        ReplaceFifoMedicationDispenseDraftsCommand fifoCmd = new ReplaceFifoMedicationDispenseDraftsCommand();
        fifoCmd.setOperatorId(operatorId);
        fifoCmd.setMedReqId(fifoCtx.getMedReqId());
        fifoCmd.setMedicationId(fifoCtx.getMedicationId());
        fifoCmd.setEncounterId(fifoCtx.getEncounterId());
        fifoCmd.setPatientId(fifoCtx.getPatientId());
        fifoCmd.setUnitCode(fifoCtx.getUnitCode());
        fifoCmd.setDispenseEnum(MedicationDispenseType.OUTPATIENT);
        fifoCmd.setSegments(segments);
        // Cmd：抄签发入口替换为 FIFO 发放草稿。
        List<Long> dispenseIds =
            this.medicationDispenseDomainService.replaceFifoDraftDispensesAfterDoctorStationSign(fifoCmd);
        if (dispenseIds == null || dispenseIds.isEmpty()) {
            throw new BusinessException(ErrorCodeConstants.CHARGE_ITEM_RULE_CONFLICT, "半退重开药品未生成发放草稿");
        }
        if (dispenseIds.size() != segments.size()) {
            throw new BusinessException(ErrorCodeConstants.CHARGE_ITEM_RULE_CONFLICT, "半退重开药品发放分段与 FIFO 不一致");
        }
        List<CreateChargeItemsLinkingRegeneratedAnchorsCommand.Item> anchors = new ArrayList<>();
        for (int i = 0; i < dispenseIds.size(); i++) {
            ReplaceFifoMedicationDispenseDraftsCommand.Segment segment = segments.get(i);
            CreateChargeItemsLinkingRegeneratedAnchorsCommand.Item anchor =
                new CreateChargeItemsLinkingRegeneratedAnchorsCommand.Item();
            anchor.setSourceChargeItemId(src.getId());
            anchor.setNewServiceTable(TableNameConstants.MED_MEDICATION_REQUEST);
            anchor.setNewServiceId(newMedReqId);
            anchor.setNewDispenseTable(TableNameConstants.MED_MEDICATION_DISPENSE);
            anchor.setNewDispenseId(dispenseIds.get(i));
            anchor.setPreservedQuantity(this.resolveAnchorPreservedQuantity(src, segment.getQuantity(), preservedQuantity));
            anchors.add(anchor);
        }
        return anchors;
    }

    /**
     * 耗材：克隆请求后抄签发 FIFO 落发材，按分段装配收费锚点。
     *
     * @param operatorId        操作人
     * @param src               源收费行
     * @param preservedQuantity 保留量；空=整行
     * @return 收费锚点列表
     */
    private List<CreateChargeItemsLinkingRegeneratedAnchorsCommand.Item> buildDeviceAnchors(
        Long operatorId,
        ChargeItem src,
        BigDecimal preservedQuantity
    ) {
        Long deviceRequestId = this.resolveDeviceRequestId(src);
        if (deviceRequestId == null) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_ITEM_RULE_CONFLICT,
                "保留链耗材收费明细无法解析耗材申请锚点"
            );
        }
        CloneDeviceRequestForPreservedChargeRegenerationCommand command =
            new CloneDeviceRequestForPreservedChargeRegenerationCommand();
        command.setSourceDeviceRequestId(deviceRequestId);
        command.setOperatorId(operatorId);
        command.setPreservedQuantity(preservedQuantity);
        Long newDeviceReqId =
            this.deviceRequestDomainService.cloneDeviceRequestForPreservedChargeRegeneration(command);
        DeviceRequestFifoSignContext fifoCtx =
            this.orderRequestFifoSignContextLoader.loadDeviceFifoSignContextOrThrow(newDeviceReqId);
        Long orgId = src.getOrgId();
        if (orgId == null) {
            orgId = src.getRequestingOrgId();
        }
        if (orgId == null) {
            throw new BusinessException(ErrorCodeConstants.CHARGE_ITEM_RULE_CONFLICT, "半退重开耗材缺少机构，无法 FIFO 定批");
        }
        Long deviceSignDispenseLocationId =
            this.doctorStationAdviceFifoAllocationAssembler.resolveDeviceDispenseLocationOrThrow(
                orgId,
                fifoCtx.getDeviceDefId(),
                fifoCtx.getCatalogCategoryCode(),
                null,
                fifoCtx.getPerformLocationId(),
                fifoCtx.getLocationId());
        List<ReplaceFifoDeviceDispenseDraftsCommand.Segment> segments =
            this.doctorStationAdviceFifoAllocationAssembler.allocateDeviceFifoAtPerformLocation(
                fifoCtx.getEncounterId(),
                deviceSignDispenseLocationId,
                fifoCtx.getDeviceDefId(),
                fifoCtx.getUnitCode(),
                fifoCtx.getQuantity());
        ReplaceFifoDeviceDispenseDraftsCommand fifoDevCmd = new ReplaceFifoDeviceDispenseDraftsCommand();
        fifoDevCmd.setOperatorId(operatorId);
        fifoDevCmd.setDeviceReqId(fifoCtx.getDeviceReqId());
        fifoDevCmd.setDeviceDefId(fifoCtx.getDeviceDefId());
        fifoDevCmd.setEncounterId(fifoCtx.getEncounterId());
        fifoDevCmd.setPatientId(fifoCtx.getPatientId());
        fifoDevCmd.setUnitCode(fifoCtx.getUnitCode());
        fifoDevCmd.setSegments(segments);
        List<Long> dispenseIds =
            this.deviceDispenseDomainService.replaceFifoDraftDispensesAfterDoctorStationSign(fifoDevCmd);
        if (dispenseIds == null || dispenseIds.isEmpty()) {
            throw new BusinessException(ErrorCodeConstants.CHARGE_ITEM_RULE_CONFLICT, "半退重开耗材未生成发放草稿");
        }
        if (dispenseIds.size() != segments.size()) {
            throw new BusinessException(ErrorCodeConstants.CHARGE_ITEM_RULE_CONFLICT, "半退重开耗材发放分段与 FIFO 不一致");
        }
        if (!segments.isEmpty()) {
            this.deviceRequestDomainService.bindLotNumberAfterDoctorStationFifoSign(
                fifoCtx.getDeviceReqId(),
                segments.get(0).getLotNumber());
        }
        this.deviceRequestDomainService.bindDispenseLocationsAfterDoctorStationFifoSign(
            fifoCtx.getDeviceReqId(),
            deviceSignDispenseLocationId);
        List<CreateChargeItemsLinkingRegeneratedAnchorsCommand.Item> anchors = new ArrayList<>();
        for (int i = 0; i < dispenseIds.size(); i++) {
            ReplaceFifoDeviceDispenseDraftsCommand.Segment segment = segments.get(i);
            CreateChargeItemsLinkingRegeneratedAnchorsCommand.Item anchor =
                new CreateChargeItemsLinkingRegeneratedAnchorsCommand.Item();
            anchor.setSourceChargeItemId(src.getId());
            anchor.setNewServiceTable(TableNameConstants.WKF_DEVICE_REQUEST);
            anchor.setNewServiceId(newDeviceReqId);
            anchor.setNewDispenseTable(TableNameConstants.WKF_DEVICE_DISPENSE);
            anchor.setNewDispenseId(dispenseIds.get(i));
            anchor.setPreservedQuantity(this.resolveAnchorPreservedQuantity(src, segment.getQuantity(), preservedQuantity));
            anchors.add(anchor);
        }
        return anchors;
    }

    /**
     * 解析单段收费锚点的保留量：等于源量则整行复刻；小于源量则按段量分摊金额。
     *
     * @param src                     源收费行
     * @param segmentQuantity         FIFO 分段数量
     * @param requestPreservedQuantity 规格层保留量（数量半退）；空=项目半退
     * @return 写入锚点的保留量；空=整行复刻
     */
    private BigDecimal resolveAnchorPreservedQuantity(
        ChargeItem src,
        BigDecimal segmentQuantity,
        BigDecimal requestPreservedQuantity
    ) {
        BigDecimal sourceQty = src.getQuantityValue();
        // Gate：无分段量时回落规格保留量。
        if (segmentQuantity == null) {
            return requestPreservedQuantity;
        }
        // 分段量等于源量：整行复刻（禁止走「须小于源量」门禁）。
        if (sourceQty != null && segmentQuantity.compareTo(sourceQty) == 0) {
            return null;
        }
        // 分段量小于源量：按段量分摊（多段合计对齐保留总量）。
        if (sourceQty != null && segmentQuantity.compareTo(sourceQty) < 0
            && segmentQuantity.compareTo(BigDecimal.ZERO) > 0) {
            return segmentQuantity;
        }
        return requestPreservedQuantity;
    }

    /**
     * 列出某源收费行当前有效的半退再生叶主键（含 FIFO 多段）。
     *
     * @param sourceChargeItemId 源收费主键
     * @return 再生叶主键
     */
    private List<Long> listActiveRegenerationLeafIdsForSource(Long sourceChargeItemId) {
        List<ChargeItem> leaves =
            this.chargeItemQueryService.listChargeItemsByRefundIds(Collections.singletonList(sourceChargeItemId));
        List<Long> ids = new ArrayList<>();
        String halfRefundSource = GenerateSource.HALF_REFUND_REOPEN.getCode();
        for (ChargeItem leaf : leaves) {
            if (leaf == null || leaf.getId() == null) {
                continue;
            }
            if (Boolean.TRUE.equals(leaf.getIsDeleted())) {
                continue;
            }
            // 仅收半退自动重开叶；金额为正的再生叶。
            if (!halfRefundSource.equals(leaf.getGenerateSourceEnum())) {
                continue;
            }
            if (leaf.getQuantityValue() != null && leaf.getQuantityValue().compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            // 待收费或已再结均可作为「已有叶」复用/汇总。
            if (ChargeItemStatus.PLANNED.getCode().equals(leaf.getStatusEnum())
                || ChargeItemStatus.SETTLED.getCode().equals(leaf.getStatusEnum())) {
                ids.add(leaf.getId());
            }
        }
        return ids;
    }

    /**
     * 判断收费行是否锚定药品业务。
     *
     * @param row 收费明细
     * @return 是否药品路径
     */
    private boolean isMedicationAnchoredChargeItem(ChargeItem row) {
        if (TableNameConstants.MED_MEDICATION_REQUEST.equals(row.getServiceTable())) {
            return true;
        }
        if (TableNameConstants.MED_MEDICATION_DISPENSE.equals(row.getServiceTable())) {
            return true;
        }
        if (TableNameConstants.MED_MEDICATION_DISPENSE.equals(row.getDispenseTable()) && row.getDispenseId() != null) {
            return true;
        }
        return false;
    }

    /**
     * 判断收费行是否锚定耗材业务。
     *
     * @param row 收费明细
     * @return 是否耗材路径
     */
    private boolean isDeviceAnchoredChargeItem(ChargeItem row) {
        if (TableNameConstants.WKF_DEVICE_REQUEST.equals(row.getServiceTable())) {
            return true;
        }
        if (TableNameConstants.WKF_DEVICE_DISPENSE.equals(row.getServiceTable())) {
            return true;
        }
        if (TableNameConstants.WKF_DEVICE_DISPENSE.equals(row.getDispenseTable()) && row.getDispenseId() != null) {
            return true;
        }
        return false;
    }

    /**
     * 解析药品申请主键。
     *
     * @param row 收费明细
     * @return 药品申请主键；非药品路径返回 null
     */
    private Long resolveMedicationRequestId(ChargeItem row) {
        if (TableNameConstants.MED_MEDICATION_REQUEST.equals(row.getServiceTable())) {
            return row.getServiceId();
        }
        Long dispenseId = null;
        if (TableNameConstants.MED_MEDICATION_DISPENSE.equals(row.getServiceTable())) {
            dispenseId = row.getServiceId();
        } else if (TableNameConstants.MED_MEDICATION_DISPENSE.equals(row.getDispenseTable())) {
            dispenseId = row.getDispenseId();
        }
        if (dispenseId == null) {
            return null;
        }
        Map<Long, Long> mapped =
            this.medicationDispenseQueryService.mapMedicationDispenseIdsToMedReqIds(Collections.singletonList(dispenseId));
        return mapped.get(dispenseId);
    }

    /**
     * 解析耗材申请主键。
     *
     * @param row 收费明细
     * @return 耗材申请主键；非耗材路径返回 null
     */
    private Long resolveDeviceRequestId(ChargeItem row) {
        if (TableNameConstants.WKF_DEVICE_REQUEST.equals(row.getServiceTable())) {
            return row.getServiceId();
        }
        Long dispenseId = null;
        if (TableNameConstants.WKF_DEVICE_DISPENSE.equals(row.getServiceTable())) {
            dispenseId = row.getServiceId();
        } else if (TableNameConstants.WKF_DEVICE_DISPENSE.equals(row.getDispenseTable())) {
            dispenseId = row.getDispenseId();
        }
        if (dispenseId == null) {
            return null;
        }
        Map<Long, Long> mapped =
            this.deviceDispenseQueryService.mapDeviceDispenseIdsToDeviceReqIds(Collections.singletonList(dispenseId));
        return mapped.get(dispenseId);
    }

    /**
     * 过滤仍可作为保留展示的收费行状态（申请后尚未执行时源行多为 SETTLED；脏数据可含 PLANNED）。
     *
     * @param statusEnum 状态码
     * @return 是否可作保留展示
     */
    public static boolean isPreservedDisplayStatus(String statusEnum) {
        if (ChargeItemStatus.SETTLED.getCode().equals(statusEnum)) {
            return true;
        }
        if (ChargeItemStatus.PLANNED.getCode().equals(statusEnum)) {
            return true;
        }
        return false;
    }
}
