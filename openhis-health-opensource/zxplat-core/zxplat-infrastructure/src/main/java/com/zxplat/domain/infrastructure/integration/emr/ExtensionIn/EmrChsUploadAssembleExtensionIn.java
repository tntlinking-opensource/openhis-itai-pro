/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.infrastructure.integration.emr.ExtensionIn;

import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 4701 电子病历上传：按就诊从 EMR 文书元数据 {@code chsKeys} 组装报文节点的入参。
 *
 * <p>职责：只带 HIS 就诊定位；医保 mdtrt_id/psn_no 等由 MRMS 在合并阶段补齐。</p>
 */
@Data
@Accessors(chain = true)
public class EmrChsUploadAssembleExtensionIn {

    /** 患者主键。 */
    private Long patientId;

    /** 就诊主键。 */
    private Long encounterId;
}
