/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.elep.application.prescription.support;

import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.zxplat.plugin.elep.domain.prescription.command.ElepDiagnosisLine;
import com.zxplat.plugin.elep.domain.prescription.command.ElepRxDrugLine;
import com.zxplat.plugin.elep.domain.prescription.constants.ElepPrescriptionConstants;
import com.zxplat.plugin.elep.domain.prescription.entity.YbElepPrescription;
import com.zxplat.plugin.elep.domain.prescription.result.ElepEncounterContextResult;
import com.zxplat.framework.core.application.exception.BusinessException;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static com.zxplat.framework.core.application.util.StringUtils.isEmpty;
import static com.zxplat.framework.core.application.util.StringUtils.trimToNull;

/**
 * 按 3-03 A0001 组装预核验报文：HIS 上下文只读 + 本页诊断/药品，不读院内医嘱。
 */
@Component
public class ElepA0001BodyAssembler {

    /**
     * 保存草稿时写入快照的拟报文（尚无审方药师也可落库）。
     *
     * @param prescription 主表
     * @param context      挂号/医师上下文
     * @param diagnosis    本页诊断
     * @param drugLines    本页药品
     * @return A0001 结构 JSON
     */
    public JSONObject assembleDraftBody(
            YbElepPrescription prescription,
            ElepEncounterContextResult context,
            ElepDiagnosisLine diagnosis,
            List<ElepRxDrugLine> drugLines) {
        JSONArray drugArray = assembleDrugLines(prescription, drugLines);
        JSONObject body = assembleHeader(prescription, context, diagnosis, drugArray);
        body.put("mdtrtinfo", assembleMdtrtinfo(prescription, context, diagnosis));
        body.put("diseinfo", assembleDiseinfo(prescription, context, diagnosis));
        body.put("rxdrugdetail", drugArray);
        return body;
    }

    /** 3-03 rxdrugdetail 允许出站的字段（草稿里的 drugName/prescriptionNo 等不得进签文）。 */
    private static final String[] RX_DRUG_WIRE_KEYS = {
            "medListCodg", "drugGenname", "drugSpec", "drugDosform", "drugProdname", "prdrName",
            "rxItemTypeCode", "rxItemTypeName", "drugCnt", "drugDosunt",
            "medcWayCodg", "medcWayDscr", "medcDays", "sinDoscnt", "sinDosunt",
            "usedFrquCodg", "usedFrquName",
            "hospApprFlag", "hospPrepFlag", "urgtFlag", "basMednFlag", "impDrugFlag", "otcFlag",
            "mainMedcFlag", "medcBegntime", "medcEndtime"
    };

    /**
     * 预核验前刷新挂号上下文并校验慢病病种。
     * <p>整表重建，不把草稿里的非规范字段（prescriptionNo/drugName/根 maindiag*）带进签文。</p>
     *
     * @param prescription 主表
     * @param context      最新只读上下文
     * @param draftBody    快照中的拟报文
     * @return 可出站的 A0001 JSON
     */
    public JSONObject refreshForPreCheck(
            YbElepPrescription prescription,
            ElepEncounterContextResult context,
            JSONObject draftBody) {
        if (draftBody == null) {
            throw new BusinessException("ELEP_SNAPSHOT_REQUIRED", "缺少草稿快照，请先保存");
        }
        JSONObject draft = JSONObject.parseObject(draftBody.toJSONString());
        ElepDiagnosisLine diagnosis = toDiagnosis(draft.get("diseinfo"));
        JSONObject header = assembleHeader(
                prescription, context, diagnosis, draft.getJSONArray("rxdrugdetail"));
        String prscTime = header.getString("prscTime");
        JSONArray drugArray = sanitizeDrugArray(draft.getJSONArray("rxdrugdetail"), prscTime);
        JSONObject body = new JSONObject();
        for (String key : header.keySet()) {
            body.put(key, header.get(key));
        }
        body.put("mdtrtinfo", assembleMdtrtinfo(prescription, context, diagnosis));
        body.put("diseinfo", assembleDiseinfo(prescription, context, diagnosis));
        body.put("rxdrugdetail", drugArray);
        // 药房账号触发预核验时，上下文会把当前登录药师误当成开方医师；必须以医生保存草稿时的医师码为准
        preservePrescriberFromDraft(body, draft);
        requireChronicDisease(prescription);
        requireDrugLines(drugArray);
        return body;
    }

