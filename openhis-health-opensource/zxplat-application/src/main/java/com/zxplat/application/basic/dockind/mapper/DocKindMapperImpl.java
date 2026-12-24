/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.basic.dockind.mapper;

import com.zxplat.application.basic.dockind.dto.DocKindOrgDto;
import com.zxplat.application.basic.dockind.dto.DocKindOptionDto;
import com.zxplat.application.basic.dockind.request.UpsertDocKindOrgRequest;
import com.zxplat.domain.document.dockind.command.UpsertDocKindOrgCommand;
import com.zxplat.domain.document.dockind.queries.model.DocKindOrgPageItemQueryModel;
import com.zxplat.domain.document.dockind.queries.model.DocKindOptionQueryModel;
import com.zxplat.domain.share.constants.DocKindConstants;
import com.zxplat.framework.core.application.exception.BusinessException;
import org.springframework.stereotype.Component;

/**
 * {@link DocKindMapper} 默认实现：字段一一投影，写命令附带操作人。
 */
@Component
public class DocKindMapperImpl implements DocKindMapper {

    /**
     * 将 options 读模型投影为前端下拉 DTO。
     *
     * @param model 读模型
     * @return 选项 DTO；model 为 null 时返回 null
     */
    @Override
    public DocKindOptionDto toOptionDto(DocKindOptionQueryModel model) {
        if (model == null) {
            return null;
        }
        DocKindOptionDto dto = new DocKindOptionDto();
        dto.setCode(model.getCode());
        dto.setLabel(model.getLabel());
        dto.setUiKey(model.getUiKey());
        dto.setPrintTemplateCode(model.getPrintTemplateCode());
        return dto;
    }

    /**
     * 将组织配置分页行投影为维护列表 DTO。
     *
     * @param model 分页行
     * @return 组织配置 DTO；model 为 null 时返回 null
     */
    @Override
    public DocKindOrgDto toOrgDto(DocKindOrgPageItemQueryModel model) {
        if (model == null) {
            return null;
        }
        DocKindOrgDto dto = new DocKindOrgDto();
        dto.setId(model.getId());
        dto.setOrgId(model.getOrgId());
        dto.setDocKindCode(model.getDocKindCode());
        dto.setLabel(model.getLabel());
        dto.setUiKey(model.getUiKey());
        dto.setSortNo(model.getSortNo());
        dto.setIsDefault(model.getIsDefault());
        dto.setEnabled(model.getEnabled());
        dto.setPrintTemplateCode(model.getPrintTemplateCode());
        dto.setRemark(model.getRemark());
        return dto;
    }

    /**
     * 将编辑组织配置 HTTP 请求转为领域 upsert 命令，并写入操作人。
     *
     * @param request    请求体
     * @param operatorId 操作人主键
     * @return 领域命令
     * @throws BusinessException 请求体为空时
     */
    @Override
    public UpsertDocKindOrgCommand toUpsertOrgCommand(UpsertDocKindOrgRequest request, Long operatorId) {
        if (request == null) {
            throw new BusinessException(DocKindConstants.EX_DOC_KIND_INVALID_ARGUMENT, "保存单据种类配置失败：请求体不能为空");
        }
        UpsertDocKindOrgCommand command = new UpsertDocKindOrgCommand();
        command.setId(request.getId());
        command.setOrgId(request.getOrgId());
        command.setDocKindCode(request.getDocKindCode());
        command.setLabel(request.getLabel());
        command.setUiKey(request.getUiKey());
        command.setSortNo(request.getSortNo());
        command.setIsDefault(request.getIsDefault());
        command.setEnabled(request.getEnabled());
        command.setPrintTemplateCode(request.getPrintTemplateCode());
        command.setRemark(request.getRemark());
        command.setOperatorId(operatorId);
        return command;
    }
}
