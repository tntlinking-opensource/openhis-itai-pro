/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.cqs.bridge.assembler;

import com.zxplat.domain.administration.chargeitem.entity.ChargeItem;
import com.zxplat.domain.administration.chargeitem.query.ChargeItemQueryCommand;
import com.zxplat.domain.administration.chargeitem.service.ChargeItemQueryService;
import com.zxplat.domain.administration.chargeitemdefinition.entity.ChargeItemDefinition;
import com.zxplat.domain.administration.chargeitemdefinition.service.ChargeItemDefinitionQueryService;
import com.zxplat.domain.administration.devicedefinition.entity.DeviceDefinition;
import com.zxplat.domain.administration.devicedefinition.service.DeviceDefinitionQueryService;
import com.zxplat.domain.administration.encounter.queries.model.EncounterDiagnosisQueryModel;
import com.zxplat.domain.administration.encounter.queries.model.OutpatientEncounterContextQueryModel;
import com.zxplat.domain.administration.encounter.service.EncounterContextQueryService;
import com.zxplat.domain.administration.encounter.service.EncounterQueryService;
import com.zxplat.domain.clinical.conditiondefinition.queries.model.ConditionDefinitionBatchItemQueryModel;
import com.zxplat.domain.clinical.conditiondefinition.service.ConditionDefinitionQueryService;
import com.zxplat.domain.medication.medicationdefinition.entity.MedicationDefinition;
import com.zxplat.domain.medication.medicationdefinition.service.MedicationDefinitionQueryService;
import com.zxplat.domain.share.constants.CqsHookConstants;
import com.zxplat.domain.share.constants.TableNameConstants;
import com.zxplat.domain.share.enums.ChargeItemStatus;
import com.zxplat.domain.workflow.activitydefinition.entity.ActivityDefinition;
import com.zxplat.domain.workflow.activitydefinition.service.ActivityDefinitionQueryService;
import com.zxplat.plugin.cqs.bridge.config.CqsHookProperties;
import com.zxplat.plugin.cqs.bridge.dto.CqsHookChargeBody;
import com.zxplat.plugin.cqs.bridge.dto.CqsHookDiagnosisBody;
import com.zxplat.plugin.cqs.bridge.dto.CqsHookInvokeRequestBody;
import com.zxplat.plugin.cqs.bridge.dto.CqsHookPatientBody;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * 将门诊就诊上下文组装为 CQS Hook 最小请求体。
 */
@Component
@RequiredArgsConstructor
public class CqsHookRequestAssembler {

    private final EncounterContextQueryService encounterContextQueryService;
    private final EncounterQueryService encounterQueryService;
    private final ChargeItemQueryService chargeItemQueryService;
    private final ChargeItemDefinitionQueryService chargeItemDefinitionQueryService;
    private final ConditionDefinitionQueryService conditionDefinitionQueryService;
    private final ActivityDefinitionQueryService activityDefinitionQueryService;
    private final MedicationDefinitionQueryService medicationDefinitionQueryService;
    private final DeviceDefinitionQueryService deviceDefinitionQueryService;
    private final CqsHookProperties properties;