    /**
     * 预核验刷新时保留草稿中的开方医师字段，避免药师登录把 {@code drCode} 盖成药师码（HY…）。
     *
     * @param body  即将出站的 A0001
     * @param draft 医生保存时的快照
     */
    private void preservePrescriberFromDraft(JSONObject body, JSONObject draft) {
        JSONObject draftMdtrt = draft.getJSONObject("mdtrtinfo");
        if (draftMdtrt == null) {
            return;
        }
        String drCode = trimToNull(draftMdtrt.getString("drCode"));
        if (drCode == null) {
            return;
        }
        JSONObject mdtrt = body.getJSONObject("mdtrtinfo");
        if (mdtrt != null) {
            copyPrescriberField(mdtrt, draftMdtrt, "drCode");
            copyPrescriberField(mdtrt, draftMdtrt, "prscDrName");
            copyPrescriberField(mdtrt, draftMdtrt, "drProfttlCodg");
            copyPrescriberField(mdtrt, draftMdtrt, "drProfttlName");
            copyPrescriberField(mdtrt, draftMdtrt, "drDeptCode");
            copyPrescriberField(mdtrt, draftMdtrt, "drDeptName");
        }
        JSONArray diseinfo = body.getJSONArray("diseinfo");
        if (diseinfo == null || diseinfo.isEmpty()) {
            return;
        }
        JSONObject dise = diseinfo.getJSONObject(0);
        if (dise == null) {
            return;
        }
        dise.put("diagDrNo", drCode);
        String drName = trimToNull(draftMdtrt.getString("prscDrName"));
        if (drName != null) {
            dise.put("diagDrName", drName);
        }
    }

    private static void copyPrescriberField(JSONObject target, JSONObject source, String key) {
        String value = trimToNull(source.getString(key));
        if (value != null) {
            target.put(key, value);
        }
    }

    /**
     * 只保留规范药品字段，并保证 medcBegntime ≥ prscTime。
     *
     * @param source   草稿明细
     * @param prscTime 开方时间
     * @return 清洁明细
     */
    private JSONArray sanitizeDrugArray(JSONArray source, String prscTime) {
        JSONArray out = new JSONArray();
        if (source == null) {
            return out;
        }
        for (int i = 0; i < source.size(); i++) {
            JSONObject src = source.getJSONObject(i);
            if (src == null) {
                continue;
            }
            JSONObject row = new JSONObject();
            for (String key : RX_DRUG_WIRE_KEYS) {
                String value = trimToNull(src.getString(key));
                if (value != null) {
                    row.put(key, value);
                }
            }
            alignMedcWindowToPrsc(row, prscTime);
            out.add(row);
        }
        return out;
    }

