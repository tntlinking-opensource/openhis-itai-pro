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
 * 创建货位分配执行单命令（见
 * {@link com.zxplat.domain.workflow.supplyrequest.service.SupplyRequestDomainService#createLocationAllocation}）。
 *
 * <p>扁平行：{@code sourceLocationId}={@code purposeLocationId} 为本库房；源货位
 * {@code sourceLocationStoreId} 可空（库房级，选库存带回）；目的货位 {@code purposeLocationStoreId}
 * 可空（回库房级）；两端货位不得相同（含皆空）；{@code itemQuantity} 为分配量（拆零，&gt;0）。</p>
 *
 * <p>修订：首行 {@code busNo} 非空时同号全量软删重插，不发 Created 事件。</p>
 *
 * <p>枚举语义字段为持久化 {@code getCode()}（B.10.8.1）；同意后由应用层
 * {@code createTransferDelivery} + 库存源减目增。</p>
 */
@Getter
@Setter
public class CreateLocationAllocationCommand
    extends BatchCommand<CreateLocationAllocationCommand.CreateLocationAllocationItemCommand> {

    /** 操作人主键。 */
    private Long operatorId;

    /**
     * 货位分配明细行（同库双端点：源/目库房同值，源/目货位可空且不同）。
     */
    @Getter
    @Setter
    public static class CreateLocationAllocationItemCommand {
        /** 业务单号；修订时首行必填既有单号，新建时留空由领域生成。 */
        private String busNo;
        /** 供应类型持久化码（{@link com.zxplat.domain.share.enums.SupplyType} 货位分配类）。 */
        private String typeEnum;
        /** 物品来源表。 */
        private String itemTable;
        /** 物品定义主键。 */
        private Long itemId;
        /** 分配数量（拆零，必须 &gt;0）。 */
        private BigDecimal itemQuantity;
        /** 计量单位编码（操作/展示单位）。 */
        private String unitCode;
        /** 供应类别持久化码。 */
        private String categoryEnum;
        /** 源库房位置类型持久化码；须与目的侧一致。 */
        private String sourceTypeEnum;
        /** 源库房位置主键；须等于 {@link #purposeLocationId}。 */
        private Long sourceLocationId;
        /**
         * 源货位主键；可空=挂库房级存量；由选库存带回，禁止手改语义。
         *
         * <p>落库 {@code wkf_supply_request.source_location_store_id}。</p>
         */
        private Long sourceLocationStoreId;
        /** 目的库房位置类型持久化码；须与源侧一致。 */
        private String purposeTypeEnum;
        /** 目的库房位置主键；须等于 {@link #sourceLocationId}。 */
        private Long purposeLocationId;
        /**
         * 目的货位主键；可空=放回库房级；用户填写。
         *
         * <p>落库 {@code wkf_supply_request.purpose_location_store_id}；不得与源货位相同（含皆空）。</p>
         */
        private Long purposeLocationStoreId;
        /** 批号（与源库存自然键一致）。 */
        private String lotNumber;
        /** 供应商主键（与源库存自然键一致；可空）。 */
        private Long supplierId;
        /** 业务发生时间。 */
        private LocalDateTime occurrenceTime;
        /** 申请人主键。 */
        private Long applicantId;
        /** 经手人主键。 */
        private Long practitionerId;
        /** 申请时间（草稿可空；提交时写入）。 */
        private LocalDateTime applyTime;
        /** 原因说明。 */
        private String reason;
        /** 行备注（库列 {@code remake}）。 */
        private String remake;
        /**
         * 单价（包装进价）；落库前由 {@code SupplyRequestWritePricingSupport#applyLocationAllocationCommand}
         * 按批号 {@code LOT_NUMBER_COST} 重写（BR-SR-023），勿信任前端原值。
         */
        private BigDecimal price;
        /**
         * 行金额；落库前按拆零量 × 批号进价重算（BR-MON-001 / BR-INV-DTL-007），供单据详情报表展示。
         */
        private BigDecimal totalPrice;
        /** 生产日期（可选，对齐库存批号）。 */
        private LocalDateTime startTime;
        /** 有效期（可选，对齐库存批号）。 */
        private LocalDateTime endTime;
        /** 追溯码逗号串（可选）。 */
        private String traceNo;
    }
}