    /**
     * 组装 IF-HOOK-01 请求。
     *
     * @param encounterId 就诊主键
     * @return 请求体
     */
    public CqsHookInvokeRequestBody assemble(Long encounterId) {
        OutpatientEncounterContextQueryModel ctx =
                encounterContextQueryService.mustGetOutpatientContextByEncounterId(encounterId);

        CqsHookInvokeRequestBody body = new CqsHookInvokeRequestBody();
        body.setSiteId(properties.getSiteId());
        String externalId = resolveExternalEncounterId(ctx);
        body.setExternalEncounterId(externalId);
        body.setEncounterClass(CqsHookConstants.ENCOUNTER_CLASS_OUTPATIENT);

        LocalDateTime admitAt = ctx.getReceptionTime();
        // 业务：无接诊时刻则回退挂号开始时间，满足契约 admitAt 非空
        if (admitAt == null) {
            admitAt = ctx.getStartTime();
        }
        if (admitAt == null) {
            admitAt = LocalDateTime.now();
        }
        body.setAdmitAt(admitAt.toString());
        body.setDischargeAt(LocalDateTime.now().toString());

        if (StringUtils.hasText(ctx.getOrganizationName())) {
            body.setDeptCode(ctx.getOrganizationName().trim());
        }
        if (ctx.getDoctorId() != null) {
            body.setStaffCode(String.valueOf(ctx.getDoctorId()));
        }

        CqsHookPatientBody patient = new CqsHookPatientBody();
        patient.setSex(mapSex(ctx.getGenderEnum()));
        if (ctx.getPatientId() != null) {
            patient.setExternalPatientId(String.valueOf(ctx.getPatientId()));
        }
        body.setPatient(patient);

        List<CqsHookDiagnosisBody> diagnoses = mapDiagnoses(encounterId);
        List<CqsHookChargeBody> charges = mapCharges(encounterId);
        body.setDiagnoses(diagnoses);
        body.setCharges(charges);
        // 业务：内容指纹作 attempt，诊断/费用变化后同诊再完诊触发 CQS 重算，避免固定 :1 回放旧 MissingRequired
        body.setIdempotencyKey(
                CqsHookConstants.NODE_OP_ENCOUNTER_COMPLETE
                        + ":"
                        + externalId
                        + ":"
                        + contentAttemptToken(diagnoses, charges));
        return body;
    }

    /**
     * 解析外部就诊号：优先业务号，否则主键字符串。
     *
     * @param ctx 门诊上下文
     * @return 外部就诊号
     */
    private static String resolveExternalEncounterId(OutpatientEncounterContextQueryModel ctx) {
        if (StringUtils.hasText(ctx.getEncounterBusNo())) {
            return ctx.getEncounterBusNo().trim();
        }
        return String.valueOf(ctx.getEncounterId());
    }

    /**
     * HIS 行政性别 → CQS Hook 性别枚举。
     *
     * @param genderEnum HIS genderEnum code
     * @return Male/Female/Unknown
     */
    private static String mapSex(String genderEnum) {
        if (!StringUtils.hasText(genderEnum)) {
            return CqsHookConstants.SEX_UNKNOWN;
        }
        String code = genderEnum.trim();
        if (CqsHookConstants.HIS_GENDER_MALE.equalsIgnoreCase(code)) {
            return CqsHookConstants.SEX_MALE;
        }
        if (CqsHookConstants.HIS_GENDER_FEMALE.equalsIgnoreCase(code)) {
            return CqsHookConstants.SEX_FEMALE;
        }
        return CqsHookConstants.SEX_UNKNOWN;
    }

