/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.elep.application.uploadlog.mapper;

import static com.zxplat.framework.core.application.util.StringUtils.isEmpty;

import com.zxplat.plugin.elep.application.uploadlog.response.ElepUploadLogDetailResult;
import com.zxplat.plugin.elep.application.uploadlog.response.ElepUploadLogRowResult;
import com.zxplat.plugin.elep.domain.prescription.entity.YbElepPrescription;
import com.zxplat.plugin.elep.domain.prescription.entity.YbElepUploadLog;

/** 电子处方出站日志实体 ↔ UI 结果。 */
public final class ElepUploadLogAppMapper {

    public static final int PREVIEW_MAX_CHARS = 200;

    private ElepUploadLogAppMapper() {
    }

    public static ElepUploadLogRowResult toRow(
            YbElepUploadLog row, YbElepPrescription prescription) {
        if (row == null) {
            return null;
        }
        ElepUploadLogRowResult result = new ElepUploadLogRowResult()
                .setId(row.getId())
                .setCreatedAt(row.getCreatedAt())
                .setPrescriptionId(row.getPrescriptionId())
                .setOpCode(row.getOpCode())
                .setSuccess(row.getSuccess())
                .setErrorMessage(row.getErrorMessage())
                .setRequestPreview(preview(row.getRequestJson()))
                .setResponsePreview(preview(row.getResponseJson()));
        if (prescription != null) {
            result.setHospRxno(prescription.getHospRxno())
                    .setHiRxno(prescription.getHiRxno())
                    .setPrscDrName(prescription.getPrscDrName());
        }
        return result;
    }

    public static ElepUploadLogDetailResult toDetail(
            YbElepUploadLog row, YbElepPrescription prescription) {
        if (row == null) {
            return null;
        }
        ElepUploadLogDetailResult result = new ElepUploadLogDetailResult()
                .setId(row.getId())
                .setCreatedAt(row.getCreatedAt())
                .setPrescriptionId(row.getPrescriptionId())
                .setOpCode(row.getOpCode())
                .setSuccess(row.getSuccess())
                .setErrorMessage(row.getErrorMessage())
                .setRequestJson(row.getRequestJson())
                .setResponseJson(row.getResponseJson());
        if (prescription != null) {
            result.setHospRxno(prescription.getHospRxno())
                    .setHiRxno(prescription.getHiRxno())
                    .setPrscDrName(prescription.getPrscDrName());
        }
        return result;
    }

    public static String preview(String raw) {
        if (isEmpty(raw)) {
            return null;
        }
        String text = raw.trim();
        if (text.length() <= PREVIEW_MAX_CHARS) {
            return text;
        }
        return text.substring(0, PREVIEW_MAX_CHARS) + "…";
    }
}
