/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.framework.tenant.application;

import com.zxplat.framework.core.application.dto.PagedResult;
import com.zxplat.framework.core.application.exception.EntityNotFoundException;
import com.zxplat.framework.core.application.exception.ValidationException;
import com.zxplat.framework.core.application.session.CurrentOperatorResolver;
import com.zxplat.framework.core.application.util.PageRequestUtils;
import com.zxplat.framework.core.infrastructure.multitenancy.PlatformTenantAccessPolicy;
import com.zxplat.framework.core.infrastructure.permission.RequirePermission;
import com.zxplat.framework.identity.domain.User;
import com.zxplat.framework.identity.domain.UserTenant;
import com.zxplat.framework.identity.infrastructure.repository.UserRepository;
import com.zxplat.framework.identity.infrastructure.repository.UserTenantRepository;
import com.zxplat.framework.tenant.application.dto.AssignTenantAdminRequest;
import com.zxplat.framework.tenant.application.dto.CreateTenantRequest;
import com.zxplat.framework.tenant.application.dto.TenantDto;
import com.zxplat.framework.tenant.application.dto.TenantQueryRequest;
import com.zxplat.framework.tenant.application.dto.UpdateTenantRequest;
import com.zxplat.framework.tenant.domain.Tenant;
import com.zxplat.framework.tenant.infrastructure.repository.TenantRepository;
import jakarta.persistence.criteria.Predicate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

