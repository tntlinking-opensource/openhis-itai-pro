/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.mrms.caserecord.homepage.mapper;

import com.zxplat.application.mrms.caserecord.homepage.dto.CaseRecordListItemDto;
import com.zxplat.domain.administration.encounter.queries.model.InpatientEncounterContextQueryModel;
import com.zxplat.domain.administration.patient.entity.Patient;
import com.zxplat.domain.mrms.caserecord.entity.CaseRecord;
import com.zxplat.domain.mrms.caserecord.queries.model.CaseRecordListItemQueryModel;
import com.zxplat.domain.share.constants.MrmsConstants;
import com.zxplat.domain.share.enums.CaseRecordStatus;
import com.zxplat.domain.share.enums.EncounterStatus;
import com.zxplat.domain.share.utils.EnumUtil;
import org.springframework.stereotype.Component;

import static com.zxplat.framework.core.application.util.StringUtils.trimToNull;

/**
 * 病案列表行 DTO 映射（list IF {@code mapper}）。
 *
 * <p>支持住院就诊上下文（主数据源）、{@link CaseRecordListItemQueryModel} 与 {@link CaseRecord} 实体入参。</p>
 */
@Component
public class CaseRecordListMapper {

    /**
     * 列表 QueryModel 转 DTO（历史病案主档分页路径）。
     *
     * @param row 列表 QueryModel
     * @return 列表行 DTO
     */
    public CaseRecordListItemDto toListItem(CaseRecordListItemQueryModel row) {
        CaseRecordListItemDto dto = new CaseRecordListItemDto();
        dto.setCaseRecordId(row.getId());
        dto.setEncounterId(row.getEncounterId());
        // 主档冗余患者主键：上传筛选走主档分页时前端「更多」依赖此字段
        dto.setPatientId(row.getPatientId());
        dto.setMedcasno(row.getMedcasno());
        dto.setPsnName(row.getPsnName());
        dto.setIptNo(row.getIptNo());
        dto.setGendCode(row.getGendCode());
        dto.setCertno(row.getCertno());
        dto.setAdmTime(row.getAdmTime());
        dto.setDscgTime(row.getDscgTime());
        dto.setAdmCatyName(row.getAdmCatyName());
        dto.setDscgCatyName(row.getDscgCatyName());
        dto.setChfdrName(row.getChfdrName());
        dto.setMainDiagName(row.getMainDiagName());
        dto.setStatusCode(row.getStatusCode());
        dto.setChsUploadStatusCode(row.getChsUploadStatusCode());
        // 主档分页无就诊 status_enum：结算态留空，前端按未结算展示
        dto.setSettledCode(null);
        dto.setSettleUploadStatusCode(row.getSettleUploadStatusCode());
        // 4402 态由列表 AppService 按 upload_log(infno) 批量回填，此处不读主档列
        dto.setOrderUploadStatusCode(null);
        CaseRecordStatus status = EnumUtil.fromCode(CaseRecordStatus.class, row.getStatusCode());
        // 状态码可解析时填充展示名
        if (status != null) {
            dto.setStatusLabel(status.getDisplay());
        }
        return dto;
    }

