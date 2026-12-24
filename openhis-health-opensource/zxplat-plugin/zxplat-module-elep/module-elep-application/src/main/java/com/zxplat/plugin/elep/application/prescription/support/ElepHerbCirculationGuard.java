/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.elep.application.prescription.support;

import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.infrastructure.multitenancy.TenantUtils;
import com.zxplat.plugin.elep.domain.catalog.repository.ElepNationalCatalogReadRepository;
import com.zxplat.plugin.elep.domain.prescription.command.ElepRxDrugLine;
import com.zxplat.plugin.elep.domain.prescription.command.ElepSaveDraftCommand;
import com.zxplat.plugin.elep.domain.prescription.constants.ElepPrescriptionConstants;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 通辽外配政策：中药饮片不支持电子处方流转，开方/套用时硬拦截。
 * <p>依据《关于进一步规范全市医保药品外配处方管理工作的意见》：饮片凭纸质外配处方销售。</p>
 */
@Component
@RequiredArgsConstructor
public class ElepHerbCirculationGuard {

    private static final String BLOCK_MSG =
            "中药饮片不支持医保电子处方流转，请开具纸质外配处方（加盖外配章）交患者购药";

    private final ElepNationalCatalogReadRepository catalogReadRepository;

    /**
     * 保存草稿前拦截饮片处方类别与药品行。
     *
     * @param command 草稿命令
     */
    public void rejectIfHerbDraft(ElepSaveDraftCommand command) {
        if (command == null) {
            return;
        }
        if (ElepPrescriptionConstants.isHerbRxType(command.getRxTypeCode())) {
            throw new BusinessException("ELEP_HERB_NOT_ALLOWED", BLOCK_MSG);
        }
        rejectIfHerbLines(command.getDrugLines());
    }

    /**
     * 拟 A0001 报文拦截（套用/保存后组装体）。
     *
     * @param body 拟报文
     */
    public void rejectIfHerbBody(JSONObject body) {
        if (body == null || body.isEmpty()) {
            return;
        }
        if (ElepPrescriptionConstants.isHerbRxType(body.getString("rxTypeCode"))) {
            throw new BusinessException("ELEP_HERB_NOT_ALLOWED", BLOCK_MSG);
        }
        JSONArray drugLines = body.getJSONArray("rxdrugdetail");
        if (drugLines == null || drugLines.isEmpty()) {
            return;
        }
        Long tenantId = TenantUtils.getCurrentTenantId();
        for (int i = 0; i < drugLines.size(); i++) {
            JSONObject line = drugLines.getJSONObject(i);
            if (line == null) {
                continue;
            }
            rejectOneLine(
                    i + 1,
                    line.getString("medListCodg"),
                    line.getString("rxItemTypeCode"),
                    line.getString("tcmdrugTypeCode"),
                    line.getString("drugGenname"),
                    line.getString("drugProdname"),
                    line.getString("drugDosform"),
                    tenantId);
        }
    }

    private void rejectIfHerbLines(List<ElepRxDrugLine> drugLines) {
        if (drugLines == null || drugLines.isEmpty()) {
            return;
        }
        Long tenantId = TenantUtils.getCurrentTenantId();
        for (int i = 0; i < drugLines.size(); i++) {
            ElepRxDrugLine line = drugLines.get(i);
            if (line == null) {
                continue;
            }
            rejectOneLine(
                    i + 1,
                    line.getMedListCodg(),
                    line.getRxItemTypeCode(),
                    null,
                    line.getDrugGenname(),
                    line.getDrugName(),
                    line.getDrugDosform(),
                    tenantId);
        }
    }

    private void rejectOneLine(
            int displayNo,
            String medListCodg,
            String rxItemTypeCode,
            String tcmdrugTypeCode,
            String drugGenname,
            String drugName,
            String drugDosform,
            Long tenantId) {
        if (ElepPrescriptionConstants.looksLikeHerbDrug(
                rxItemTypeCode, tcmdrugTypeCode, drugGenname, drugName, drugDosform)) {
            throw new BusinessException(
                    "ELEP_HERB_NOT_ALLOWED",
                    "第" + displayNo + "行：" + BLOCK_MSG);
        }
        if (medListCodg == null || medListCodg.isBlank() || tenantId == null) {
            return;
        }
        if (catalogReadRepository.existsHerbDrugByCode(tenantId, medListCodg.trim())) {
            throw new BusinessException(
                    "ELEP_HERB_NOT_ALLOWED",
                    "第" + displayNo + "行药品为中药饮片目录（102）：" + BLOCK_MSG);
        }
    }
}
