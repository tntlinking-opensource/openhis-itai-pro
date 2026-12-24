/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.nursestation.orderexecute.mapper;

import com.zxplat.domain.share.product.dto.ProductDefinitionDisplayDto;
import com.zxplat.application.inpatient.nursestation.orderexecute.request.ListNurseStationOrderExecuteForPrintRequest;
import com.zxplat.application.inpatient.nursestation.orderexecute.request.ListNurseStationOrderExecuteRequest;
import com.zxplat.application.inpatient.nursestation.orderexecute.support.NurseStationOrderExecuteListQuery;
import com.zxplat.application.inpatient.nursestation.orderexecute.dto.NurseStationOrderExecuteRowDto;
import com.zxplat.application.inpatient.nursestation.orderexecute.support.NurseStationOrderExecuteListResult;
import com.zxplat.application.inpatient.nursestation.orderexecute.dto.NurseStationOrderExecuteWriteSlotDto;
import com.zxplat.application.inpatient.nursestation.orderexecute.response.CancelSkippedNurseStationOrderSlotsResponse;
import com.zxplat.application.inpatient.nursestation.orderexecute.response.ExecuteNurseStationOrdersResponse;
import com.zxplat.application.inpatient.nursestation.orderexecute.response.ListNurseStationOrderExecuteResponse;
import com.zxplat.application.inpatient.nursestation.orderexecute.response.SkipNurseStationOrderSlotsResponse;
import com.zxplat.domain.administration.chargeitem.command.CreateChargeItemCommand;
import com.zxplat.domain.administration.chargeitem.entity.ChargeItem;
import com.zxplat.domain.administration.chargeitemdefinition.entity.ChargeItemDefinition;
import com.zxplat.domain.clinical.procedure.command.CancelProcedureRecordCommand;
import com.zxplat.domain.clinical.procedure.command.CompleteProcedureRecordCommand;
import com.zxplat.domain.clinical.procedure.command.CreateProcedureRecordCommand;
import com.zxplat.domain.clinical.procedure.command.SkipProcedureRecordCommand;
import com.zxplat.domain.clinical.procedure.command.StartProcedureExecutionCommand;
import com.zxplat.domain.clinical.procedure.queries.model.ProcedureRecordQueryModel;
import com.zxplat.domain.medication.medicationdispense.command.GenerateDispenseFromExecutionCommand;
import com.zxplat.domain.administration.encounter.queries.InpatientEncounterPageQuery;
import com.zxplat.application.shared.advice.InpatientOrderListSkeleton;
import com.zxplat.domain.workflow.devicedispense.command.GenerateDeviceDispenseFromTemporaryPathCommand;
import com.zxplat.domain.workflow.devicerequest.command.CreateExecutedDeviceOrderCommand;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 住院护士站医嘱执行 Request/Command/Response 映射（AS-IP-NUR-004）。
 *
 * <p>禁止承载业务流程判断；Tab/长临解析与 Tab 槽位收窄辅助在本接口声明。</p>
 */
public interface NurseStationOrderExecuteMapper {

    /**
     * IF-IP-EXE-01：医嘱执行页列表查询映射（不含打印专用区间字段）。
     *
     * @param request 医嘱执行列表请求
     * @return Loader 读查询
     */
    NurseStationOrderExecuteListQuery toListQuery(ListNurseStationOrderExecuteRequest request);

    /**
     * 打印中心医嘱执行列表查询映射（含计划点下界与开嘱日区间）。
     *
     * @param request 打印中心列表请求
     * @return Loader 读查询
     */
    NurseStationOrderExecuteListQuery toListQueryForPrint(ListNurseStationOrderExecuteForPrintRequest request);

    ListNurseStationOrderExecuteResponse toListResponse(NurseStationOrderExecuteListResult result);

    /**
     * 可见性查询入参：多选就诊 + 管理病区收窄（BR-IP-EXE-001 / BR-IP-NUR-003）。
     *
     * @param encounterIds   请求就诊主键列表；调用方保证非空
     * @param managedWardIds 登录者管理病区；可空
     * @return 住院信息读模型查询入参
     */
    InpatientEncounterPageQuery toInpatientEncounterPageQuery(List<Long> encounterIds, List<Long> managedWardIds);

