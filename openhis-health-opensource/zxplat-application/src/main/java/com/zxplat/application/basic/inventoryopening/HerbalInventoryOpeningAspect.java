/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.basic.inventoryopening;

import com.zxplat.application.inventory.warehouse.inboundreceipt.HerbalInboundReceiptSupport;
import com.zxplat.application.basic.inventoryopening.request.AgreeInventoryOpeningRequest;
import lombok.RequiredArgsConstructor;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * 产品库存期初 AOP：同意后按品规 {@code default_markup_rate} 抬批号售价（与进货同源）。
 *
 * <p>切 health {@code BasicInventoryOpeningAppService#agreeInventoryOpening}；加价实现复用
 * {@link HerbalInboundReceiptSupport}。空或 ≤1 不加价；无写死 ×1.25。
 * 院点「不加价清单」等可用更小 {@code @Order} 覆盖售价。</p>
 */
@Aspect
@Component
@Order(1000)
@RequiredArgsConstructor
public class HerbalInventoryOpeningAspect {

    private final HerbalInboundReceiptSupport inboundReceiptSupport;

    /**
     * IF-BAS-INV-OPN-08：同意期初成功后，按品规默认加价倍率抬批号售价并写审计单。
     *
     * @param joinPoint 切入点；首参为 {@link AgreeInventoryOpeningRequest}；核心方法返回 void
     * @return {@code null}（核心为 void）
     * @throws Throwable 核心或产品加价/审计异常
     */
    @Around("execution(* com.zxplat.application.basic.inventoryopening.service"
            + ".BasicInventoryOpeningAppService.agreeInventoryOpening(..))")
    public Object aroundAgreeInventoryOpening(ProceedingJoinPoint joinPoint) throws Throwable {
        AgreeInventoryOpeningRequest request = (AgreeInventoryOpeningRequest) joinPoint.getArgs()[0];
        // Cmd：先跑核心同意（含批号 COST=PRICE=进价）
        Object result = joinPoint.proceed();
        // Asm：核心成功后，按品规 default_markup_rate 抬批号售价并落审计（失败则同事务回滚同意）
        if (request != null && request.getBusNo() != null) {
            inboundReceiptSupport.applyHerbalLotSaleMarkupAfterAgreeByBusNo(request.getBusNo());
        }
        return result;
    }
}
