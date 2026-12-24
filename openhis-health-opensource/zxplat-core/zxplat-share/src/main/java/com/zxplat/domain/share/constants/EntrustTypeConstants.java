/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.share.constants;

/**
 * 嘱托细分类型（{@code wkf_service_request.entrust_type_enum}）。
 *
 * <p>仅诊疗类目 {@link ServiceRequestCategoryConstants#SERVICE_CATEGORY_ENTRUST}（52）有意义；
 * 空/null 表示普通嘱托。手术身份认 {@link #SURGERY}，不靠正文文案前缀。</p>
 */
public interface EntrustTypeConstants {

    /**
     * 手术嘱托：与申请单术式（类目 24）在护士「手术」筛选上等价；无国临术式码，病案不自动带入。
     */
    String SURGERY = "SURGERY";

    /**
     * 自带药嘱托：医生勾选自带药模板；仍属普通嘱托筛选范围。
     */
    String SELF_BROUGHT_MED = "SELF_BROUGHT_MED";
}