    /**
     * therapyType → TherapyType code；all 返回 null。
     *
     * @param therapyType all / long / temp；可空视为 all
     * @return 长临 code；all 时为 null
     */
    String resolveTherapyEnum(String therapyType);

    /**
     * 按 executeTab 收窄槽位：医嘱展示字段不变，仅当前 Tab 对应类别保留
     * planTime ∈ [planTimeFrom, deadline] 的计划点（BR-IP-EXE-010）；下界可空。
     *
     * @param row                已装配四类槽位的医嘱行；原地改写槽位字段
     * @param executeTab         pending / executed / skipped / cancelled
     * @param executionDeadline  截止时间
     * @param planTimeFrom       计划点下界（含）；可空
     */
    void applyExecuteTabSlotFilter(
        NurseStationOrderExecuteRowDto row,
        String executeTab,
        LocalDateTime executionDeadline,
        LocalDateTime planTimeFrom);

    /**
     * 批量执行成功响应。
     *
     * @param processedCount 成功槽位数
     * @param warnings       软提示文案（BR-IP-EXE-034）；可空，映射为空列表
     * @return 响应 DTO
     */
    ExecuteNurseStationOrdersResponse toExecuteResponse(int processedCount, List<String> warnings);

    /**
     * 批量不执行成功响应。
     *
     * @param processedCount 成功槽位数
     * @return 响应 DTO
     */
    SkipNurseStationOrderSlotsResponse toSkipResponse(int processedCount);

    /**
     * 批量取消不执行成功响应（IF-IP-EXE-05）。
     *
     * @param cancelledSkippedProcedureIds 成功对冲的原 STOPPED 主键
     * @return 响应 DTO
     */
    CancelSkippedNurseStationOrderSlotsResponse toCancelSkippedResponse(
        List<Long> cancelledSkippedProcedureIds);

    /**
     * 净 STOPPED 行 → 创建 CANCEL 对冲 Procedure 命令（IF-IP-EXE-05）。
     *
     * <p>继承 occurrence / org；{@code skipOccurrenceSlotCheck=true}（STOPPED 仍占槽）。</p>
     *
     * @param skippedRow 净 STOPPED 行
     * @param operatorId 操作人
     * @param now        操作时刻
     * @return 创建命令
     */
    CreateProcedureRecordCommand toCreateCancelOffsetProcedureRecordCommand(
        ProcedureRecordQueryModel skippedRow,
        Long operatorId,
        LocalDateTime now);

    /**
     * 构造取消命令（refund_id 指向被对冲 STOPPED/COMPLETED 行）。
     *
     * @param newProcedureId             新 CANCEL 行主键
     * @param statusReasonText           取消原因
     * @param offsetTerminalProcedureId  被对冲终态行主键
     * @param operatorId                 操作人
     * @return 取消命令
     */
    CancelProcedureRecordCommand toCancelProcedureRecordCommand(
        Long newProcedureId,
        String statusReasonText,
        Long offsetTerminalProcedureId,
        Long operatorId);

    /**
     * 写槽位 → 创建 Procedure 命令（BR-IP-EXE-015 skipDuplicate=true）。
     *
     * @param item         写槽位
     * @param requestId    请求主键
     * @param requestTable 请求表
     * @param encounterId  就诊主键
     * @param patientId    患者主键
     * @param categoryEnum 执行类目
     * @param operatorId   操作人
     * @return 创建命令
     */
    CreateProcedureRecordCommand toCreateProcedureRecordCommand(
        NurseStationOrderExecuteWriteSlotDto item,
        Long requestId,
        String requestTable,
        Long encounterId,
        Long patientId,
        String categoryEnum,
        Long operatorId);

    /**
     * 启动 Procedure 执行。
     *
     * @param procedureId 执行记录主键
     * @param operatorId  操作人
     * @return 启动命令
     */
    StartProcedureExecutionCommand toStartProcedureExecutionCommand(Long procedureId, Long operatorId);