    /**
     * 装载就诊诊断为 Hook 诊断行（优先医保码 / 目录码）。
     *
     * @param encounterId 就诊主键
     * @return 诊断列表
     */
    private List<CqsHookDiagnosisBody> mapDiagnoses(Long encounterId) {
        List<EncounterDiagnosisQueryModel> rows = encounterQueryService.listEncounterDiagnoses(encounterId);
        List<CqsHookDiagnosisBody> list = new ArrayList<>();
        if (rows == null || rows.isEmpty()) {
            return list;
        }

        LinkedHashSet<Long> definitionIds = new LinkedHashSet<>();
        for (EncounterDiagnosisQueryModel row : rows) {
            if (row != null && row.getConditionDefinitionId() != null) {
                definitionIds.add(row.getConditionDefinitionId());
            }
        }
        Map<Long, ConditionDefinitionBatchItemQueryModel> defById = new HashMap<>();
        if (!definitionIds.isEmpty()) {
            List<ConditionDefinitionBatchItemQueryModel> defs =
                    conditionDefinitionQueryService.getConditionDefinitionListByIds(new ArrayList<>(definitionIds));
            for (ConditionDefinitionBatchItemQueryModel def : defs) {
                if (def != null && def.getId() != null) {
                    defById.put(def.getId(), def);
                }
            }
        }

        int seq = 1;
        for (EncounterDiagnosisQueryModel row : rows) {
            if (row == null) {
                continue;
            }
            CqsHookDiagnosisBody d = new CqsHookDiagnosisBody();
            ConditionDefinitionBatchItemQueryModel def = null;
            if (row.getConditionDefinitionId() != null) {
                def = defById.get(row.getConditionDefinitionId());
            }
            // 业务：优先医保病种码，其次临床目录码；均无则用定义主键占位
            if (def != null && StringUtils.hasText(def.getYbNo())) {
                d.setCode(def.getYbNo().trim());
            } else if (def != null && StringUtils.hasText(def.getConditionCode())) {
                d.setCode(def.getConditionCode().trim());
            } else if (row.getConditionDefinitionId() != null) {
                d.setCode(String.valueOf(row.getConditionDefinitionId()));
            }
            if (StringUtils.hasText(row.getDescription())) {
                d.setName(row.getDescription().trim());
            } else if (def != null && StringUtils.hasText(def.getName())) {
                d.setName(def.getName().trim());
            }
            if (row.getRank() != null) {
                d.setSequence(row.getRank());
            } else {
                d.setSequence(seq);
            }
            seq++;
            list.add(d);
        }
        return list;
    }

    /**
     * 装载就诊可收费明细为 Hook 费用行（完诊时多为 PLANNED）。
     *
     * @param encounterId 就诊主键
     * @return 费用列表
     */
    private List<CqsHookChargeBody> mapCharges(Long encounterId) {
        ChargeItemQueryCommand cmd = new ChargeItemQueryCommand();
        cmd.setEncounterId(encounterId);
        cmd.setExcludeSupersededSettledLines(Boolean.TRUE);
        List<ChargeItem> rows = chargeItemQueryService.listChargeItemsByEncounterId(cmd);
        List<CqsHookChargeBody> list = new ArrayList<>();
        if (rows == null || rows.isEmpty()) {
            return list;
        }

        List<ChargeItem> eligible = new ArrayList<>();
        LinkedHashSet<Long> definitionIds = new LinkedHashSet<>();
        for (ChargeItem row : rows) {
            if (!isHookEligibleCharge(row)) {
                continue;
            }
            eligible.add(row);
            if (row.getDefinitionId() != null) {
                definitionIds.add(row.getDefinitionId());
            }
        }
        if (eligible.isEmpty()) {
            return list;
        }

        Map<Long, ChargeItemDefinition> defById =
                chargeItemDefinitionQueryService.findAllDefinitionsByIdIn(definitionIds);
        CatalogLookup catalogLookup = buildCatalogLookup(defById);

        for (ChargeItem row : eligible) {
            ChargeItemDefinition def = null;
            if (row.getDefinitionId() != null) {
                def = defById.get(row.getDefinitionId());
            }
            CatalogRef catalog = catalogLookup.resolve(def);

            CqsHookChargeBody charge = new CqsHookChargeBody();
            // 业务：院内项目码必须用目录 bus_no，禁止用收费行 CI 流水号
            // （否则同药多行码各异，FEE-DUP 按 HospitalItemCode 分组永远打不中）
            String hospitalCode = firstNonBlank(catalog.busNo);
            if (!StringUtils.hasText(hospitalCode) && row.getDefinitionId() != null) {
                hospitalCode = String.valueOf(row.getDefinitionId());
            }
            if (!StringUtils.hasText(hospitalCode)) {
                hospitalCode = String.valueOf(row.getId());
            }
            charge.setHospitalItemCode(hospitalCode.trim());

            // 业务：国家码优先目录 yb_no（演示限女用 XX01）；缺省再回退院内码
            String national = firstNonBlank(catalog.ybNo, hospitalCode);
            charge.setNationalCode(national.trim());

            String name = firstNonBlank(catalog.name, def == null ? null : def.getChargeName());
            if (StringUtils.hasText(name)) {
                charge.setName(name.trim());
            }
            charge.setAmount(row.getTotalPrice());
            if (row.getOccurrenceTime() != null) {
                charge.setChargedAt(row.getOccurrenceTime().toString());
            }
            list.add(charge);
        }
        return list;
    }

