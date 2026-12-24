/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.elep.application.uploadlog.request;

import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

/** 电子处方出站日志详情（POST /api/app/elepUploadLog/getUploadLogDetail）。 */
@Getter
@Setter
@Accessors(chain = true)
public class GetElepUploadLogDetailRequest {

    /** 日志主键 */
    private Long id;
}