    /**
     * 完成 Procedure 执行。
     *
     * @param procedureId  执行记录主键
     * @param operatorId   操作人
     * @param recordedTime 实际执行时刻（{@code actualTime} → {@code recorded_time}）；可空由领域回落
     * @param item         写槽位；手术/麻醉弹窗时携带横表覆盖字段，可空
     * @return 完成命令
     */
    CompleteProcedureRecordCommand toCompleteProcedureRecordCommand(
        Long procedureId, Long operatorId, LocalDateTime recordedTime, NurseStationOrderExecuteWriteSlotDto item);

    /**
     * 登记计划点不执行（BR-IP-EXE-021）。
     *
     * @param item         写槽位
     * @param requestId    请求主键
     * @param requestTable 请求表
     * @param encounterId  就诊主键
     * @param patientId    患者主键
     * @param categoryEnum 执行类目
     * @param operatorId   操作人
     * @param recordedTime 登记时刻
     * @return 不执行命令
     */
    SkipProcedureRecordCommand toSkipProcedureRecordCommand(
        NurseStationOrderExecuteWriteSlotDto item,
        Long requestId,
        String requestTable,
        Long encounterId,
        Long patientId,
        String categoryEnum,
        Long operatorId,
        LocalDateTime recordedTime);

    /**
     * 长期药品执行 → 新建发放单命令。
     *
     * @param medReqId           药品申请主键
     * @param procedureId        执行记录主键
     * @param planTime           计划发药时刻（=频次 planTime；汇总领药时间点逻辑字段）
     * @param locationId         FIFO 库位
     * @param locationStoreId    FIFO 货位（可空=库房级）
     * @param lotNumber          FIFO 批号
     * @param quantity           应发数量（单次量）
     * @param unitCode           单位
     * @param medicationId       药品定义主键
     * @param encounterId        就诊主键
     * @param patientId          患者主键
     * @return 生成发放命令
     */
    GenerateDispenseFromExecutionCommand toGenerateDispenseFromExecutionCommand(
        Long medReqId,
        Long procedureId,
        LocalDateTime planTime,
        Long locationId,
        Long locationStoreId,
        String lotNumber,
        BigDecimal quantity,
        String unitCode,
        Long medicationId,
        Long encounterId,
        Long patientId);

    /**
     * 药/诊嘱执行 → 新建待结算收费明细（generate_source=ORDER_EXECUTE）。
     *
     * @param order         医嘱读模型行
     * @param template      签发侧费用模板行；可空时由 {@code priceLine} 补全定价
     * @param priceLine     销售定价行；模板缺 {@code definitionId} 时必填
     * @param accountId     就诊账户（IF-IP-EXE-02 由前端从患者列表回传）
     * @param procedureId   执行记录主键
     * @param planTime      账单 occurrence 时刻（=频次 planTime；逻辑归并，非展示用实际时分）
     * @param quantity           计价数量
     * @param quantityUnitCode   计价单位 code（药嘱须与 {@code med_medication_request.unit_code} 一致）
     * @param medicationProduct  产品定义读模型（药/诊路径用于比例换算单价）
     * @param dispenseId         关联发放主键；非药嘱可空
     * @param dispenseTable      发放表名；可空
     * @param operatorId         操作人
     * @param orgId              机构主键
     * @return 创建命令
     */
    CreateChargeItemCommand toCreatePlannedChargeItemFromOrderExecutionCommand(
        InpatientOrderListSkeleton order,
        ChargeItem template,
        ChargeItemDefinition priceLine,
        Long accountId,
        Long procedureId,
        LocalDateTime planTime,
        BigDecimal quantity,
        String quantityUnitCode,
        ProductDefinitionDisplayDto medicationProduct,
        Long dispenseId,
        String dispenseTable,
        Long operatorId,
        Long orgId);

