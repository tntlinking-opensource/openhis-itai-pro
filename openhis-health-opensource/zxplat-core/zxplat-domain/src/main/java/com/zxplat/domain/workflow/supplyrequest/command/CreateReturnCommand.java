/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.workflow.supplyrequest.command;

import com.zxplat.domain.share.command.BatchCommand;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 创建或修订退库单命令（药房/科室退库主动单、退库入库壳单等，见 {@link com.zxplat.domain.workflow.supplyrequest.service.SupplyRequestDomainService#createReturn}）。
 *
 * <p>凡 {@code typeEnum}/{@code categoryEnum}/{@code sourceTypeEnum}/{@code purposeTypeEnum} 等与库 {@code *_enum} 列对应字段，均为各枚举
 * {@link com.zxplat.domain.share.enums.EnumInterface#getCode()} 持久化字符串（B.10.8.1）。</p>
 *
 * <p>可选 {@link #bootstrapFinalStatusCode} 用于药房/科室退库 agree 后生成退库入库壳单（DM §6.1.5，对偶 §6.1.8 调入壳单）。
 * 壳单行须拷贝下游退库 {@code reason}，并写入 {@code approverId}/{@code approvalTime}（bootstrap AGREE 不走 {@code approvalToAgree}）。</p>
 */
@Getter
@Setter
public class CreateReturnCommand extends BatchCommand<CreateReturnCommand.CreateReturnItemCommand> {

    /** 操作人主键。 */
    private Long operatorId;

    /**
     * 非空时覆盖明细初态为指定终态（如退库入库壳单直接落已同意）；空白则默认待审核。
     */
    private String bootstrapFinalStatusCode;

    /**
     * 退库单行；修订路径首行须带既有 {@code busNo}。
     */
    @Getter
    @Setter
    public static class CreateReturnItemCommand {
        /** 业务单号。 */
        private String busNo;
        /**
         * 来源/关联业务单号。
         *
         * <p>药房/科室主动退库可空（自由选品）；退库入库壳单由领域校验非空。</p>
         */
        private String originalBusNo;
        /** 供应类型持久化码。 */
        private String typeEnum;
        /** 物品来源表。 */
        private String itemTable;
        /** 物品定义主键。 */
        private Long itemId;
        /** 数量。 */
        private BigDecimal itemQuantity;
        /** 计量单位编码。 */
        private String unitCode;
        /** 供应类别持久化码。 */
        private String categoryEnum;
        /** 源位置类型持久化码。 */
        private String sourceTypeEnum;
        /** 源位置主键。 */
        private Long sourceLocationId;
        /**
         * 源货位主键；源库房可空；未启用货位须为空，已启用时可空（挂库房级）或填该库启用态货位。
         *
         * <p>落库 {@code wkf_supply_request.source_location_store_id}。</p>
         */
        private Long sourceLocationStoreId;
        /** 目标位置类型持久化码。 */
        private String purposeTypeEnum;
        /** 目标位置主键。 */
        private Long purposeLocationId;
        /**
         * 目的货位主键；目的库房可空；未启用货位须为空，已启用时可空（挂库房级）或填该库启用态货位。
         *
         * <p>落库 {@code wkf_supply_request.purpose_location_store_id}。</p>
         */
        private Long purposeLocationStoreId;
        /** 业务发生时间。 */
        private LocalDateTime occurrenceTime;
        /** 申请人主键。 */
        private Long applicantId;
        /** 经手人主键。 */
        private Long practitionerId;
        /** 申请时间。 */
        private LocalDateTime applyTime;
        /** 原因说明。 */
        private String reason;
        /** 供应商主键（库存五元组匹配）。 */
        private Long supplierId;
        /** 批号。 */
        private String lotNumber;
        /** 追溯码。 */
        private String traceNo;
        /** 单价。 */
        private BigDecimal price;
        /** 行总价。 */
        private BigDecimal totalPrice;
        /**
         * 审批人主键（退库入库壳单 bootstrap AGREE 时写入，与下游退库同意人对齐）。
         */
        private Long approverId;
        /**
         * 审批时刻（壳单 bootstrap AGREE 时写入）。
         */
        private LocalDateTime approvalTime;
    }
}