    /**
     * 平台校验：用药开始时间须大于等于开方时间；若草稿偏早则抬到开方时间并按天数重算结束。
     *
     * @param row      药品行
     * @param prscTime 开方时间
     */
    private void alignMedcWindowToPrsc(JSONObject row, String prscTime) {
        if (row == null || isEmpty(prscTime)) {
            return;
        }
        String beginText = trimToNull(row.getString("medcBegntime"));
        if (beginText == null) {
            beginText = prscTime;
            row.put("medcBegntime", beginText);
        }
        LocalDateTime begin;
        LocalDateTime prsc;
        try {
            begin = LocalDateTime.parse(beginText, ElepPrescriptionConstants.PRSC_TIME_FORMATTER);
            prsc = LocalDateTime.parse(prscTime, ElepPrescriptionConstants.PRSC_TIME_FORMATTER);
        } catch (java.time.format.DateTimeParseException ex) {
            row.put("medcBegntime", prscTime);
            begin = null;
            prsc = null;
        }
        if (begin != null && prsc != null && begin.isBefore(prsc)) {
            begin = prsc;
            row.put("medcBegntime", prscTime);
        }
        String days = firstNonEmpty(row.getString("medcDays"), ElepPrescriptionConstants.DEFAULT_VALI_DAYS);
        LocalDateTime beginForEnd = begin != null
                ? begin
                : LocalDateTime.parse(prscTime, ElepPrescriptionConstants.PRSC_TIME_FORMATTER);
        row.put(
                "medcEndtime",
                beginForEnd.plusDays(parsePositiveDays(days))
                        .format(ElepPrescriptionConstants.PRSC_TIME_FORMATTER));
    }

    /**
     * 组装处方头字段。
     *
     * @param prescription 主表
     * @param context      上下文
     * @param diagnosis    诊断
     * @param drugArray    药品行（用于类目数）
     * @return 头 JSON
     */
    private JSONObject assembleHeader(
            YbElepPrescription prescription,
            ElepEncounterContextResult context,
            ElepDiagnosisLine diagnosis,
            JSONArray drugArray) {
        JSONObject body = new JSONObject();
        body.put("mdtrtCertType", firstNonEmpty(
                context.getMdtrtCertType(), ElepPrescriptionConstants.MDTRT_CERT_TYPE_ID_CARD));
        body.put("mdtrtCertNo", context.getMdtrtCertNo());
        body.put("bizTypeCode", ElepPrescriptionConstants.BIZ_TYPE_FIXMEDINS);
        // 3-03：省外参保人必传；对齐旧 HIS setInsuPlcNo(insuplcAdmdvs)
        if (!isEmpty(context.getInsuplcAdmdvs())) {
            body.put("insuPlcNo", context.getInsuplcAdmdvs());
        }
        if (!isEmpty(context.getMdtrtareaNo())) {
            body.put("mdtrtareaNo", context.getMdtrtareaNo());
        }
        body.put("hospRxno", prescription.getHospRxno());
        String rxType = trimToNull(prescription.getRxTypeCode());
        if (rxType == null) {
            rxType = ElepPrescriptionConstants.RX_TYPE_WESTERN;
        }
        body.put("rxTypeCode", rxType);
        String prscTime = LocalDateTime.now().format(ElepPrescriptionConstants.PRSC_TIME_FORMATTER);
        if (prescription.getPrscTime() != null) {
            prscTime = LocalDateTime.ofInstant(prescription.getPrscTime(), ZoneId.systemDefault())
                    .format(ElepPrescriptionConstants.PRSC_TIME_FORMATTER);
        }
        body.put("prscTime", prscTime);
        int drugCnt = 0;
        if (drugArray != null) {
            drugCnt = drugArray.size();
        }
        body.put("rxDrugCnt", String.valueOf(drugCnt));
        String valiDays = trimToNull(prescription.getValiDays());
        if (valiDays == null) {
            valiDays = ElepPrescriptionConstants.DEFAULT_VALI_DAYS;
        }
        body.put("valiDays", valiDays);
        int days = parsePositiveDays(valiDays);
        LocalDateTime endTime = LocalDateTime.parse(prscTime, ElepPrescriptionConstants.PRSC_TIME_FORMATTER)
                .plusDays(days);
        body.put("valiEndTime", endTime.format(ElepPrescriptionConstants.PRSC_TIME_FORMATTER));
        body.put("rxCotnFlag", ElepPrescriptionConstants.RX_COTN_FLAG_NO);
        body.put("longRxFlag", ElepPrescriptionConstants.LONG_RX_FLAG_NO);
        body.put("reptFlag", ElepPrescriptionConstants.REPT_FLAG_NO);
        if (!isEmpty(prescription.getInitRxno())) {
            body.put("initRxno", prescription.getInitRxno());
        }
        // 主诊断仅在 mdtrtinfo/diseinfo，勿写根节点非规范字段
        return body;
    }