    /**
     * 完诊 Hook 可送的费用态：待收费 / 待结算 / 已结算；排除冲销子行与草稿/退费终态。
     *
     * @param row 收费明细
     * @return 是否纳入
     */
    private static boolean isHookEligibleCharge(ChargeItem row) {
        if (row == null) {
            return false;
        }
        if (row.getParentId() != null) {
            return false;
        }
        String status = row.getStatusEnum();
        if (!StringUtils.hasText(status)) {
            return false;
        }
        String code = status.trim();
        if (ChargeItemStatus.PLANNED.getCode().equals(code)) {
            return true;
        }
        if (ChargeItemStatus.PENDING_SETTLEMENT.getCode().equals(code)) {
            return true;
        }
        if (ChargeItemStatus.SETTLED.getCode().equals(code)) {
            return true;
        }
        return false;
    }

    /**
     * 按定价定义的实例锚点批量解析院内码 / 医保码 / 名称。
     *
     * @param defById 定价定义映射
     * @return 目录查找器
     */
    private CatalogLookup buildCatalogLookup(Map<Long, ChargeItemDefinition> defById) {
        Set<Long> activityIds = new HashSet<>();
        Set<Long> medicationIds = new HashSet<>();
        Set<Long> deviceIds = new HashSet<>();
        for (ChargeItemDefinition def : defById.values()) {
            if (def == null || def.getInstanceId() == null || !StringUtils.hasText(def.getInstanceTable())) {
                continue;
            }
            String table = def.getInstanceTable().trim();
            if (TableNameConstants.WKF_ACTIVITY_DEFINITION.equals(table)) {
                activityIds.add(def.getInstanceId());
            } else if (TableNameConstants.MED_MEDICATION_DEFINITION.equals(table)) {
                medicationIds.add(def.getInstanceId());
            } else if (TableNameConstants.ADM_DEVICE_DEFINITION.equals(table)) {
                deviceIds.add(def.getInstanceId());
            }
        }

        Map<Long, CatalogRef> activityById = new HashMap<>();
        if (!activityIds.isEmpty()) {
            for (ActivityDefinition row : activityDefinitionQueryService.findAllByIds(activityIds)) {
                if (row == null || row.getId() == null) {
                    continue;
                }
                activityById.put(row.getId(), new CatalogRef(row.getBusNo(), row.getYbNo(), row.getName()));
            }
        }
        Map<Long, CatalogRef> medicationById = new HashMap<>();
        if (!medicationIds.isEmpty()) {
            for (MedicationDefinition row : medicationDefinitionQueryService.findAllByIds(medicationIds)) {
                if (row == null || row.getId() == null) {
                    continue;
                }
                medicationById.put(row.getId(), new CatalogRef(row.getBusNo(), row.getYbNo(), row.getName()));
            }
        }
        Map<Long, CatalogRef> deviceById = new HashMap<>();
        if (!deviceIds.isEmpty()) {
            for (DeviceDefinition row : deviceDefinitionQueryService.getAllDeviceDefinitions(deviceIds)) {
                if (row == null || row.getId() == null) {
                    continue;
                }
                deviceById.put(row.getId(), new CatalogRef(row.getBusNo(), row.getYbNo(), row.getName()));
            }
        }
        return new CatalogLookup(activityById, medicationById, deviceById);
    }

