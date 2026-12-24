/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.mrms.upload.medcas.dto;

import lombok.Getter;
import lombok.Setter;

/**
 * 一键上报分步结果（4401→4402→4701→4101A→4102）。
 *
 * <p>院点关闭的步骤记为 skipped；任一步失败则后续步为 null（前端展示「未执行」）。</p>
 */
@Getter
@Setter
public class OneClickReportResultDto {

    /** 4401 病案首页分步结果。 */
    private UploadResultDto homepage4401;

    /** 4402 住院医嘱分步结果。 */
    private UploadResultDto order4402;

    /** 4701 电子病历分步结果（院点未开通时为 skipped）。 */
    private UploadResultDto emr4701;

    /** 4101A 结算清单分步结果。 */
    private UploadResultDto settle4101A;

    /** 4102 提交审核分步结果。 */
    private UploadResultDto commit4102;

    /** 是否各步均成功（含跳过视为成功）。 */
    private Boolean allSuccess;
}
