/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.share.constants;

import java.util.Set;

/**
 * 病案医保一键上报的步骤码（与医保交易号同值，顺序即一键执行顺序）。
 */
public final class MrmsOneClickSteps {

    /** 4401 病案首页上传。 */
    public static final String STEP_4401 = "4401";

    /** 4402 住院医嘱上传。 */
    public static final String STEP_4402 = "4402";

    /** 4701 电子病历上传。 */
    public static final String STEP_4701 = "4701";

    /** 4101A 结算清单上传。 */
    public static final String STEP_4101A = "4101A";

    /** 4102 结算清单提交审核。 */
    public static final String STEP_4102 = "4102";

    /** 一键单步接口允许的全部步骤码。 */
    public static final Set<String> ALL = Set.of(STEP_4401, STEP_4402, STEP_4701, STEP_4101A, STEP_4102);

    private MrmsOneClickSteps() {
    }
}
