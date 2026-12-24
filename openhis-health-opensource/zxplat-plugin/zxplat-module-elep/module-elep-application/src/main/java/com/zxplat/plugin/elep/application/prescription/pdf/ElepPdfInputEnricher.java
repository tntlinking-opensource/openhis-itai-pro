/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.elep.application.prescription.pdf;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.zxplat.plugin.elep.domain.config.ElepContractConfig;
import com.zxplat.plugin.elep.domain.prescription.entity.YbElepPrescription;
import com.zxplat.plugin.elep.domain.prescription.entity.YbElepPrescriptionSnapshot;
import com.zxplat.plugin.elep.domain.prescription.result.ElepPdfInput;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * 前端常只传部分字段；从处方主表 + A0001 快照补齐处方签绘制数据。
 */
public final class ElepPdfInputEnricher {

    private ElepPdfInputEnricher() {
    }

    public static ElepPdfInput enrich(
            ElepPdfInput input,
            YbElepPrescription prescription,
            YbElepPrescriptionSnapshot snapshot,
            ElepContractConfig config) {
        ElepPdfInput dto = input == null ? new ElepPdfInput() : input;
        JSONObject body = parseUploadBody(snapshot);

        if (isBlank(dto.getOrgName()) && config != null) {
            dto.setOrgName(trim(config.getFixmedinsName()));
        }
        if (isBlank(dto.getFixmedinsCode()) && config != null) {
            dto.setFixmedinsCode(trim(config.getFixmedinsCode()));
        }
        if (isBlank(dto.getRxTraceCode()) && prescription != null) {
            dto.setRxTraceCode(trim(prescription.getRxTraceCode()));
        }
        if (isBlank(dto.getPrescriptionNo()) && prescription != null) {
            dto.setPrescriptionNo(firstNonBlank(prescription.getHospRxno(), prescription.getPrescriptionNo()));
        }
        if (isBlank(dto.getRxTypeCode()) && prescription != null) {
            dto.setRxTypeCode(trim(prescription.getRxTypeCode()));
        }
        if (isBlank(dto.getDiagName()) && prescription != null) {
            dto.setDiagName(trim(prescription.getMainDiagName()));
        }
        if (isBlank(dto.getPrscDrName()) && prescription != null) {
            dto.setPrscDrName(trim(prescription.getPrscDrName()));
        }
        if (isBlank(dto.getPharName()) && prescription != null) {
            dto.setPharName(trim(prescription.getPharName()));
        }
        if (isBlank(dto.getPharCode()) && prescription != null) {
            dto.setPharCode(trim(prescription.getPharCode()));
        }
        if (isBlank(dto.getLocationName()) && prescription != null) {
            dto.setLocationName(trim(prescription.getPrscDeptName()));
        }
        if (dto.getValiDays() == null && prescription != null && !isBlank(prescription.getValiDays())) {
            try {
                dto.setValiDays(new BigDecimal(prescription.getValiDays().trim()));
            } catch (NumberFormatException ignored) {
                // keep null
            }
        }
        if (dto.getPrscTime() == null && prescription != null && prescription.getPrscTime() != null) {
            dto.setPrscTime(Date.from(prescription.getPrscTime()));
        }
        if (isBlank(dto.getHiFeesetlType())) {
            dto.setHiFeesetlType("医保");
        }

        fillFromMdtrt(dto, body == null ? null : body.getJSONObject("mdtrtinfo"));
        fillDiagFromDise(dto, body == null ? null : body.get("diseinfo"));
        if (dto.getMedDetailList() == null || dto.getMedDetailList().isEmpty()) {
            dto.setMedDetailList(toMedDetails(body == null ? null : body.get("rxdrugdetail")));
        }
        if (isBlank(dto.getReason()) && isChronic(prescription, body)) {
            dto.setReason("慢性病");
        }
        return dto;
    }

