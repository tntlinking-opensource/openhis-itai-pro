/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.infrastructure.integration.emr;

import com.zxplat.domain.infrastructure.integration.emr.ExtensionIn.EmrChsUploadAssembleExtensionIn;
import com.zxplat.domain.infrastructure.integration.emr.ExtensionOut.EmrChsUploadAssembleExtensionOut;

/**
 * 4701 电子病历上传：EMR Module 按元数据 {@code chsKeys} 从文书抽取报文节点（MRMS 经本 SPI 调用，禁止直依赖 EMR 包）。
 *
 * <p>未装配 EMR 时默认禁用，MRMS 上传返回「EMR 未装配」。</p>
 */
public interface EmrChsUploadAssembleExtension {

    /**
     * EMR 抽取能力是否已装配。
     *
     * @return false 时 4701 无法组装
     */
    default boolean isEnabled() {
        return false;
    }

    /**
     * 按就诊抽取 4701 入参节点（adminfo / diseinfo / coursrinfo 等）。
     *
     * @param query 患者与就诊主键
     * @return 节点结果；未装配时空结果且 {@code sourceDocumentCount=0}
     */
    default EmrChsUploadAssembleExtensionOut assemble(EmrChsUploadAssembleExtensionIn query) {
        return new EmrChsUploadAssembleExtensionOut();
    }
}
