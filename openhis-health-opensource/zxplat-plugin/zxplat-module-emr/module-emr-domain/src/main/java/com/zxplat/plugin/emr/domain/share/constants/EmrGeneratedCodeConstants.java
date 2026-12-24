/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.emr.domain.share.constants;

/**
 * 文书类型 / 模板在调用方未填业务编码时的服务端分配规则。
 *
 * <p>前缀用于运维辨认来源；后缀取 UUID 去横线十六进制的前若干位大写。冲突时有限次重试。</p>
 */
public final class EmrGeneratedCodeConstants {

    /** 文书类型编码前缀；总长 {@code DT} + 16 = 18，不超过列长 32。 */
    public static final String DOCUMENT_TYPE_CODE_PREFIX = "DT";

    /** 模板编码前缀；总长 {@code TPL} + 16 = 19，不超过列长 64。 */
    public static final String TEMPLATE_CODE_PREFIX = "TPL";

    /** 从 UUID 去横线串截取的十六进制位数。 */
    public static final int UUID_HEX_PREFIX_LEN = 16;

    /** 与已占用编码冲突时的最大重试次数。 */
    public static final int ALLOCATE_MAX_ATTEMPTS = 8;

    private EmrGeneratedCodeConstants() {
    }
}