    /**
     * 组装 mdtrtinfo（慢病 medType/diseCodg 只写本报文）。
     *
     * @param prescription 主表
     * @param context      上下文
     * @param diagnosis    诊断
     * @return 就诊信息节点
     */
    private JSONObject assembleMdtrtinfo(
            YbElepPrescription prescription,
            ElepEncounterContextResult context,
            ElepDiagnosisLine diagnosis) {
        JSONObject mdtrt = new JSONObject();
        mdtrt.put("fixmedinsName", context.getFixmedinsName());
        mdtrt.put("fixmedinsCode", context.getFixmedinsCode());
        mdtrt.put("mdtrtId", context.getMdtrtId());
        String medType = trimToNull(prescription.getMedType());
        if (medType == null) {
            medType = ElepPrescriptionConstants.MED_TYPE_GENERAL_OUTPATIENT;
        }
        mdtrt.put("medType", medType);
        mdtrt.put("iptOtpNo", firstNonEmpty(context.getIptOtpNo(), context.getEncounterBusNo()));
        // 3-03：空则默认门诊 1
        mdtrt.put(
                "otpIptFlag",
                firstNonEmpty(context.getOtpIptFlag(), ElepPrescriptionConstants.OTP_IPT_FLAG_OUTPATIENT));
        mdtrt.put("psnNo", context.getPsnNo());
        mdtrt.put("patnName", context.getPatientName());
        mdtrt.put("psnCertType", context.getPsnCertType());
        mdtrt.put("certno", context.getIdCard());
        mdtrt.put("patnAge", context.getPatnAge());
        mdtrt.put("gend", context.getGend());
        mdtrt.put("prscDeptName", context.getDeptName());
        mdtrt.put("prscDeptCode", context.getDeptYbNo());
        mdtrt.put("drCode", context.getDoctorYbNo());
        mdtrt.put("prscDrName", context.getDoctorName());
        String drProfttlCodg = firstNonEmpty(
                context.getDoctorTitleCode(), ElepPrescriptionConstants.DEFAULT_DR_PROFTTL_CODG);
        mdtrt.put("drProfttlCodg", drProfttlCodg);
        mdtrt.put(
                "drProfttlName",
                firstNonEmpty(
                        context.getDoctorTitleName(),
                        ElepPrescriptionConstants.drProfttlNameOf(drProfttlCodg)));
        mdtrt.put("drDeptCode", firstNonEmpty(context.getDoctorDeptYbNo(), context.getDeptYbNo()));
        mdtrt.put("drDeptName", firstNonEmpty(context.getDoctorDeptName(), context.getDeptName()));
        mdtrt.put("mdtrtTime", context.getMdtrtTime());
        if (ElepPrescriptionConstants.isChronicMedType(medType)) {
            mdtrt.put("diseCodg", prescription.getDiseCodg());
            mdtrt.put("diseName", prescription.getDiseName());
            mdtrt.put("spDiseFlag", ElepPrescriptionConstants.SP_DISE_FLAG_YES);
        } else {
            mdtrt.put("spDiseFlag", ElepPrescriptionConstants.SP_DISE_FLAG_NO);
        }
        if (diagnosis != null) {
            mdtrt.put("maindiagCode", trimToNull(diagnosis.getDiagCode()));
            mdtrt.put("maindiagName", trimToNull(diagnosis.getDiagName()));
        }
        return mdtrt;
    }

