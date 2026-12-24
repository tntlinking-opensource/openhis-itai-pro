/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.shared.inpatient;

import com.zxplat.framework.core.application.exception.BusinessException;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 入院诊断提交行结构校验（登记直登、门诊住院申请共用）。
 *
 * <p>西医：单条主诊断；中医：允许仅疾病、仅证候或两者各一条，且须恰好一条 {@code primaryFlag=true}。</p>
 */
@Component
public class AdmissionDiagnosisSubmitGate {

    /**
     * 校验入院诊断列表结构。
     *
     * @param rows 提交行
     * @param emptyMessage 列表为空时的业务提示
     * @param invalidArgumentCode 参数非法错误码
     * @throws BusinessException 结构不合法时
     */
    public void validateAdmissionDiagnosisRows(
        List<AdmissionDiagnosisRowView> rows,
        String emptyMessage,
        String invalidArgumentCode) {
        if (rows == null || rows.isEmpty()) {
            throw new BusinessException(invalidArgumentCode, emptyMessage);
        }
        boolean hasPrimary = false;
        int tcmRowCount = 0;
        for (AdmissionDiagnosisRowView row : rows) {
            if (row == null) {
                throw new BusinessException(invalidArgumentCode, "入院诊断行不能为空");
            }
            if (row.getPrimaryFlag() == null) {
                throw new BusinessException(invalidArgumentCode, "是否主诊断不能为空");
            }
            if (Boolean.TRUE.equals(row.getPrimaryFlag())) {
                hasPrimary = true;
            }
            if (row.getEncounterDiagnosisId() == null
                && row.getConditionDefinitionId() == null) {
                throw new BusinessException(invalidArgumentCode, "入院诊断须指定诊断目录");
            }
            if (Boolean.TRUE.equals(row.getTcmFlag())) {
                tcmRowCount++;
            }
        }
        if (!hasPrimary) {
            throw new BusinessException(invalidArgumentCode, "入院诊断须至少一条主诊断");
        }
        if (tcmRowCount == 0) {
            // 西医：仅允许单条主诊断
            if (rows.size() != 1) {
                throw new BusinessException(invalidArgumentCode, "西医入院诊断仅允许一条主诊断");
            }
            return;
        }
        // 中医：不再强制一病一症；最多疾病、证候各一条，且不可与西医混提
        if (tcmRowCount != rows.size()) {
            throw new BusinessException(invalidArgumentCode, "入院诊断中西医不可混提");
        }
        if (tcmRowCount > 2) {
            throw new BusinessException(invalidArgumentCode, "中医入院诊断最多疾病、证候各一条");
        }
        int primaryTcmCount = 0;
        for (AdmissionDiagnosisRowView row : rows) {
            if (Boolean.TRUE.equals(row.getTcmFlag()) && Boolean.TRUE.equals(row.getPrimaryFlag())) {
                primaryTcmCount++;
            }
        }
        if (primaryTcmCount != 1) {
            throw new BusinessException(invalidArgumentCode, "中医入院诊断须且仅一条主诊断");
        }
    }

    /**
     * 入院诊断校验视图（登记/住院申请 DTO 均可适配）。
     */
    public interface AdmissionDiagnosisRowView {

        /** 已有就诊诊断行主键。 */
        Long getEncounterDiagnosisId();

        /** 诊断目录主键。 */
        Long getConditionDefinitionId();

        /** 是否主诊断。 */
        Boolean getPrimaryFlag();

        /** 是否中医诊断。 */
        Boolean getTcmFlag();

        /** 中医病证组号。 */
        String getTcmSyndromeGroup();
    }
}
