/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.mrms.caserecord.vo;

import lombok.Getter;
import lombok.Setter;

/**
 * 门（急）诊诊断快照（首页主表四字段自动取值中间结构）。
 *
 * <p>源：与首页入院诊断同源——本住院就诊入院范围诊断（主要类型码 {@code 31}，
 * {@code primary_flag} 主诊优先；无主诊回落该侧首条）。西医 / 中医各取一条。
 * 无入院诊断时四字段均可空。</p>
 */
@Getter
@Setter
public class OutpatientEmergencyDiagnosisSnapshot {

    /** 门急诊西医诊断名称（4401 otp_wm_dise）。 */
    private String otpWmDise;

    /** 门急诊西医诊断编码（4401 wm_dise_code）。 */
    private String wmDiseCode;

    /** 门急诊中医诊断名称（4401 otp_tcm_dise）。 */
    private String otpTcmDise;

    /** 门急诊中医诊断编码（4401 tcm_dise_code）。 */
    private String tcmDiseCode;

    /**
     * 是否至少有一侧（西医或中医）有名称或编码。
     *
     * @return true 表示可写入首页
     */
    public boolean hasAny() {
        return otpWmDise != null
                || wmDiseCode != null
                || otpTcmDise != null
                || tcmDiseCode != null;
    }
}
