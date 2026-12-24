/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.outpatient.doctorstation.chinesemedicine.policy;

import com.zxplat.domain.share.constants.ErrorCodeConstants;
import com.zxplat.framework.core.application.exception.BusinessException;
import org.springframework.stereotype.Component;

/**
 * 产品默认：中医病证组允许仅病名、仅证候或两者成组，不再强制一病一证。
 *
 * <p>院点若需收紧，提供 {@code @Primary} 的同接口实现即可，无需改 AppService。</p>
 */
@Component
public class AllowPartialTcmDiagnosisGroupPairingPolicy implements TcmDiagnosisGroupPairingPolicy {

    /**
     * 校验单组是否至少具备病名或证候一侧。
     *
     * @param diseaseDefinitionId  病名目录主键，可空
     * @param syndromeDefinitionId 证候目录主键，可空
     * @throws BusinessException 两侧皆空时拒绝
     */
    @Override
    public void assertGroupAcceptable(Long diseaseDefinitionId, Long syndromeDefinitionId) {
        // Gate：产品不再强制一病一证，两侧皆空才拒绝保存
        if (diseaseDefinitionId == null && syndromeDefinitionId == null) {
            throw new BusinessException(ErrorCodeConstants.CONDITION_INVALID_ARGUMENT, "请至少选择病名或证候");
        }
    }
}