/**
 * 租户应用服务：平台 admin 维护租户目录；不另设租户管理员列（成员关系见 {@link UserTenant}）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TenantAppService {

    private final TenantRepository tenantRepository;
    private final UserRepository userRepository;
    private final UserTenantRepository userTenantRepository;
    private final CurrentOperatorResolver currentOperatorResolver;
    private final Optional<PlatformTenantAccessPolicy> platformTenantAccessPolicy;

    @RequirePermission("Navigation.TenantManagement")
    public TenantDto getById(Long id) {
        assertCanViewTenant(id);
        Tenant tenant = tenantRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("租户", id));
        return toDto(tenant);
    }

    @RequirePermission("Navigation.TenantManagement")
    public TenantDto getByCode(String code) {
        Tenant tenant = tenantRepository.findByCode(code)
                .orElseThrow(() -> new EntityNotFoundException(String.format("租户 (代码: %s) 不存在", code)));
        assertCanViewTenant(tenant.getId());
        return toDto(tenant);
    }

    @RequirePermission("Navigation.TenantManagement")
    public PagedResult<TenantDto> getList(TenantQueryRequest request) {
        Specification<Tenant> spec = buildSpecification(request);
        PageRequest pageRequest = PageRequestUtils.createDefault(request.getPageNo(), request.getPageSize());

        Page<Tenant> page = tenantRepository.findAll(spec, pageRequest);
        List<TenantDto> content = page.getContent().stream().map(this::toDto).toList();
        return PagedResult.of(content, page.getTotalElements(), page.getNumber() + 1, page.getSize());
    }

    @RequirePermission("Navigation.TenantManagement")
    public TenantDto create(CreateTenantRequest request) {
        assertCanMaintainTenantCatalog();
        if (tenantRepository.existsByCode(request.getCode())) {
            throw new ValidationException("租户代码已存在: " + request.getCode());
        }
        if (tenantRepository.existsByName(request.getName())) {
            throw new ValidationException("租户名称已存在: " + request.getName());
        }

        Tenant tenant = new Tenant();
        tenant.setName(request.getName());
        tenant.setCode(request.getCode());
        tenant.setDescription(request.getDescription());
        tenant.setIsActive(request.getIsActive() != null ? request.getIsActive() : true);
        tenant.setExtraProperties(request.getExtraProperties());
        tenant = tenantRepository.save(tenant);

        // 兼容旧入参：若带了用户 id，仅确保其成为租户成员，不设管理员标记
        if (request.getAdminUserId() != null && request.getAdminUserId() > 0L) {
            ensureTenantMembership(request.getAdminUserId(), tenant.getId());
        }

        log.info("Created tenant: {} ({})", tenant.getId(), tenant.getCode());
        return toDto(tenant);
    }

    @RequirePermission("Navigation.TenantManagement")
    public TenantDto update(Long id, UpdateTenantRequest request) {
        assertCanMaintainTenantCatalog();
        Tenant tenant = tenantRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("租户", id));

        if (request.getName() != null) {
            tenantRepository.findAll().stream()
                    .filter(t -> t.getName().equals(request.getName()) && !t.getId().equals(id))
                    .findFirst()
                    .ifPresent(t -> {
                        throw new ValidationException("租户名称已被其他租户使用");
                    });
            tenant.setName(request.getName());
        }

        if (request.getDescription() != null) {
            tenant.setDescription(request.getDescription());
        }

        if (request.getIsActive() != null) {
            tenant.setIsActive(request.getIsActive());
        }

        if (request.getExtraProperties() != null) {
            tenant.setExtraProperties(request.getExtraProperties());
        }

        // 兼容旧入参：>0 仅绑定成员；≤0 忽略（不再有「清空管理员」语义）
        if (request.getAdminUserId() != null && request.getAdminUserId() > 0L) {
            ensureTenantMembership(request.getAdminUserId(), id);
        }

        tenant = tenantRepository.save(tenant);
        log.info("Updated tenant: {} ({})", tenant.getId(), tenant.getCode());
        return toDto(tenant);
    }

    /**
     * 兼容旧 IF：将用户绑定为租户成员（不再维护「租户管理员」专用字段）。
     *
     * @param request 租户与用户；adminUserId 空或 ≤0 时仅返回租户信息
     * @return 租户 DTO
     */
    @RequirePermission("Navigation.TenantManagement")
    public TenantDto assignAdmin(AssignTenantAdminRequest request) {
        assertCanMaintainTenantCatalog();
        if (request == null || request.getTenantId() == null) {
            throw new ValidationException("租户ID不能为空");
        }
        Tenant tenant = tenantRepository.findById(request.getTenantId())
                .orElseThrow(() -> new EntityNotFoundException("租户", request.getTenantId()));

        if (request.getAdminUserId() != null && request.getAdminUserId() > 0L) {
            ensureTenantMembership(request.getAdminUserId(), tenant.getId());
            log.info("Bound user to tenant (compat assignAdmin): tenantId={}, userId={}",
                    tenant.getId(), request.getAdminUserId());
        }
        return toDto(tenant);
    }

    @RequirePermission("Navigation.TenantManagement")
    public void delete(Long id) {
        assertCanMaintainTenantCatalog();
        Tenant tenant = tenantRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("租户", id));

        tenant.setIsDeleted(true);
        tenant.setDeletedAt(LocalDateTime.now());

        Long currentUserId = currentOperatorResolver.findOperatorIdOrNull();
        if (currentUserId != null) {
            tenant.setDeletedBy(currentUserId);
        }

        tenantRepository.save(tenant);
        log.info("Deleted tenant: {} ({})", tenant.getId(), tenant.getCode());
    }

    @RequirePermission("Navigation.TenantManagement")
    public void enable(Long id) {
        assertCanMaintainTenantCatalog();
        Tenant tenant = tenantRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("租户", id));
        tenant.setIsActive(true);
        tenantRepository.save(tenant);
        log.info("Enabled tenant: {} ({})", tenant.getId(), tenant.getCode());
    }

    @RequirePermission("Navigation.TenantManagement")
    public void disable(Long id) {
        assertCanMaintainTenantCatalog();
        Tenant tenant = tenantRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("租户", id));
        tenant.setIsActive(false);
        tenantRepository.save(tenant);
        log.info("Disabled tenant: {} ({})", tenant.getId(), tenant.getCode());
    }

    /**
     * 确保用户属于租户：缺失则新建，软删则恢复。
     *
     * @param userId 用户
     * @param tenantId 租户
     */
    private void ensureTenantMembership(Long userId, Long tenantId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new EntityNotFoundException("用户", userId));
        if (Boolean.TRUE.equals(user.getIsDeleted())) {
            throw new ValidationException("用户已删除，不能绑定到租户");
        }

        UserTenant existing = userTenantRepository.findByUserIdAndTenantId(userId, tenantId);
        if (existing == null) {
            UserTenant link = new UserTenant();
            link.setUserId(userId);
            link.setTenantId(tenantId);
            userTenantRepository.save(link);
            return;
        }
        if (Boolean.TRUE.equals(existing.getIsDeleted())) {
            existing.setIsDeleted(false);
            existing.setDeletedAt(null);
            existing.setDeletedBy(null);
            userTenantRepository.save(existing);
        }
    }

    private Specification<Tenant> buildSpecification(TenantQueryRequest request) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (request.getKeyword() != null && !request.getKeyword().trim().isEmpty()) {
                String keyword = "%" + request.getKeyword().trim() + "%";
                Predicate nameLike = cb.like(root.get("name"), keyword);
                Predicate codeLike = cb.like(root.get("code"), keyword);
                predicates.add(cb.or(nameLike, codeLike));
            }

            if (request.getCode() != null && !request.getCode().trim().isEmpty()) {
                predicates.add(cb.equal(root.get("code"), request.getCode().trim()));
            }

            if (request.getIsActive() != null) {
                predicates.add(cb.equal(root.get("isActive"), request.getIsActive()));
            }

            predicates.add(cb.equal(root.get("isDeleted"), false));

            List<Long> visibleTenantIds = resolveVisibleTenantIds();
            if (visibleTenantIds != null) {
                if (visibleTenantIds.isEmpty()) {
                    predicates.add(cb.disjunction());
                } else {
                    predicates.add(root.get("id").in(visibleTenantIds));
                }
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    private void assertCanViewTenant(Long tenantId) {
        platformTenantAccessPolicy.ifPresent(policy -> {
            Long userId = currentOperatorResolver.findOperatorIdOrNull();
            if (policy.isPlatformAdmin(userId)) {
                return;
            }
            policy.assertCanManageTenant(userId, tenantId);
        });
    }

    private void assertCanMaintainTenantCatalog() {
        platformTenantAccessPolicy.ifPresent(policy ->
            policy.assertCanMaintainTenantCatalog(currentOperatorResolver.findOperatorIdOrNull()));
    }

    private List<Long> resolveVisibleTenantIds() {
        if (platformTenantAccessPolicy.isEmpty()) {
            return null;
        }
        return platformTenantAccessPolicy.get().resolveVisibleTenantIds(currentOperatorResolver.findOperatorIdOrNull());
    }

    /**
     * 租户实体转 DTO（不再回填「租户管理员」）。
     *
     * @param tenant 租户实体
     * @return DTO
     */
    private TenantDto toDto(Tenant tenant) {
        TenantDto dto = new TenantDto();
        BeanUtils.copyProperties(tenant, dto);
        dto.setAdminUserId(null);
        dto.setAdminDisplayName(null);
        return dto;
    }
}