    /**
     * 诊断+费用内容指纹（短 hex），写入幂等键末段。
     *
     * @param diagnoses 诊断
     * @param charges   费用
     * @return attempt token
     */
    private static String contentAttemptToken(
            List<CqsHookDiagnosisBody> diagnoses, List<CqsHookChargeBody> charges) {
        StringBuilder sb = new StringBuilder();
        List<CqsHookDiagnosisBody> diagSorted = new ArrayList<>(diagnoses);
        diagSorted.sort(Comparator.comparing(
                d -> d.getSequence() == null ? Integer.MAX_VALUE : d.getSequence()));
        for (CqsHookDiagnosisBody d : diagSorted) {
            sb.append('D');
            sb.append('|').append(nullToEmpty(d.getCode()));
            sb.append('|').append(nullToEmpty(d.getName()));
            sb.append('|').append(d.getSequence() == null ? "" : d.getSequence());
            sb.append(';');
        }
        List<CqsHookChargeBody> chargeSorted = new ArrayList<>(charges);
        chargeSorted.sort(Comparator.comparing(
                c -> nullToEmpty(c.getHospitalItemCode()) + "|" + nullToEmpty(c.getNationalCode())));
        for (CqsHookChargeBody c : chargeSorted) {
            sb.append('C');
            sb.append('|').append(nullToEmpty(c.getHospitalItemCode()));
            sb.append('|').append(nullToEmpty(c.getNationalCode()));
            sb.append('|').append(c.getAmount() == null ? "" : c.getAmount().toPlainString());
            sb.append(';');
        }
        return sha256Hex12(sb.toString());
    }

    /**
     * SHA-256 截断 12 hex，作幂等 attempt。
     *
     * @param raw 原始指纹串
     * @return 12 位 hex
     */
    private static String sha256Hex12(String raw) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(raw.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash).substring(0, 12);
        } catch (NoSuchAlgorithmException ex) {
            // 兜底：算法不可用时用 hashCode 无符号 hex，仍保证内容变化换键
            return Integer.toHexString(raw.hashCode());
        }
    }

    /**
     * 取首个非空白字符串。
     *
     * @param values 候选
     * @return 首个非空白；皆空则 null
     */
    private static String firstNonBlank(String... values) {
        if (values == null) {
            return null;
        }
        for (String value : values) {
            if (StringUtils.hasText(value)) {
                return value.trim();
            }
        }
        return null;
    }

    private static String nullToEmpty(String value) {
        if (value == null) {
            return "";
        }
        return value.trim();
    }

    /**
     * 目录码/名三元组。
     */
    private static final class CatalogRef {
        private final String busNo;
        private final String ybNo;
        private final String name;

        private CatalogRef(String busNo, String ybNo, String name) {
            this.busNo = busNo;
            this.ybNo = ybNo;
            this.name = name;
        }
    }

    /**
     * 按定价实例表解析目录。
     */
    private static final class CatalogLookup {
        private final Map<Long, CatalogRef> activityById;
        private final Map<Long, CatalogRef> medicationById;
        private final Map<Long, CatalogRef> deviceById;

        private CatalogLookup(
                Map<Long, CatalogRef> activityById,
                Map<Long, CatalogRef> medicationById,
                Map<Long, CatalogRef> deviceById) {
            this.activityById = activityById;
            this.medicationById = medicationById;
            this.deviceById = deviceById;
        }

        private CatalogRef resolve(ChargeItemDefinition def) {
            if (def == null || def.getInstanceId() == null || !StringUtils.hasText(def.getInstanceTable())) {
                return new CatalogRef(null, null, def == null ? null : def.getChargeName());
            }
            String table = def.getInstanceTable().trim();
            CatalogRef hit = null;
            if (TableNameConstants.WKF_ACTIVITY_DEFINITION.equals(table)) {
                hit = activityById.get(def.getInstanceId());
            } else if (TableNameConstants.MED_MEDICATION_DEFINITION.equals(table)) {
                hit = medicationById.get(def.getInstanceId());
            } else if (TableNameConstants.ADM_DEVICE_DEFINITION.equals(table)) {
                hit = deviceById.get(def.getInstanceId());
            }
            if (hit != null) {
                return hit;
            }
            return new CatalogRef(null, null, def.getChargeName());
        }
    }
}
