/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.shared.nursestation;

import com.zxplat.application.shared.advice.InpatientOrderListSkeleton;
import com.zxplat.domain.share.constants.EntrustTypeConstants;
import com.zxplat.domain.share.constants.ReadModelOrderTypeConstants;
import com.zxplat.domain.share.constants.ServiceRequestCategoryConstants;
import com.zxplat.domain.share.constants.TableNameConstants;
import com.zxplat.domain.share.enums.RequestStatus;
import com.zxplat.domain.workflow.servicerequest.entity.ServiceRequest;
import com.zxplat.domain.workflow.servicerequest.queries.model.ServiceRequestListModel;
import com.zxplat.framework.core.application.util.StringUtils;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 住院「手术申请」范围：挂靠国临术式 PD、手术嘱托（52 + {@code entrust_type=SURGERY}）。
 * 临时医嘱选品开出的类目 24（无 PD）按普通诊疗走护士站校执，<strong>不算</strong>手术工作站本体。
 * 术前嘱托（类目 52 + basedOn 术式、无 SURGERY）是普通嘱托，<strong>不算</strong>手术业务。
 *
 * <p><b>职能分轨</b>：手术本体由<strong>巡回护士</strong>（手术工作站）校对执行；
 * {@code surgeryApplyOnly=true} 仅手术本体（列表与打印均不带术前嘱托）。
 * false/空排除手术本体，保留术前嘱托、临时医嘱类目 24 与其它医嘱（普通护士轨）。与麻醉申请（AA）分轨。</p>
 */
@Component
public class InpatientNurseStationSurgeryApplyScopeSupport {

    /**
     * 是否命中手术申请本体（挂靠 PD / 手术嘱托）。
     *
     * <p>费用统计等只认术式行时用本方法；列表开关 / 待校·待执气泡请用
     * {@link #matchesSurgeryApplyScope}（含术前嘱托）。</p>
     *
     * @param categoryEnum          诊疗类目 code
     * @param procedureDefinitionId 国临术式主键；非术式可 null
     * @return true=手术申请本体
     */
    public boolean matchesSurgeryApply(String categoryEnum, Long procedureDefinitionId) {
        return this.matchesSurgeryApply(categoryEnum, procedureDefinitionId, null);
    }

    /**
     * 是否命中手术申请本体（含手术嘱托类型）。
     *
     * <p>裸类目 24（无 {@code procedureDefinitionId}）= 临时医嘱开立的手术收费项，
     * 普通护士站可校执，故不命中本方法；手术嘱托口径不变。</p>
     *
     * @param categoryEnum          诊疗类目 code
     * @param procedureDefinitionId 国临术式主键；非术式可 null
     * @param entrustTypeEnum       嘱托细分类型；非嘱托可 null
     * @return true=手术本体（申请单术式或手术嘱托）
     */
    public boolean matchesSurgeryApply(
        String categoryEnum, Long procedureDefinitionId, String entrustTypeEnum) {
        // 挂靠国临术式：手术申请单本体（activity_id=0 亦可）
        if (procedureDefinitionId != null) {
            return true;
        }
        if (categoryEnum == null) {
            return false;
        }
        String cat = categoryEnum.trim();
        // 手术嘱托：类目 52 + entrust_type=SURGERY（与申请单术式筛选等价；嘱托逻辑不变）
        if (ServiceRequestCategoryConstants.SERVICE_CATEGORY_ENTRUST.equals(cat)
            && EntrustTypeConstants.SURGERY.equals(StringUtils.trimToNull(entrustTypeEnum))) {
            return true;
        }
        // 裸类目 24：临时医嘱选品，不进手术工作站分轨
        return false;
    }

    /**
     * 实体是否命中手术申请本体（不含术前嘱托）。
     *
     * @param serviceRequest 诊疗申请实体
     * @return true=手术申请本体
     */
    public boolean matchesSurgeryApply(ServiceRequest serviceRequest) {
        if (serviceRequest == null) {
            return false;
        }
        return this.matchesSurgeryApply(
            serviceRequest.getCategoryEnum(),
            serviceRequest.getProcedureDefinitionId(),
            serviceRequest.getEntrustTypeEnum());
    }

    /**
     * 列表读模型是否命中手术申请本体（不含术前嘱托）。
     *
     * @param serviceRequest 诊疗列表行
     * @return true=手术申请本体
     */
    public boolean matchesSurgeryApply(ServiceRequestListModel serviceRequest) {
        if (serviceRequest == null) {
            return false;
        }
        return this.matchesSurgeryApply(
            serviceRequest.getCategoryEnum(),
            serviceRequest.getProcedureDefinitionId(),
            serviceRequest.getEntrustTypeEnum());
    }

