/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.shared.inpatient;

import com.zxplat.domain.administration.encounter.queries.model.EncounterDiagnosisQueryModel;
import com.zxplat.domain.administration.encounter.service.EncounterQueryService;
import com.zxplat.domain.share.constants.ErrorCodeConstants;
import com.zxplat.domain.share.enums.IptPatientDiseaseDiagType;
import com.zxplat.domain.share.utils.EnumUtil;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.application.util.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 住院入院主诊保留门禁：删除诊断后就诊仍须保留「入院类型 + 主诊标记」行（BR-IP-DOD-013）。
 *
 * <p>允许：先新增/切主诊到其他入院诊断，再删旧主诊；或全量保存批次内用新入院主诊替换旧行。
 * 禁止：就诊仅剩一条入院主诊时仍删除（含中医病证组整组删除）。</p>
 */
@Component
@RequiredArgsConstructor
public class AdmissionPrimaryDiagnosisRetentionGate {

    /** 删光入院主诊时的用户提示（EX-IP-DOD-111）。 */
    public static final String MSG_CANNOT_DELETE_SOLE_ADMISSION_PRIMARY =
        "不能删除唯一的入院主诊断，请先新增其他入院诊断并设为主诊后再删除";

    /** 就诊诊断读侧。 */
    private final EncounterQueryService encounterQueryService;

    /**
     * 断言删除指定就诊诊断行后，就诊仍保留入院主诊。
     *
     * @param encounterId            就诊主键
     * @param removingDiagnosisIds   本次将软删的就诊诊断行主键集合
     * @throws BusinessException 删除会清掉当前唯一入院主诊时（EX-IP-DOD-111）
     */
    public void assertDeleteKeepsAdmissionPrimary(Long encounterId, Collection<Long> removingDiagnosisIds) {
        // Gate：无就诊或无可删主键时不拦（由调用方其它门禁处理）
        if (encounterId == null || removingDiagnosisIds == null || removingDiagnosisIds.isEmpty()) {
            return;
        }
        Set<Long> removing = new HashSet<>();
        for (Long id : removingDiagnosisIds) {
            // Branch：忽略空主键，避免误拦
            if (id != null) {
                removing.add(id);
            }
        }
        // Gate：过滤后无可删行则不拦
        if (removing.isEmpty()) {
            return;
        }
        List<EncounterDiagnosisQueryModel> rows = encounterQueryService.listEncounterDiagnoses(encounterId);
        // Gate：当前无有效诊断行，删除幂等路径不拦
        if (rows == null || rows.isEmpty()) {
            return;
        }
        boolean hadAdmissionPrimary = false;
        boolean remainsAdmissionPrimary = false;
        for (EncounterDiagnosisQueryModel row : rows) {
            // Branch：空行跳过
            if (row == null || row.getDiagnosisId() == null) {
                continue;
            }
            boolean admissionPrimary = this.isAdmissionPrimaryRow(row);
            // Branch：删前已有入院主诊
            if (admissionPrimary) {
                hadAdmissionPrimary = true;
            }
            // Branch：本批将删的行不计入保留集
            if (removing.contains(row.getDiagnosisId())) {
                continue;
            }
            // Branch：保留行里仍有入院主诊则通过
            if (admissionPrimary) {
                remainsAdmissionPrimary = true;
            }
        }
        // Gate：本来就没有入院主诊时不因本门禁拒绝（历史脏数据清理留给保存补齐）
        if (!hadAdmissionPrimary) {
            return;
        }
        // Gate：删后不再有入院主诊 → 拒绝（禁止删光唯一入院主诊）
        if (!remainsAdmissionPrimary) {
            throw new BusinessException(
                ErrorCodeConstants.CONDITION_INVALID_ARGUMENT,
                MSG_CANNOT_DELETE_SOLE_ADMISSION_PRIMARY);
        }
    }

    /**
     * 判定是否为入院主诊行（入院诊断/入院初步诊断 + 主诊标记）。
     *
     * @param row 就诊诊断读模型
     * @return 入院主诊为 true
     */
    private boolean isAdmissionPrimaryRow(EncounterDiagnosisQueryModel row) {
        // Gate：无主诊标记不算入院主诊
        if (!Boolean.TRUE.equals(row.getPrimaryFlag())) {
            return false;
        }
        String typeCode = StringUtils.trimToNull(row.getDiagTypeCode());
        // Gate：空类型不算入院主诊（与保存/2403 口径一致）
        if (typeCode == null) {
            return false;
        }
        IptPatientDiseaseDiagType type = EnumUtil.fromCode(IptPatientDiseaseDiagType.class, typeCode);
        // Branch：仅入院与入院初步
        if (type == null) {
            return false;
        }
        return type == IptPatientDiseaseDiagType.ADMISSION
            || type == IptPatientDiseaseDiagType.ADMISSION_PRELIMINARY;
    }
}
