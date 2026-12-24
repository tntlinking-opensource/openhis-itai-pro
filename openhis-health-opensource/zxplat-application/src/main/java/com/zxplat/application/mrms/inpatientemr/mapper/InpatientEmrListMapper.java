/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.mrms.inpatientemr.mapper;

import com.zxplat.application.mrms.inpatientemr.dto.InpatientEmrListItemDto;
import com.zxplat.domain.administration.encounter.queries.model.InpatientEncounterContextQueryModel;
import com.zxplat.domain.administration.patient.entity.Patient;
import com.zxplat.domain.mrms.caserecord.entity.CaseRecord;
import com.zxplat.domain.share.constants.MrmsConstants;
import com.zxplat.domain.share.enums.CaseRecordStatus;
import com.zxplat.domain.share.enums.EncounterStatus;
import org.springframework.stereotype.Component;

import static com.zxplat.framework.core.application.util.StringUtils.trimToNull;

/**
 * 住院病例查询列表行映射。
 *
 * <p>就诊上下文为主数据源；主档可空并 left join 回填病案号/状态/上传态。
 * 「入院诊断」「出院诊断」各取病案首页主诊，禁止两侧互抄凑列。</p>
 */
@Component
public class InpatientEmrListMapper {

    /**
     * 住院就诊上下文 + 可选主档 + 患者证件 → 列表行 DTO。
     *
     * <p>入院={@code admissionMainDiagName}（{@code admission_main}），
     * 出院={@code dischargeMainDiagName}（{@code discharge_main}）；
     * 调用方经 {@code CaseRecordQueryService#mapHomepageAdmissionDischargeDiagnosisByEncounterIds} 批量解析。</p>
     *
     * @param context               住院就诊上下文
     * @param caseRecord            已建档主档；未建档时 null
     * @param patient               患者实体（取证件号）；可 null
     * @param admissionMainDiagName 入院主诊断名称；无首页入院主诊时可为 null
     * @param dischargeMainDiagName 出院主诊断名称；无首页出院主诊时可为 null
     * @return 列表行 DTO
     */
    public InpatientEmrListItemDto fromInpatientContext(
            InpatientEncounterContextQueryModel context,
            CaseRecord caseRecord,
            Patient patient,
            String admissionMainDiagName,
            String dischargeMainDiagName) {
        InpatientEmrListItemDto dto = new InpatientEmrListItemDto();
        dto.setEncounterId(context.getEncounterId());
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
            dto.setMedcasno(caseRecord.getMedcasno());
            dto.setStatusCode(caseRecord.getStatusCode());
            dto.setChsUploadStatusCode(caseRecord.getChsUploadStatusCode());
            dto.setSettleUploadStatusCode(caseRecord.getSettleUploadStatusCode());
            // 4402 态不落主档；本列表暂不批量回填 upload_log
            dto.setOrderUploadStatusCode(null);
            String recordCertno = trimToNull(caseRecord.getCertno());
            if (recordCertno != null) {
                dto.setCertno(recordCertno);
            }
            // 主档冗余出院科室有值时补全（就诊上下文无出院科室名）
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