    /**
     * 组装 diseinfo（3-03 / 联德均为数组；不写就诊诊断表）。
     *
     * @param prescription 主表
     * @param context      上下文
     * @param diagnosis    本页诊断
     * @return 诊断数组
     */
    private JSONArray assembleDiseinfo(
            YbElepPrescription prescription,
            ElepEncounterContextResult context,
            ElepDiagnosisLine diagnosis) {
        JSONArray array = new JSONArray();
        if (diagnosis == null) {
            return array;
        }
        JSONObject dise = new JSONObject();
        dise.put("diagType", ElepPrescriptionConstants.DIAG_TYPE_WESTERN);
        dise.put("diagSrtNo", ElepPrescriptionConstants.DIAG_SRT_NO_MAIN);
        dise.put("diagCode", trimToNull(diagnosis.getDiagCode()));
        dise.put("diagName", trimToNull(diagnosis.getDiagName()));
        dise.put("diagDept", context.getDeptName());
        String diagDeptCode = trimToNull(context.getDeptYbNo());
        if (diagDeptCode != null) {
            dise.put("diagDeptCode", diagDeptCode);
        }
        dise.put("diagDrNo", context.getDoctorYbNo());
        dise.put("diagDrName", context.getDoctorName());
        dise.put("diagTime", context.getMdtrtTime());
        dise.put("maindiagFlag", ElepPrescriptionConstants.MAINDIAG_FLAG_YES);
        array.add(dise);
        return array;
    }

    /**
     * 组装药品明细。
     *
     * @param prescription 主表
     * @param drugLines    本页药品
     * @return 明细数组
     */
    private JSONArray assembleDrugLines(YbElepPrescription prescription, List<ElepRxDrugLine> drugLines) {
        JSONArray array = new JSONArray();
        if (drugLines == null) {
            return array;
        }
        String prscTime = LocalDateTime.now().format(ElepPrescriptionConstants.PRSC_TIME_FORMATTER);
        for (ElepRxDrugLine line : drugLines) {
            // 空行跳过，不占 rxdrugdetail 下标
            if (line == null) {
                continue;
            }
            JSONObject row = new JSONObject();
            row.put("medListCodg", trimToNull(line.getMedListCodg()));
            row.put("drugGenname", firstNonEmpty(line.getDrugGenname(), line.getDrugName()));
            row.put("drugSpec", trimToNull(line.getDrugSpec()));
            row.put("drugDosform", trimToNull(line.getDrugDosform()));
            String prodName = firstNonEmpty(line.getDrugProdname(), line.getDrugName());
            if (prodName != null) {
                row.put("drugProdname", prodName);
            }
            String prdrName = trimToNull(line.getPrdrName());
            if (prdrName != null) {
                row.put("prdrName", prdrName);
            }
            String itemType = trimToNull(line.getRxItemTypeCode());
            // 本页只开西药/中成药时默认西药分类 11
            if (itemType == null) {
                itemType = ElepPrescriptionConstants.RX_ITEM_TYPE_WESTERN;
            }
            row.put("rxItemTypeCode", itemType);
            String itemName = trimToNull(line.getRxItemTypeName());
            if (itemName == null) {
                itemName = ElepPrescriptionConstants.RX_ITEM_TYPE_WESTERN_NAME;
            }
            row.put("rxItemTypeName", itemName);
            row.put("drugCnt", firstNonEmpty(line.getDrugCnt(), "1"));
            row.put("drugDosunt", trimToNull(line.getDrugDosunt()));
            String wayCodg = trimToNull(line.getMedcWayCodg());
            String wayDscr = trimToNull(line.getMedcWayDscr());
            // 须有合规码；描述仅作展示，禁止用中文描述冒充编码
            if (wayCodg != null) {
                row.put("medcWayCodg", wayCodg);
            }
            if (wayDscr != null) {
                row.put("medcWayDscr", wayDscr);
            }
            String days = firstNonEmpty(line.getMedcDays(), ElepPrescriptionConstants.DEFAULT_VALI_DAYS);
            row.put("medcDays", days);
            row.put("sinDoscnt", trimToNull(line.getSinDoscnt()));
            row.put("sinDosunt", trimToNull(line.getSinDosunt()));
            String frquCodg = trimToNull(line.getUsedFrquCodg());
            String frquName = trimToNull(line.getUsedFrquName());
            if (frquCodg != null) {
                row.put("usedFrquCodg", frquCodg);
            }
            if (frquName != null) {
                row.put("usedFrquName", frquName);
            }
            row.put("hospApprFlag", ElepPrescriptionConstants.HOSP_APPR_FLAG_DEFAULT);
            row.put("hospPrepFlag", ElepPrescriptionConstants.FLAG_NO);
            row.put("urgtFlag", ElepPrescriptionConstants.FLAG_NO);
            row.put("basMednFlag", ElepPrescriptionConstants.FLAG_NO);
            row.put("impDrugFlag", ElepPrescriptionConstants.FLAG_NO);
            row.put("otcFlag", ElepPrescriptionConstants.FLAG_NO);
            // 首行记为主要用药，满足 3-03 mainMedcFlag 必填
            if (array.isEmpty()) {
                row.put("mainMedcFlag", ElepPrescriptionConstants.FLAG_YES);
            } else {
                row.put("mainMedcFlag", ElepPrescriptionConstants.FLAG_NO);
            }
            putMedcWindow(row, line, prscTime, days);
            array.add(row);
        }
        return array;
    }

