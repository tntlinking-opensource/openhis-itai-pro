/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.elep.domain.prescription.result;

import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 药房审方并通过医保：审方 → A0001 → PDF → A0002 → A0003 串联结果。
 */
@Data
@Accessors(chain = true)
public class ElepReviewAndUploadResult {

    /** 是否整链成功（已 UPLOADED）。 */
    private boolean success;

    /** 提示。 */
    private String message;

    /** 电子处方主键。 */
    private Long prescriptionId;

    /** 审方药师医保码。 */
    private String pharCode;

    /** 审方药师姓名。 */
    private String pharName;

    /** 医保处方号（上传成功后）。 */
    private String hiRxno;

    /** 结束后本地状态。 */
    private String localStatus;

    /**
     * 失败步骤：REVIEW / A0001 / PDF / A0002 / A0003；成功为空。
     */
    private String failedStep;

    /**
     * 上传成功后给患者的知情/引导文案（内蒙古医保小程序取药说明）。
     * <p>失败时为空。</p>
     */
    private String patientGuideMessage;
}
