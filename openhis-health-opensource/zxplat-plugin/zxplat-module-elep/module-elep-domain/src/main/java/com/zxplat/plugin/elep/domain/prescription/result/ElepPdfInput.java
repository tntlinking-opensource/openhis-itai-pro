/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.elep.domain.prescription.result;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;

/** PDF 模板填充字段（对齐 ybapp {@code PDFInputDto}；笺面排版对齐互联网医院处方样例）。 */
@Data
@Accessors(chain = true)
public class ElepPdfInput {

    private String rxTraceCode;
    /** 定点医疗机构编码（笺面左上角）。 */
    private String fixmedinsCode;
    private String orgName;
    /** 处方类别码（1 西药等）；用于右上角「普通 / 药品处方」文案。 */
    private String rxTypeCode;
    private String iptOtpNo;
    private String prescriptionNo;
    private String locationName;
    private String patnName;
    private String gender;
    private BigDecimal patnAge;
    /** 患者电话。 */
    private String phone;
    /** 身份证号。 */
    private String certno;
    /** 过敏史；空则笺面展示「无」。 */
    private String allergyHistory;
    private String hiFeesetlType;
    private Date prscTime;
    private String diagName;
    private BigDecimal valiDays;
    private String prscDrName;
    /** 开方医师医保码（签名区展示）。 */
    private String prscDrCode;
    /**
     * 开方医师手写签名图：{@code data:image/*;base64,} / 纯 Base64 / {@code classpath:} / 本地文件路径。
     * <p>优先于姓名文字叠在「开方医师」旁。</p>
     */
    private String prscDrSignImage;
    private String pharName;
    /** 审方药师医保码。 */
    private String pharCode;
    /**
     * 审核药师手写签名图：同 {@link #prscDrSignImage} 格式。
     */
    private String pharSignImage;
    private String disRevPharName;
    private String checkPharName;
    private String reason;
    /** 笺面底部备注（可空；如申请单医生备注）。 */
    private String footerRemark;
    /**
     * 中药饮片布局：四列药名+剂量；笺名「门诊饮片处方」；方尾用法见 {@link #tcmUsageText}。
     * <p>为 true 时仍复用同一 PDF 引擎与院章，仅药品区排版不同。</p>
     */
    private Boolean herbalLayout;
    /**
     * 饮片方尾用法（如「7付  水煎服  日一剂 分两次服」）；仅 {@link #herbalLayout} 时绘制。
     */
    private String tcmUsageText;
    /** 药品金额展示（可空）。 */
    private String drugAmount;
    private List<MedDetail> medDetailList;

    @Data
    @AllArgsConstructor
    @NoArgsConstructor
    public static class MedDetail {

        private String medName;
        private String drugSpec;
        /** 数量（如 28）。 */
        private String drugCnt;
        /** 数量单位（如 片）。 */
        private String drugDosunt;
        private String sinDoscnt;
        private String sinDosunt;
        private String usedFrquCodg;
        /** 频次名称（如 1次/日）；优先于编码展示。 */
        private String usedFrquName;
        private String medWay;
    }
}