    /**
     * 慢病必须已填病种，否则平台预核验会失败。
     *
     * @param prescription 主表
     */
    private void requireChronicDisease(YbElepPrescription prescription) {
        String medType = trimToNull(prescription.getMedType());
        if (!ElepPrescriptionConstants.isChronicMedType(medType)) {
            return;
        }
        if (isEmpty(prescription.getDiseCodg()) || isEmpty(prescription.getDiseName())) {
            throw new BusinessException("ELEP_DISE_REQUIRED", "慢病电子处方须选择病种");
        }
    }

    /**
     * 预核验至少一行药品，且西药/中成药必填用法、频次、单次用量、服药起止时间。
     *
     * @param drugLines 明细
     */
    private void requireDrugLines(JSONArray drugLines) {
        if (drugLines == null || drugLines.isEmpty()) {
            throw new BusinessException("ELEP_DRUG_REQUIRED", "请至少选择一行医保药品");
        }
        for (int i = 0; i < drugLines.size(); i++) {
            JSONObject line = drugLines.getJSONObject(i);
            // 空对象不计入必填校验
            if (line == null) {
                continue;
            }
            int displayNo = i + 1;
            requireLineText(line, "medListCodg", displayNo, "医保药品编码");
            requireLineText(line, "medcWayCodg", displayNo, "用法编码");
            requireLineText(line, "medcWayDscr", displayNo, "用法");
            requireLineText(line, "usedFrquCodg", displayNo, "频次编码");
            requireLineText(line, "usedFrquName", displayNo, "频次");
            requireLineText(line, "sinDoscnt", displayNo, "单次用量");
            requireLineText(line, "sinDosunt", displayNo, "单次单位");
            requireLineText(line, "drugDosunt", displayNo, "总量单位");
            requireLineText(line, "medcBegntime", displayNo, "服药开始时间");
            requireLineText(line, "medcEndtime", displayNo, "服药结束时间");
        }
    }

    /**
     * 校验药品行必填文本（3-03 rxdrugdetail 西药/中成药）。
     *
     * @param line      明细 JSON
     * @param key       字段
     * @param displayNo 行号（从 1 起）
     * @param label     中文名
     */
    private void requireLineText(JSONObject line, String key, int displayNo, String label) {
        // 3-03 西药/中成药必填项空则预核验必失败
        if (!isEmpty(line.getString(key))) {
            return;
        }
        throw new BusinessException(
                "ELEP_DRUG_FIELD_REQUIRED",
                "第" + displayNo + "行药品缺少" + label);
    }