    /**
     * 主档实体转列表行 DTO。
     *
     * @param record 病案主档
     * @return 列表行 DTO
     */
    public CaseRecordListItemDto toListItem(CaseRecord record) {
        CaseRecordListItemDto dto = new CaseRecordListItemDto();
        dto.setCaseRecordId(record.getId());
        dto.setEncounterId(record.getEncounterId());
        dto.setPatientId(record.getPatientId());
        dto.setMedcasno(record.getMedcasno());
        dto.setPsnName(record.getPsnName());
        dto.setIptNo(record.getIptNo());
        dto.setGendCode(record.getGendCode());
        dto.setCertno(record.getCertno());
        dto.setAdmTime(record.getAdmTime());
        dto.setDscgTime(record.getDscgTime());
        dto.setAdmCatyName(record.getAdmCatyName());
        dto.setDscgCatyName(record.getDscgCatyName());
        dto.setChfdrName(record.getChfdrName());
        dto.setMainDiagName(record.getMainDiagName());
        dto.setStatusCode(record.getStatusCode());
        dto.setChsUploadStatusCode(record.getChsUploadStatusCode());
        // 无就诊上下文时无法判定结算态
        dto.setSettledCode(null);
        dto.setSettleUploadStatusCode(record.getSettleUploadStatusCode());
        // 4402 态由列表 AppService 按 upload_log(infno) 批量回填
        dto.setOrderUploadStatusCode(null);
        CaseRecordStatus status = record.getStatusEnum();
        // 状态码可解析时填充展示名
        if (status != null) {
            dto.setStatusLabel(status.getDisplay());
        }
        return dto;
    }

    /**
     * 住院就诊上下文 + 可选主档 + 患者证件 → 列表行 DTO（首页工作台主路径）。
     *
     * <p>「入院诊断」「出院诊断」各取首页主诊，与入出院明细报表同口径：
     * 入院={@code admissionMainDiagName}（{@code admission_main}），
     * 出院={@code dischargeMainDiagName}（{@code discharge_main}）；
     * 调用方经 {@code CaseRecordQueryService#mapHomepageAdmissionDischargeDiagnosisByEncounterIds} 解析；
     * <strong>禁止</strong>两侧互抄凑列。</p>
     *
     * @param context               住院就诊上下文
     * @param caseRecord            已建档主档；未建档时 null
     * @param patient               患者实体（取证件号）；可 null
     * @param admissionMainDiagName 入院主诊断名称；无首页入院主诊时可为 null
     * @param dischargeMainDiagName 出院主诊断名称；无首页出院主诊时可为 null
     * @return 列表行 DTO
     */
    public CaseRecordListItemDto fromInpatientContext(
            InpatientEncounterContextQueryModel context,
            CaseRecord caseRecord,
            Patient patient,
            String admissionMainDiagName,
            String dischargeMainDiagName) {
        return this.assembleFromInpatientContext(
                context, caseRecord, patient, admissionMainDiagName, dischargeMainDiagName);
    }

