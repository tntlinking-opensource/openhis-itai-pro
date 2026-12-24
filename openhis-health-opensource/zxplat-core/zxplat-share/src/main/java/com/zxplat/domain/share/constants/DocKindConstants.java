/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.share.constants;

/**
 * 单据种类配置（DocKind）共享常量（DM-DOC-002 / AS-DOC-002）。
 *
 * <p>业务异常码与 AS §5 EX-DOC-KIND-* 对齐；默认排序与护理回落种类编码禁止散落字面量。</p>
 */
public interface DocKindConstants {

    /**
     * 平台定义 / 组织启用默认排序号。
     */
    Integer DEFAULT_SORT_NO = 100;

    /**
     * 护理 init / options 为空时的默认种类编码（对齐 {@code NursingDocKindEnum#RECORD}）。
     */
    String DEFAULT_FALLBACK_DOC_KIND_CODE = "RECORD";

    /**
     * 组织无效（EX-DOC-KIND-101）。
     */
    String EX_DOC_KIND_101 = "EX-DOC-KIND-101";

    /**
     * code / uiKey 唯一冲突（EX-DOC-KIND-201）。
     */
    String EX_DOC_KIND_201 = "EX-DOC-KIND-201";

    /**
     * code 不在业务枚举白名单（EX-DOC-KIND-202）。
     */
    String EX_DOC_KIND_202 = "EX-DOC-KIND-202";

    /**
     * 定义不可用（停用或不存在，EX-DOC-KIND-203）。
     */
    String EX_DOC_KIND_203 = "EX-DOC-KIND-203";

    /**
     * 行不存在或已删（EX-DOC-KIND-301）。
     */
    String EX_DOC_KIND_301 = "EX-DOC-KIND-301";

    /**
     * 参数非法（门禁 / 必填）。
     */
    String EX_DOC_KIND_INVALID_ARGUMENT = "EX-DOC-KIND-001";
}
