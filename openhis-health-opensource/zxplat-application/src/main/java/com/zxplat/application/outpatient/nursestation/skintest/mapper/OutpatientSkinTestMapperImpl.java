/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.outpatient.nursestation.skintest.mapper;

import com.zxplat.application.outpatient.nursestation.skintest.dto.OutpatientSkinTestRowDto;
import com.zxplat.application.outpatient.nursestation.skintest.request.SaveOutpatientSkinTestRecordRequest;
import com.zxplat.application.outpatient.nursestation.skintest.response.DeleteOutpatientSkinTestRecordResponse;
import com.zxplat.application.outpatient.nursestation.skintest.response.ListOutpatientSkinTestRowsResponse;
import com.zxplat.application.outpatient.nursestation.skintest.response.LoadOutpatientSkinTestInitResponse;
import com.zxplat.application.outpatient.nursestation.skintest.response.SaveOutpatientSkinTestRecordResponse;
import com.zxplat.domain.administration.practitioner.entity.Practitioner;
import com.zxplat.domain.clinical.allergyintolerance.command.DeleteSkinTestRecordCommand;
import com.zxplat.domain.clinical.allergyintolerance.command.SaveSkinTestRecordCommand;
import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.zxplat.framework.core.application.dto.OptionDto;
import com.zxplat.framework.core.application.util.StringUtils;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * {@link OutpatientSkinTestMapper} 默认实现。
 */
@Component
public class OutpatientSkinTestMapperImpl implements OutpatientSkinTestMapper {

    /**
     * 透传已装配的初始化响应。
     *
     * @param response 已填充选项的响应
     * @return 同一响应实例
     */
    @Override
    public LoadOutpatientSkinTestInitResponse toInitResponse(LoadOutpatientSkinTestInitResponse response) {
        return response;
    }

    /**
     * 护士实体列表转下拉选项。
     *
     * @param practitioners 护士实体列表
     * @return 下拉选项
     */
    @Override
    public List<OptionDto> toNurseOptionList(List<Practitioner> practitioners) {
        List<OptionDto> list = new ArrayList<>();
        if (practitioners == null) {
            return list;
        }
        for (Practitioner practitioner : practitioners) {
            if (practitioner == null || practitioner.getId() == null) {
                continue;
            }
            Long id = practitioner.getId();
            String label = practitioner.getName();
            if (StringUtils.isEmpty(label)) {
                label = String.valueOf(id);
            }
            list.add(new OptionDto(id, String.valueOf(id), label));
        }
        return list;
    }

    /**
     * 包装皮试列表行。
     *
     * @param rows 列表行
     * @return 列表响应
     */
    @Override
    public ListOutpatientSkinTestRowsResponse toListResponse(List<OutpatientSkinTestRowDto> rows) {
        ListOutpatientSkinTestRowsResponse response = new ListOutpatientSkinTestRowsResponse();
        if (rows == null) {
            response.setRows(new ArrayList<>());
        } else {
            response.setRows(rows);
        }
        return response;
    }

    /**
     * 将护士站保存请求映射为过敏记录写命令。
     *
     * @param request 保存请求
     * @param skinTestServiceRequestId 皮试检查 SR 主键
     * @return 保存命令
     */
    @Override
    public SaveSkinTestRecordCommand toSaveSkinTestRecordCommand(
        SaveOutpatientSkinTestRecordRequest request,
        Long skinTestServiceRequestId) {
        SaveSkinTestRecordCommand cmd = new SaveSkinTestRecordCommand();
        cmd.setId(request.getAllergyRecordId());
        cmd.setRequestId(skinTestServiceRequestId);
        cmd.setEncounterId(request.getEncounterId());
        cmd.setPatientId(request.getPatientId());
        cmd.setMedicationId(request.getMedicationId());
        cmd.setLotNumber(request.getLotNumber());
        cmd.setClinicalStatusEnum(request.getClinicalStatusCode());
        cmd.setVerificationStatusEnum(request.getVerificationStatusCode());
        cmd.setCriticalityEnum(request.getCriticalityCode());
        cmd.setSeverityEnum(request.getSeverityCode());
        cmd.setDescription(request.getDescription());
        cmd.setPractitionerId(request.getPractitionerId());
        cmd.setCheckPractitionerId(request.getCheckPractitionerId());
        if (request.getRecordedDate() != null) {
            cmd.setRecordedDate(request.getRecordedDate());
        } else {
            cmd.setRecordedDate(LocalDateTime.now());
        }
        // 结束时间：开始 + 观察窗（与登记页「结束时间」同口径，写入 last_reaction_occurrence）
        cmd.setLastReactionOccurrence(
            cmd.getRecordedDate().plusMinutes(GeneralSharedConstants.SKIN_TEST_OBSERVE_MINUTES));
        return cmd;
    }

    /**
     * 构造保存成功响应。
     *
     * @param allergyRecordId 过敏记录主键
     * @param skinTestServiceRequestId 皮试检查 SR 主键
     * @return 保存响应
     */
    @Override
    public SaveOutpatientSkinTestRecordResponse toSaveResponse(Long allergyRecordId, Long skinTestServiceRequestId) {
        SaveOutpatientSkinTestRecordResponse response = new SaveOutpatientSkinTestRecordResponse();
        response.setAllergyRecordId(allergyRecordId);
        response.setSkinTestServiceRequestId(skinTestServiceRequestId);
        return response;
    }

    /**
     * 构造删除命令。
     *
     * @param allergyRecordId 过敏记录主键
     * @param operatorId 操作人
     * @return 删除命令
     */
    @Override
    public DeleteSkinTestRecordCommand toDeleteSkinTestRecordCommand(Long allergyRecordId, Long operatorId) {
        DeleteSkinTestRecordCommand cmd = new DeleteSkinTestRecordCommand();
        cmd.setRecordId(allergyRecordId);
        cmd.setOperatorId(operatorId);
        return cmd;
    }

    /**
     * 构造删除响应。
     *
     * @param success 是否成功
     * @return 删除响应
     */
    @Override
    public DeleteOutpatientSkinTestRecordResponse toDeleteResponse(boolean success) {
        DeleteOutpatientSkinTestRecordResponse response = new DeleteOutpatientSkinTestRecordResponse();
        response.setSuccess(success);
        return response;
    }
}