    /**
     * 组装住院就诊列表行：就诊侧字段必填，主档侧可空并 left join 回填。
     *
     * @param context               住院就诊上下文
     * @param caseRecord            可选主档
     * @param patient               可选患者（证件号）
     * @param admissionMainDiagName 入院主诊断名称（首页真源；可空）
     * @param dischargeMainDiagName 出院主诊断名称（首页真源；可空）
     * @return 列表行 DTO
     */
    private CaseRecordListItemDto assembleFromInpatientContext(
            InpatientEncounterContextQueryModel context,
            CaseRecord caseRecord,
            Patient patient,
            String admissionMainDiagName,
            String dischargeMainDiagName) {
        CaseRecordListItemDto dto = new CaseRecordListItemDto();
        dto.setEncounterId(context.getEncounterId());
        // 患者主键：优先就诊上下文；空时回落主档（避免「更多」临床入口缺 patientId）
        dto.setPatientId(context.getPatientId());
        dto.setPsnName(context.getPatientName());
        dto.setIptNo(context.getEncounterBusNo());
        dto.setGendCode(context.getGenderEnum());
        // 临床侧栏抬头：年龄/床位/病区（出院无活动床时上下文已回填末次已完成位置）
        dto.setAgeText(context.getAgeText());
        dto.setBedName(context.getBedName());
        dto.setWardName(context.getWardName());
        // 病区主键：体温单/护理记录门禁「管辖病区含患者病区可写」
        dto.setWardId(context.getWardId());
        dto.setAdmTime(context.getStartTime());
        dto.setDscgTime(context.getEndTime());
        dto.setAdmCatyName(context.getOrganizationName());
        // 入院科室主键：病历/医嘱「本科室可写」；体温单/护理记录可改走 wardId
        dto.setOrganizationId(context.getOrganizationId());
        dto.setChfdrName(context.getAttendingDoctorName());
        // 入院诊断列：仅写入院主诊名；空则前端「—」，禁止出院诊断互抄
        dto.setAdmissionDiagName(trimToNull(admissionMainDiagName));
        // 出院诊断列：仅写出院主诊名；空则前端「—」，禁止入院诊断互抄
        dto.setMainDiagName(trimToNull(dischargeMainDiagName));
        // 证件号：默认取患者档案；主档已有 certno 时优先主档冗余
        if (patient != null) {
            dto.setCertno(patient.getIdCard());
        }
        // 已建档：回填病案号/状态/上传态，证件号优先主档
        if (caseRecord != null) {
            dto.setCaseRecordId(caseRecord.getId());
            // 就诊上下文缺 patientId 时用主档兜底（列表「更多」病历/费用等依赖）
            if (dto.getPatientId() == null && caseRecord.getPatientId() != null) {
                dto.setPatientId(caseRecord.getPatientId());
            }
            dto.setMedcasno(caseRecord.getMedcasno());
            dto.setStatusCode(caseRecord.getStatusCode());
            dto.setChsUploadStatusCode(caseRecord.getChsUploadStatusCode());
            dto.setSettleUploadStatusCode(caseRecord.getSettleUploadStatusCode());
            // 4402 态由列表 AppService 按 upload_log(infno) 批量回填
            dto.setOrderUploadStatusCode(null);
            String recordCertno = trimToNull(caseRecord.getCertno());
            if (recordCertno != null) {
                dto.setCertno(recordCertno);
            }
            // 主档冗余科室/出院科室有值时补全（就诊上下文无出院科室名）
            if (caseRecord.getDscgCatyName() != null) {
                dto.setDscgCatyName(caseRecord.getDscgCatyName());
            }
            // 首页投影缺出院主诊时，回落主档冗余 main_diag_name（同为 discharge_main 摘要）
            if (dto.getMainDiagName() == null) {
                dto.setMainDiagName(trimToNull(caseRecord.getMainDiagName()));
            }
            CaseRecordStatus status = caseRecord.getStatusEnum();
            // 状态枚举可解析时写展示名，避免前端只见 code
            if (status != null) {
                dto.setStatusLabel(status.getDisplay());
            }
        } else {
            // 未建档：状态占位 none，上传态留空
            dto.setStatusCode(MrmsConstants.LIST_STATUS_CODE_NONE);
            dto.setChsUploadStatusCode(null);
            dto.setSettleUploadStatusCode(null);
        }
        // 结算态：对齐护士站/医生站（COMPLETED=已结算，DISCHARGED=已离院亦已结过）
        dto.setSettledCode(this.resolveSettledCode(context.getStatusEnum()));
        // 未建档：医嘱上传态留空
        if (caseRecord == null) {
            dto.setOrderUploadStatusCode(null);
        }
        return dto;
    }

    /**
     * 就诊 status_enum → 列表 settledCode（1=已结算，0=未结算）。
     *
     * @param statusEnum 就诊状态 code；可空
     * @return {@code "1"} / {@code "0"}
     */
    private String resolveSettledCode(String statusEnum) {
        String code = trimToNull(statusEnum);
        // 无状态码按未结算，避免空值被当成已结
        if (code == null) {
            return MrmsConstants.LIST_FLAG_NO;
        }
        // 已结算待清床
        if (EncounterStatus.COMPLETED.getCode().equals(code)) {
            return MrmsConstants.LIST_FLAG_YES;
        }
        // 清床离院：结算完成后的终态，仍视为已结算
        if (EncounterStatus.DISCHARGED.getCode().equals(code)) {
            return MrmsConstants.LIST_FLAG_YES;
        }
        return MrmsConstants.LIST_FLAG_NO;
    }
}