    /**
     * 写入服药起止时间：优先本页填写，缺省按开方时间 + 用药天数。
     *
     * @param row      明细 JSON
     * @param line     本页药品
     * @param prscTime 开方时间
     * @param days     用药天数
     */
    private void putMedcWindow(JSONObject row, ElepRxDrugLine line, String prscTime, String days) {
        String beginTime = trimToNull(line.getMedcBegntime());
        // 本页未填开始时间时，用开方时间，避免预核验缺 medcBegntime
        if (beginTime == null) {
            beginTime = prscTime;
        }
        LocalDateTime begin;
        LocalDateTime prsc = null;
        try {
            begin = LocalDateTime.parse(beginTime, ElepPrescriptionConstants.PRSC_TIME_FORMATTER);
            if (!isEmpty(prscTime)) {
                prsc = LocalDateTime.parse(prscTime, ElepPrescriptionConstants.PRSC_TIME_FORMATTER);
            }
        } catch (java.time.format.DateTimeParseException ex) {
            begin = LocalDateTime.now();
            beginTime = begin.format(ElepPrescriptionConstants.PRSC_TIME_FORMATTER);
        }
        // 平台：用药开始时间须 ≥ 开方时间
        if (prsc != null && begin.isBefore(prsc)) {
            begin = prsc;
            beginTime = prscTime;
        }
        row.put("medcBegntime", beginTime);
        String endTimeText = trimToNull(line.getMedcEndtime());
        if (endTimeText != null) {
            try {
                LocalDateTime end = LocalDateTime.parse(
                        endTimeText, ElepPrescriptionConstants.PRSC_TIME_FORMATTER);
                if (!end.isBefore(begin)) {
                    row.put("medcEndtime", endTimeText);
                    return;
                }
            } catch (java.time.format.DateTimeParseException ignored) {
                // 非法结束时间按天数重算
            }
        }
        int medcDays = parsePositiveDays(days);
        row.put(
                "medcEndtime",
                begin.plusDays(medcDays).format(ElepPrescriptionConstants.PRSC_TIME_FORMATTER));
    }

    /**
     * 兼容历史 object 与规范 array，取第一条诊断节点。
     *
     * @param body A0001 JSON
     * @return 诊断对象；无则 null
     */
    public static JSONObject firstDiseinfo(JSONObject body) {
        if (body == null) {
            return null;
        }
        return firstDiseinfoNode(body.get("diseinfo"));
    }

    /**
     * 兼容历史 object 与规范 array，取第一条诊断节点。
     *
     * @param diseinfo 诊断 JSON（对象或数组）
     * @return 诊断对象；无则 null
     */
    public static JSONObject firstDiseinfoNode(Object diseinfo) {
        if (diseinfo instanceof JSONArray arr) {
            if (arr.isEmpty()) {
                return null;
            }
            return arr.getJSONObject(0);
        }
        if (diseinfo instanceof JSONObject obj) {
            return obj;
        }
        return null;
    }

    /**
     * 从快照诊断节点还原本页诊断（兼容历史 object 与规范 array）。
     *
     * @param diseinfo 诊断 JSON（对象或数组）
     * @return 诊断行；空节点返回 null
     */
    private ElepDiagnosisLine toDiagnosis(Object diseinfo) {
        JSONObject node = firstDiseinfoNode(diseinfo);
        if (node == null) {
            return null;
        }
        String code = trimToNull(node.getString("diagCode"));
        String name = trimToNull(node.getString("diagName"));
        if (code == null && name == null) {
            return null;
        }
        return new ElepDiagnosisLine().setDiagCode(code).setDiagName(name);
    }

    /**
     * 解析处方/用药天数（业务数值，非枚举 code）。
     *
     * @param days 天数串
     * @return 正整数天数
     */
    private static int parsePositiveDays(String days) {
        try {
            int value = Integer.parseInt(days);
            if (value <= 0) {
                return 3;
            }
            return value;
        } catch (NumberFormatException ex) {
            return 3;
        }
    }

    /**
     * 取第一个非空字符串。
     *
     * @param first  优先值
     * @param second 回落值
     * @return 非空或 null
     */
    private static String firstNonEmpty(String first, String second) {
        String left = trimToNull(first);
        if (left != null) {
            return left;
        }
        return trimToNull(second);
    }
}