    /**
     * 绑定项执行 → 新建待结算收费明细（generate_source=ORDER_EXECUTE；历史兼容）。
     *
     * <p>现行 IF-IP-EXE-02 绑定落费请用 {@link #toCreateNursePricingChargeItemFromBindCommand}。</p>
     *
     * @param patientId     患者主键
     * @param encounterId   就诊主键
     * @param serviceTable  上游服务表
     * @param serviceId     上游服务主键
     * @param productTable  产品表
     * @param productId     产品主键
     * @param priceLine     销售定价行（写入 {@code definitionId} 与金额）
     * @param accountId     就诊账户
     * @param procedureId   执行记录主键
     * @param planTime        计划执行时刻
     * @param quantity        计价数量
     * @param quantityUnitCode 计价单位 code
     * @param productRow      产品定义读模型
     * @param dispenseId      关联发放主键；可空
     * @param dispenseTable   发放表名；可空
     * @param operatorId      操作人
     * @param orgId           机构主键
     * @return 创建命令
     */
    CreateChargeItemCommand toCreatePlannedChargeItemFromBindExecutionCommand(
        Long patientId,
        Long encounterId,
        String serviceTable,
        Long serviceId,
        String productTable,
        Long productId,
        ChargeItemDefinition priceLine,
        Long accountId,
        Long procedureId,
        LocalDateTime planTime,
        BigDecimal quantity,
        String quantityUnitCode,
        ProductDefinitionDisplayDto productRow,
        Long dispenseId,
        String dispenseTable,
        Long operatorId,
        Long orgId);

    /**
     * 执行绑定项 → 护士划价待结算 Charge（generate_source=nurse-pricing，IF-IP-PRC-04 同构）。
     *
     * @param patientId          患者主键
     * @param encounterId        就诊主键
     * @param serviceTable       上游服务表
     * @param serviceId          上游服务主键
     * @param productTable       产品表
     * @param productId          产品主键
     * @param priceLine          销售定价行
     * @param accountId          就诊账户
     * @param procedureId        执行记录主键（诊疗=绑定 Procedure；耗材=主医嘱 Procedure）
     * @param planTime           计划执行时刻（写入 occurrence）
     * @param quantity           计价数量
     * @param quantityUnitCode   计价单位 code
     * @param productRow         产品定义读模型
     * @param dispenseId         关联发放主键；可空
     * @param dispenseTable      发放表名；可空
     * @param operatorId         操作人
     * @param orgId              机构主键
     * @return 创建命令
     */
    CreateChargeItemCommand toCreateNursePricingChargeItemFromBindCommand(
        Long patientId,
        Long encounterId,
        String serviceTable,
        Long serviceId,
        String productTable,
        Long productId,
        ChargeItemDefinition priceLine,
        Long accountId,
        Long procedureId,
        LocalDateTime planTime,
        BigDecimal quantity,
        String quantityUnitCode,
        ProductDefinitionDisplayDto productRow,
        Long dispenseId,
        String dispenseTable,
        Long operatorId,
        Long orgId);

    /**
     * 绑定耗材执行 → 生成已完成 DeviceRequest 命令（generate_source=nurse-pricing）。
     *
     * @param deviceDefId     耗材定义主键
     * @param quantity        数量
     * @param unitCode        单位
     * @param performLocation 发放库房
     * @param encounterId     就诊主键
     * @param patientId       患者主键
     * @param basedOnTable    主医嘱来源表
     * @param basedOnId       主医嘱来源主键
     * @param packageId       组套标识（可与主药嘱 package_id 对齐；可空）
     * @param operatorId      操作人
     * @return 创建命令
     */
    CreateExecutedDeviceOrderCommand toCreateExecutedDeviceOrderCommand(
        Long deviceDefId,
        BigDecimal quantity,
        String unitCode,
        Long performLocation,
        Long encounterId,
        Long patientId,
        String basedOnTable,
        Long basedOnId,
        Long packageId,
        Long operatorId);

    /**
     * 绑定耗材执行 → 临时路径草稿发放单命令。
     *
     * @param deviceReqId  耗材请求主键
     * @param deviceDefId  耗材定义主键
     * @param encounterId  就诊主键
     * @param patientId    患者主键
     * @param quantity     数量
     * @param unitCode     单位
     * @param limitTime    时限；可空
     * @param operatorId   操作人
     * @return 生成命令
     */
    GenerateDeviceDispenseFromTemporaryPathCommand toGenerateDeviceDispenseFromTemporaryPathCommand(
        Long deviceReqId,
        Long deviceDefId,
        Long encounterId,
        Long patientId,
        BigDecimal quantity,
        String unitCode,
        LocalDateTime limitTime,
        Long operatorId);

}
