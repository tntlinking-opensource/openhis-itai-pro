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

/**
 * 单据种类配置应用层映射契约：Request/读模型 ↔ Command/DTO。
 */
public interface DocKindMapper {

    /**
     * options 读模型 → 下拉 DTO。
     *
     * @param model 读模型；null 时返回 null
     * @return 选项 DTO
     */
    DocKindOptionDto toOptionDto(DocKindOptionQueryModel model);

    /**
     * 组织配置分页行 → 维护 DTO。
     *
     * @param model 分页行；null 时返回 null
     * @return 组织配置 DTO
     */
    DocKindOrgDto toOrgDto(DocKindOrgPageItemQueryModel model);

    /**
     * 编辑组织配置请求 → 领域命令。
     *
     * @param request    HTTP 请求
     * @param operatorId 操作人主键
     * @return 领域命令
     */
    UpsertDocKindOrgCommand toUpsertOrgCommand(UpsertDocKindOrgRequest request, Long operatorId);
}
