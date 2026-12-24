/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.emr.application.document.request;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ValidateDocumentRequest {

    /** 文书主键 id */
    private Long documentId;
    /** 正文 JSON（Canvas 信封） */
    private String content;
}
