/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.mrms.upload.medcas.support;

import com.zxplat.domain.infrastructure.integration.insurance.medcas.dto.MedcasOrderPayload;
import com.zxplat.domain.infrastructure.integration.insurance.medcas.dto.MedcasOrderRow;
import com.zxplat.domain.share.constants.MrmsErrorCodes;
import com.zxplat.framework.core.application.exception.BusinessException;

import java.util.ArrayList;
import java.util.List;

import static com.zxplat.framework.core.application.util.StringUtils.trimToNull;

/**
 * 4402 组装结果业务校验（上传前）。
 */
public final class Upload4402Validator {

    /**
     * 禁止实例化：仅静态校验方法。
     */
    private Upload4402Validator() {
    }

    /**
     * 校验 4402 载荷可上传性。
     *
     * @param input 4402 载荷
     * @param insurancePatient 是否医保患者（决定 mdtrt_id/psn_no 必填）
     */
    public static void validate(MedcasOrderPayload input, boolean insurancePatient) {
        List<String> errors = new ArrayList<>();
        if (input == null || input.getData() == null || input.getData().isEmpty()) {
            throw new BusinessException(MrmsErrorCodes.UPLOAD_ASSEMBLE_VALIDATION, "4402 医嘱行不能为空");
        }
        for (MedcasOrderRow row : input.getData()) {
            if (row == null) {
                errors.add("存在空医嘱行");
                break;
            }
            if (trimToNull(row.getMedcasDrordDetlId()) == null) {
                errors.add("医嘱行缺 medcas_drord_detl_id");
                break;
            }
            if (trimToNull(row.getMdtrtSn()) == null) {
                errors.add("医嘱行缺 mdtrt_sn");
                break;
            }
            if (trimToNull(row.getValiFlag()) == null) {
                errors.add("医嘱行缺 vali_flag");
                break;
            }
            // 医保患者：每行须带就诊与人码
            if (insurancePatient) {
                if (trimToNull(row.getMdtrtId()) == null) {
                    errors.add("医嘱行缺 mdtrt_id");
                    break;
                }
                if (trimToNull(row.getPsnNo()) == null) {
                    errors.add("医嘱行缺 psn_no");
                    break;
                }
            }
        }
        if (!errors.isEmpty()) {
            throw new BusinessException(
                    MrmsErrorCodes.UPLOAD_ASSEMBLE_VALIDATION,
                    String.join("；", errors));
        }
    }
}