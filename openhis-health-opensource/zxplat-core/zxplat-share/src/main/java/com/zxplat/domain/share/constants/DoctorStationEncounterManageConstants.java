/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.share.constants;

/**
 * 门诊医生站就诊管理共享常量（AS-OP-DOR-001 IF-DOR-06 取消接诊等）。
 */
public interface DoctorStationEncounterManageConstants {

    /**
     * EX-DOR-105：取消接诊时本诊非挂号费用未清零（待收/已收/退费中）。
     *
     * <p>工程 {@code errorCode} 仍用 {@link ErrorCodeConstants#ENCOUNTER_RULE_CONFLICT}；本常量为 AS 语义码。</p>
     */
    String EX_DOR_105 = "EX-DOR-105";

    /**
     * 取消接诊门禁：本诊仍有待收费（非挂号锚点）时的固定提示。
     *
     * <p>与退号 {@link OutpatientRegistrationConstants#CANCEL_MESSAGE_PENDING_CHARGE} 同口径，文案面向医生站。</p>
     */
    String CANCEL_RECEPTION_PENDING_CHARGE_MESSAGE =
        "本诊仍有待收费项目，请先撤回已签发医嘱或完成收费后再取消接诊";

    /**
     * 取消接诊门禁：本诊仍有已收费未退（非挂号锚点）时的固定提示。
     */
    String CANCEL_RECEPTION_SETTLED_CHARGE_MESSAGE =
        "本诊仍有已收费账单，请先完成门诊退费后再取消接诊";

    /**
     * 取消接诊门禁：本诊仍有退费处理中（非挂号锚点）时的固定提示。
     */
    String CANCEL_RECEPTION_REFUNDING_CHARGE_MESSAGE =
        "本诊仍有退费处理中的账单，请待退费完成后再取消接诊";
}
