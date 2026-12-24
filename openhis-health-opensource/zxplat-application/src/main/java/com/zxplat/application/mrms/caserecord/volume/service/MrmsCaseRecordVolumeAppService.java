/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.mrms.caserecord.volume.service;

import com.zxplat.application.mrms.caserecord.volume.dto.VolumeCatalogDto;
import com.zxplat.application.mrms.caserecord.volume.mapper.VolumeMapper;
import com.zxplat.application.mrms.caserecord.volume.request.GetVolumeCatalogRequest;
import com.zxplat.domain.mrms.caserecord.entity.CaseRecord;
import com.zxplat.domain.mrms.caserecord.service.CaseRecordDomainService;
import com.zxplat.domain.share.constants.MrmsErrorCodes;
import com.zxplat.domain.share.enums.CaseRecordStatus;
import com.zxplat.domain.infrastructure.integration.emr.EmrDocumentExtension;
import com.zxplat.domain.infrastructure.integration.emr.ExtensionIn.EmrDocumentListExtensionIn;
import com.zxplat.domain.infrastructure.integration.emr.ExtensionOut.EmrDocumentQueryExtensionOut;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.application.exception.ValidationException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 病案卷宗应用服务（IF-MR-Volume）。
 *
 * <p>路由前缀 {@code POST /api/app/mrmsCaseRecordVolume/*}。提供卷宗目录（首页虚拟项 + EMR 文书）；
 * 仅质控中/已归档病案可访问。纸面打印改由前端 hiprint / Canvas，不再服务端出 PDF。</p>
 */
@Service
@RequiredArgsConstructor
public class MrmsCaseRecordVolumeAppService {

    private final CaseRecordDomainService caseRecordDomainService;
    private final VolumeMapper volumeMapper;
    private final EmrDocumentExtension emrDocumentExtension;

    /**
     * 查询卷宗目录：首页虚拟项 + 就诊下可打印 EMR 文书列表。
     *
     * @param request 含病案主键
     * @return 卷宗目录 DTO
     */
    public VolumeCatalogDto getVolumeCatalog(GetVolumeCatalogRequest request) {
        // Gate：病案主键必填且状态允许查看卷宗
        Long caseRecordId = requireCaseRecordId(request.getCaseRecordId());
        CaseRecord record = caseRecordDomainService.requireById(caseRecordId);
        assertVolumeAccessible(record);
        // Pre：EMR 启用时加载就诊文书快照
        List<EmrDocumentQueryExtensionOut> documents = List.of();
        // EMR 未启用时目录仅含首页虚拟项
        if (emrDocumentExtension.isEnabled()) {
            documents = emrDocumentExtension.listByEncounter(
                new EmrDocumentListExtensionIn()
                    .setPatientId(record.getPatientId())
                    .setEncounterId(record.getEncounterId()));
        }
        // Asm：映射目录 DTO
        return volumeMapper.toCatalog(record, documents);
    }

    /**
     * 卷宗访问门禁：仅质控中或已归档可查看，防止草稿期泄露完整卷宗。
     *
     * @param record 病案主档
     */
    private void assertVolumeAccessible(CaseRecord record) {
        CaseRecordStatus status = record.getStatusEnum();
        // 质控中/已归档允许查看卷宗
        if (status == CaseRecordStatus.ARCHIVED) {
            return;
        }
        // 草稿/提交中等状态禁止泄露完整卷宗
        throw new BusinessException(MrmsErrorCodes.VOLUME_ACCESS_DENIED, "仅质控中或已归档病案可查看卷宗");
    }

    /**
     * 校验病案主键非空。
     *
     * @param caseRecordId 病案主档主键
     * @return 非 null 主键
     */
    private Long requireCaseRecordId(Long caseRecordId) {
        if (caseRecordId == null) {
            throw new ValidationException("病案主档主键不能为空");
        }
        return caseRecordId;
    }
}