    /**
     * 实体是否命中手术申请范围（含挂靠术式的术前嘱托）。
     *
     * <p>手麻唯一 basedOn 主子为「术前嘱托 → 术式」；故类目 52 + basedOn
     * {@code wkf_service_request} 且 id 非空即视为术前嘱托（有明细时再校验父行为术式）。</p>
     *
     * @param serviceRequest 诊疗申请实体
     * @return true=手术开关范围内
     */
    public boolean matchesSurgeryApplyScope(ServiceRequest serviceRequest) {
        if (serviceRequest == null) {
            return false;
        }
        if (this.matchesSurgeryApply(serviceRequest)) {
            return true;
        }
        return this.matchesSurgeryLinkedEntrust(
            serviceRequest.getCategoryEnum(),
            serviceRequest.getBasedOnTable(),
            serviceRequest.getBasedOnId(),
            null);
    }

    /**
     * 按手术申请开关收窄医嘱骨架。
     *
     * <ul>
     *   <li>{@code surgeryApplyOnly=true}：仅手术本体（术式 / 手术嘱托）；术前嘱托不进</li>
     *   <li>false/空：排除手术本体；保留术前嘱托与其它医嘱（普通护士轨）</li>
     * </ul>
     *
     * @param skeleton         合并后的骨架行
     * @param svcDetailById    诊嘱明细（骨架类目不全时取 PD / basedOn）；可空
     * @param surgeryApplyOnly true=仅手术本体；false/空=普通护士默认分轨
     * @return 收窄后的骨架（新列表）
     */
    public List<InpatientOrderListSkeleton> filterSkeletonBySurgeryApplyScope(
        List<InpatientOrderListSkeleton> skeleton,
        Map<Long, ServiceRequestListModel> svcDetailById,
        Boolean surgeryApplyOnly) {
        if (skeleton == null || skeleton.isEmpty()) {
            // 入参空：返回可写空列表，避免调用方 NPE
            if (skeleton == null) {
                return new ArrayList<>();
            }
            return skeleton;
        }
        boolean onlySurgery = Boolean.TRUE.equals(surgeryApplyOnly);
        List<InpatientOrderListSkeleton> kept = new ArrayList<>();
        for (InpatientOrderListSkeleton row : skeleton) {
            // 空骨架行跳过
            if (row == null) {
                continue;
            }
            boolean surgeryBody = this.matchesSkeletonSurgeryBody(row, svcDetailById);
            if (onlySurgery) {
                // 仅手术本体；术前嘱托是普通嘱托，不进手术轨
                if (surgeryBody) {
                    kept.add(row);
                }
                continue;
            }
            // 普通护士轨：排除手术本体；术前嘱托及其它非手术本体保留
            if (surgeryBody) {
                continue;
            }
            kept.add(row);
        }
        return kept;
    }

    /**
     * 请求状态是否已由巡回护士校对（VERIFIED/COMPLETED）。
     *
     * <p>校对默认轨已不再按本方法放行手术本体；保留供写路径/其它分轨判断已校状态。</p>
     *
     * @param statusEnum 请求状态 code
     * @return VERIFIED/COMPLETED 时 true
     */
    public boolean isCirculatingNurseAuditedStatus(String statusEnum) {
        String code = StringUtils.trimToNull(statusEnum);
        if (code == null) {
            return false;
        }
        if (RequestStatus.VERIFIED.getCode().equals(code)) {
            return true;
        }
        return RequestStatus.COMPLETED.getCode().equals(code);
    }

    /**
     * 骨架行是否手术本体（不含术前嘱托）。
     *
     * @param row           骨架行
     * @param svcDetailById 诊嘱明细；可空
     * @return true=手术本体
     */
    public boolean matchesSkeletonSurgeryBody(
        InpatientOrderListSkeleton row,
        Map<Long, ServiceRequestListModel> svcDetailById) {
        if (row == null || !ReadModelOrderTypeConstants.SERVICE_REQUEST.equals(row.getOrderType())) {
            return false;
        }
        String categoryEnum = row.getCategoryEnum();
        Long procedureDefinitionId = null;
        String entrustTypeEnum = null;
        if (svcDetailById != null && row.getOrderId() != null) {
            ServiceRequestListModel svc = svcDetailById.get(row.getOrderId());
            if (svc != null) {
                if (categoryEnum == null || categoryEnum.isBlank()) {
                    categoryEnum = svc.getCategoryEnum();
                }
                procedureDefinitionId = svc.getProcedureDefinitionId();
                entrustTypeEnum = svc.getEntrustTypeEnum();
            }
        }
        return this.matchesSurgeryApply(categoryEnum, procedureDefinitionId, entrustTypeEnum);
    }