    private static void fillFromMdtrt(ElepPdfInput dto, JSONObject mdtrt) {
        if (mdtrt == null) {
            return;
        }
        if (isBlank(dto.getIptOtpNo())) {
            dto.setIptOtpNo(trim(mdtrt.getString("iptOtpNo")));
        }
        if (isBlank(dto.getPatnName())) {
            dto.setPatnName(trim(mdtrt.getString("patnName")));
        }
        if (isBlank(dto.getGender())) {
            dto.setGender(toGenderLabel(mdtrt.getString("gend")));
        }
        if (dto.getPatnAge() == null && !isBlank(mdtrt.getString("patnAge"))) {
            try {
                dto.setPatnAge(new BigDecimal(mdtrt.getString("patnAge").trim()));
            } catch (NumberFormatException ignored) {
                // keep null
            }
        }
        if (isBlank(dto.getCertno())) {
            dto.setCertno(trim(mdtrt.getString("certno")));
        }
        if (isBlank(dto.getPhone())) {
            dto.setPhone(firstNonBlank(mdtrt.getString("patnPhone"), mdtrt.getString("tel")));
        }
        if (isBlank(dto.getAllergyHistory())) {
            dto.setAllergyHistory(firstNonBlank(mdtrt.getString("algsHis"), mdtrt.getString("allergyHistory")));
        }
        if (isBlank(dto.getLocationName())) {
            dto.setLocationName(firstNonBlank(mdtrt.getString("prscDeptName"), mdtrt.getString("drDeptName")));
        }
        if (isBlank(dto.getPrscDrName())) {
            dto.setPrscDrName(trim(mdtrt.getString("prscDrName")));
        }
        if (isBlank(dto.getPrscDrCode())) {
            dto.setPrscDrCode(trim(mdtrt.getString("drCode")));
        }
        if (isBlank(dto.getFixmedinsCode())) {
            dto.setFixmedinsCode(trim(mdtrt.getString("fixmedinsCode")));
        }
        if (isBlank(dto.getDiagName())) {
            dto.setDiagName(trim(mdtrt.getString("maindiagName")));
        }
        if (isBlank(dto.getOrgName())) {
            dto.setOrgName(trim(mdtrt.getString("fixmedinsName")));
        }
    }

    private static void fillDiagFromDise(ElepPdfInput dto, Object dise) {
        if (!isBlank(dto.getDiagName()) || dise == null) {
            return;
        }
        if (dise instanceof JSONObject obj) {
            dto.setDiagName(trim(obj.getString("diagName")));
            return;
        }
        if (dise instanceof JSONArray arr && !arr.isEmpty()) {
            JSONObject first = arr.getJSONObject(0);
            if (first != null) {
                dto.setDiagName(trim(first.getString("diagName")));
            }
        }
    }

    private static List<ElepPdfInput.MedDetail> toMedDetails(Object rxdrugdetail) {
        JSONArray arr;
        if (rxdrugdetail instanceof JSONArray a) {
            arr = a;
        } else if (rxdrugdetail instanceof JSONObject) {
            arr = new JSONArray();
            arr.add(rxdrugdetail);
        } else {
            return List.of();
        }
        List<ElepPdfInput.MedDetail> list = new ArrayList<>();
        for (int i = 0; i < arr.size(); i++) {
            JSONObject row = arr.getJSONObject(i);
            if (row == null) {
                continue;
            }
            ElepPdfInput.MedDetail med = new ElepPdfInput.MedDetail();
            med.setMedName(firstNonBlank(row.getString("drugGenname"), row.getString("drugProdname")));
            med.setDrugSpec(trim(row.getString("drugSpec")));
            med.setDrugCnt(trim(row.getString("drugCnt")));
            med.setDrugDosunt(trim(row.getString("drugDosunt")));
            med.setSinDoscnt(trim(row.getString("sinDoscnt")));
            med.setSinDosunt(trim(row.getString("sinDosunt")));
            med.setUsedFrquCodg(trim(row.getString("usedFrquCodg")));
            med.setUsedFrquName(trim(row.getString("usedFrquName")));
            med.setMedWay(firstNonBlank(row.getString("medcWayDscr"), row.getString("medcWayCodg")));
            list.add(med);
        }
        return list;
    }

    private static boolean isChronic(YbElepPrescription prescription, JSONObject body) {
        String medType = prescription == null ? null : prescription.getMedType();
        if (isBlank(medType) && body != null) {
            JSONObject mdtrt = body.getJSONObject("mdtrtinfo");
            if (mdtrt != null) {
                medType = mdtrt.getString("medType");
            }
        }
        if (isBlank(medType)) {
            return false;
        }
        String t = medType.trim();
        return "14".equals(t) || t.startsWith("14") || "140104".equals(t);
    }

    private static JSONObject parseUploadBody(YbElepPrescriptionSnapshot snapshot) {
        if (snapshot == null || isBlank(snapshot.getUploadRequestJson())) {
            return null;
        }
        try {
            return JSON.parseObject(snapshot.getUploadRequestJson());
        } catch (Exception e) {
            return null;
        }
    }

    private static String toGenderLabel(String gend) {
        if ("1".equals(gend)) {
            return "男";
        }
        if ("2".equals(gend)) {
            return "女";
        }
        return trim(gend);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String trim(String value) {
        return value == null ? null : value.trim();
    }

    private static String firstNonBlank(String a, String b) {
        if (!isBlank(a)) {
            return a.trim();
        }
        if (!isBlank(b)) {
            return b.trim();
        }
        return null;
    }
}
