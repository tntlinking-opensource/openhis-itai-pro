/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.elep.gateway.client.remote;

import lombok.Data;
import lombok.experimental.Accessors;

/** 电子处方网关调用上下文。 */
@Data
@Accessors(chain = true)
public class ElepInvokeContext {

    private Long tenantId;
    private Long operatorId;
    private String operatorName;

    /**
     * 参保地医保区划（FSI {@code insuplc_admdvs}）。
     * <p>异地参保时与就医地 {@code mdtrtarea_admvs} 不同；缺省时 accessor 回退契约 {@code adm_vs}。</p>
     */
    private String insuplcAdmdvs;
}