    /**
     * 骨架行是否挂靠术式的术前嘱托。
     *
     * @param row           骨架行
     * @param svcDetailById 诊嘱明细；可空
     * @return true=术前嘱托
     */
    public boolean matchesSkeletonSurgeryLinkedEntrust(
        InpatientOrderListSkeleton row,
        Map<Long, ServiceRequestListModel> svcDetailById) {
        if (row == null || !ReadModelOrderTypeConstants.SERVICE_REQUEST.equals(row.getOrderType())) {
            return false;
        }
        String categoryEnum = row.getCategoryEnum();
        String basedOnTable = row.getBasedOnTable();
        Long basedOnId = row.getBasedOnId();
        if (svcDetailById != null && row.getOrderId() != null) {
            ServiceRequestListModel svc = svcDetailById.get(row.getOrderId());
            if (svc != null) {
                if (categoryEnum == null || categoryEnum.isBlank()) {
                    categoryEnum = svc.getCategoryEnum();
                }
                if (StringUtils.isEmpty(basedOnTable)) {
                    basedOnTable = svc.getBasedOnTable();
                }
                if (basedOnId == null) {
                    basedOnId = svc.getBasedOnId();
                }
            }
        }
        return this.matchesSurgeryLinkedEntrust(categoryEnum, basedOnTable, basedOnId, svcDetailById);
    }

    /**
     * 是否挂靠术式的术前嘱托（手术申请开立，非普通嘱托）。
     *
     * <p><strong>分界硬规则</strong>（禁止与普通嘱托混淆）：
     * <ul>
     *   <li>术前嘱托：类目 52 + {@code based_on_table=wkf_service_request} + {@code based_on_id} 非空
     *       且父行确为术式（24 / PD）；属手术开关，不属「嘱托」筛选。</li>
     *   <li>普通嘱托：类目 52 且 {@code based_on_id} 为空；属「嘱托」筛选，永不进手术开关。</li>
     * </ul>
     * 父行明细缺失时：仅当 basedOn 指向服务申请表才按手麻唯一主子启发式认术前嘱托；
     * {@code based_on_id} 为空的普通嘱托在方法入口已排除。</p>
     *
     * @param categoryEnum  诊疗类目
     * @param basedOnTable  based_on 表名
     * @param basedOnId     based_on 主键
     * @param svcDetailById 诊嘱明细（校验父行是否术式）；可空则启发式
     * @return true=手术申请术前嘱托；false=普通嘱托或其它
     */
    public boolean matchesSurgeryLinkedEntrust(
        String categoryEnum,
        String basedOnTable,
        Long basedOnId,
        Map<Long, ServiceRequestListModel> svcDetailById) {
        // Gate：普通嘱托 basedOn 为空，此处直接否决，禁止误收入手术范围
        if (basedOnId == null) {
            return false;
        }
        if (categoryEnum == null
            || !ServiceRequestCategoryConstants.SERVICE_CATEGORY_ENTRUST.equals(categoryEnum.trim())) {
            return false;
        }
        if (!TableNameConstants.WKF_SERVICE_REQUEST.equalsIgnoreCase(StringUtils.trimToEmpty(basedOnTable))) {
            return false;
        }
        // Pre：有明细时必须父行确为术式；父行非术式则不是术前嘱托（禁止误收）
        if (svcDetailById != null) {
            ServiceRequestListModel parent = svcDetailById.get(basedOnId);
            if (parent == null) {
                // 父行不在本批：手麻开立唯一 basedOn 主子仍认术前嘱托
                return true;
            }
            return this.matchesSurgeryApply(
                parent.getCategoryEnum(),
                parent.getProcedureDefinitionId(),
                parent.getEntrustTypeEnum());
        }
        // 无明细：类目 52 + basedOn 服务申请 → 术前嘱托（普通嘱托无 basedOn，不会走到此）
        return true;
    }

    /**
     * 是否普通嘱托筛选范围：类目 52、非术前嘱托、非手术嘱托。
     *
     * @param categoryEnum    类目
     * @param basedOnTable    basedOn 表
     * @param basedOnId       basedOn 主键
     * @param entrustTypeEnum 嘱托细分类型
     * @return true=属「嘱托」筛选（自带药/普通）
     */
    public boolean matchesPlainEntrustScope(
        String categoryEnum,
        String basedOnTable,
        Long basedOnId,
        String entrustTypeEnum) {
        if (categoryEnum == null
            || !ServiceRequestCategoryConstants.SERVICE_CATEGORY_ENTRUST.equals(categoryEnum.trim())) {
            return false;
        }
        // 手术嘱托进手术筛选，不进「嘱托」
        if (EntrustTypeConstants.SURGERY.equals(StringUtils.trimToNull(entrustTypeEnum))) {
            return false;
        }
        // 术前嘱托（basedOn 术式）进手术筛选
        if (basedOnId != null
            && TableNameConstants.WKF_SERVICE_REQUEST.equalsIgnoreCase(StringUtils.trimToEmpty(basedOnTable))) {
            return false;
        }
        return true;
    }

    /**
     * 解析诊疗 based_on 是否锚定服务申请；是则返回父 SR 主键。
     *
     * @param basedOnTable based_on 表名
     * @param basedOnId    based_on 主键
     * @return 父 {@code wkf_service_request.id}；非服务申请锚点时 null
     */
    public Long resolveBasedOnServiceRequestId(String basedOnTable, Long basedOnId) {
        if (basedOnId == null) {
            return null;
        }
        if (TableNameConstants.WKF_SERVICE_REQUEST.equalsIgnoreCase(StringUtils.trimToEmpty(basedOnTable))) {
            return basedOnId;
        }
        return null;
    }
}
