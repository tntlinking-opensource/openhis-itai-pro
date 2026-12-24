/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.infrastructure.integration.insurance.medcas.dto;

import lombok.Data;

import java.util.List;

/**
 * 4402 住院医嘱上传载荷根节点。
 *
 * <p>每次调用仅一位患者；{@link #data} 为多行医嘱（药品 + 诊疗 + 嘱托）。</p>
 */
@Data
public class MedcasOrderPayload {

    /** 住院医嘱行列表。 */
    private List<MedcasOrderRow> data;
}