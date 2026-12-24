/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.outpatient.pharmacy.prescriptionreview.support;

import com.zxplat.domain.medication.medicationrequest.query.OutpatientSignedPrescriptionDrugLinePageQuery;
import com.zxplat.domain.medication.medicationrequest.queries.model.MedicationRequestListQueryModel;
import com.zxplat.domain.medication.medicationrequest.service.MedicationRequestQueryService;
import com.zxplat.domain.share.constants.OutpatientPharmacyPrescriptionReviewConstants;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.application.util.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 门诊处方点评可评 Gate（只读药嘱；不写发放 / 不校验发药态）。
 *
 * <p>判定口径：处方号 → 门诊已签发药品申请行至少一行即存在可评方；
 * <strong>与收费状态、发药状态无关</strong>（待收费 / 待配药 / 已发药等均可评）。</p>
 */
@Component
@RequiredArgsConstructor
public class OutpatientPharmacyPrescriptionReviewDispenseGate {

    /** 已签发门诊药品行读侧。 */
    private final MedicationRequestQueryService medicationRequestQueryService;

    /**
     * Pre：断言入参处方均为门诊已签发可评方；任一方无药品行则抛 EX-PRV-201。
     *
     * <p>不读发放表、不要求 {@code DispenseStatus=COMPLETED}；与收费态无关。</p>
     *
     * @param prescriptionNos 处方号列表
     * @throws BusinessException EX-PRV-201 处方不存在；EX-PRV-200 号为空
     */
    public void assertReviewableOutpatientPrescriptions(List<String> prescriptionNos) {
        // 空列表无法判定是否存在可评方
        if (prescriptionNos == null || prescriptionNos.isEmpty()) {
            throw new BusinessException(
                OutpatientPharmacyPrescriptionReviewConstants.EX_PRV_200,
                "请检查点评入参");
        }
        for (String prescriptionNo : prescriptionNos) {
            // 空白号无法定位处方
            if (StringUtils.isBlank(prescriptionNo)) {
                throw new BusinessException(
                    OutpatientPharmacyPrescriptionReviewConstants.EX_PRV_200,
                    "请检查点评入参");
            }
            // 方内无已签发药品行 → 拒绝点评（与发药完成与否无关）
            if (!this.hasSignedMedicationRequestLines(prescriptionNo.trim())) {
                throw new BusinessException(
                    OutpatientPharmacyPrescriptionReviewConstants.EX_PRV_201,
                    "未找到可点评的门诊处方");
            }
        }
    }

    /**
     * 判定处方号下是否存在至少一行门诊已签发药品申请。
     *
     * @param prescriptionNo 已 trim 的处方号
     * @return true=存在可评药品行
     */
    private boolean hasSignedMedicationRequestLines(String prescriptionNo) {
        Page<MedicationRequestListQueryModel> page = this.pageSignedLinesByPrescriptionNo(prescriptionNo);
        for (MedicationRequestListQueryModel line : page.getContent()) {
            // 空行或无主键：跳过，不计入可评
            if (line == null || line.getId() == null) {
                continue;
            }
            return true;
        }
        return false;
    }

    /**
     * 按处方号精确匹配分页拉取门诊已签发药品行。
     *
     * <p>{@code OutpatientSignedPrescriptionDrugLinePageQuery} 无 outpatientAmbOnly 字段；
     * 本 Gate 仅设 prescriptionNo + 页窗，依赖领域方法已签发门诊口径。</p>
     *
     * @param prescriptionNo 已 trim 的处方号
     * @return 药品行分页
     */
    private Page<MedicationRequestListQueryModel> pageSignedLinesByPrescriptionNo(String prescriptionNo) {
        OutpatientSignedPrescriptionDrugLinePageQuery query = new OutpatientSignedPrescriptionDrugLinePageQuery();
        query.setPrescriptionNo(prescriptionNo);
        query.setPageNo(1);
        query.setPageSize(OutpatientPharmacyPrescriptionReviewConstants.GATE_PRESCRIPTION_LINE_PAGE_SIZE);
        return this.medicationRequestQueryService.pageOutpatientSignedPrescriptionDrugLines(query);
    }
}
