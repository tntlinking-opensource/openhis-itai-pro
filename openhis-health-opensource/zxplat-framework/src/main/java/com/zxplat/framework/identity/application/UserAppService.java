/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.framework.identity.application;

import static com.zxplat.framework.core.application.util.StringUtils.trimToNull;

import com.zxplat.framework.core.application.IUserIdsByVisitingOrganizationQuery;
import com.zxplat.framework.core.application.dto.PagedResult;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.application.exception.EntityNotFoundException;
import com.zxplat.framework.core.application.exception.ValidationException;
import com.zxplat.framework.core.application.session.CurrentOperatorResolver;
import com.zxplat.framework.core.application.util.PageRequestUtils;
import com.zxplat.framework.core.application.util.SpecificationUtils;
import com.zxplat.framework.core.domain.event.IDomainEventPublisher;
import com.zxplat.framework.core.infrastructure.multitenancy.TenantUtils;
import com.zxplat.framework.core.infrastructure.permission.RequirePermission;
import com.zxplat.framework.identity.application.dto.*;
import com.zxplat.framework.identity.application.support.UserPasswordResetSupport;
import com.zxplat.framework.identity.domain.Role;
import com.zxplat.framework.identity.domain.User;
import com.zxplat.framework.identity.domain.UserClaim;
import com.zxplat.framework.identity.domain.UserRole;
import com.zxplat.framework.identity.domain.UserTenant;
import com.zxplat.framework.identity.domain.event.UserDeletedEvent;
import com.zxplat.framework.identity.infrastructure.repository.RoleRepository;
import com.zxplat.framework.identity.infrastructure.repository.UserClaimRepository;
import com.zxplat.framework.identity.infrastructure.repository.UserRepository;
import com.zxplat.framework.identity.infrastructure.repository.UserRoleRepository;
import com.zxplat.framework.identity.infrastructure.repository.UserTenantRepository;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 用户应用服务
 */
@Service
public class UserAppService {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private UserRoleRepository userRoleRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private UserClaimRepository userClaimRepository;

    @Autowired
    private CurrentOperatorResolver currentOperatorResolver;

    @Autowired
    private UserTenantRepository userTenantRepository;

    @Autowired
    private IDomainEventPublisher domainEventPublisher;

    /**
     * 按出诊科室解析用户主键（health 装配；纯 identity 进程可缺省）。
     */
    @Autowired
    private ObjectProvider<IUserIdsByVisitingOrganizationQuery> userIdsByVisitingOrganizationQuery;

    @Autowired
    private UserPasswordResetSupport userPasswordResetSupport;

    /**
     * 判断平台用户是否存在（含软删过滤前的存在性由仓储过滤器决定）。
     */
    public boolean existsById(Long id) {
        return id != null && userRepository.existsById(id);
    }

    /**
     * 根据ID获取用户
     */
    public UserDto getById(IdRequest request) {
        if (request.getId() == null) {
            throw new ValidationException("用户ID不能为空");
        }

        User user = userRepository.findById(request.getId())
                .orElseThrow(() -> new EntityNotFoundException("用户", request.getId()));
        return toDto(user);
    }

    /**
     * 分页查询用户（关键词、启用/锁定、角色、出诊科室可组合）。
     *
     * @param request 分页与筛选条件；{@code organizationId} 有值时只保留该科室出诊医生账号
     * @return 用户分页结果
     */
    public PagedResult<UserDto> getList(UserQueryRequest request) {
        // Gate：分页窗口由 PageRequestUtils 约束；科室筛选缺 Port 时拒绝，避免悄悄返回未过滤全集
        // Pre：按关键词/状态/角色/出诊科室组装 Specification
        Specification<User> spec = buildSpecification(request);
        var pageRequest = PageRequestUtils.createDefault(
                request.getPageNo(),
                request.getPageSize()
        );

        Page<User> page = userRepository.findAll(spec, pageRequest);
        // Asm：实体映射为用户列表 DTO，并批量回填 roleNames（避免前端 N+1 getRoles）
        Page<UserDto> dtoPage = page.map(this::toDto);
        this.enrichRoleNames(dtoPage.getContent());
        return PagedResult.fromPage(dtoPage);
    }

    /**
     * 为本页用户批量回填 {@link UserDto#getRoleNames()}（顿号拼接展示名）。
     *
     * @param users 当前页 DTO；可空
     */
    private void enrichRoleNames(List<UserDto> users) {
        if (users == null || users.isEmpty()) {
            return;
        }
        List<Long> userIds = users.stream()
            .map(UserDto::getId)
            .filter(Objects::nonNull)
            .distinct()
            .toList();
        if (userIds.isEmpty()) {
            return;
        }
        List<UserRole> links = userRoleRepository.findByUserIdIn(userIds);
        Map<Long, List<Long>> roleIdsByUser = new HashMap<>();
        Set<Long> allRoleIds = new HashSet<>();
        for (UserRole link : links) {
            if (link == null || Boolean.TRUE.equals(link.getIsDeleted()) || link.getUserId() == null
                || link.getRoleId() == null) {
                continue;
            }
            roleIdsByUser.computeIfAbsent(link.getUserId(), ignored -> new ArrayList<>()).add(link.getRoleId());
            allRoleIds.add(link.getRoleId());
        }
        Map<Long, String> roleLabelById = new HashMap<>();
        if (!allRoleIds.isEmpty()) {
            for (Role role : roleRepository.findAllById(allRoleIds)) {
                if (role == null || role.getId() == null) {
                    continue;
                }
                String label = trimToNull(role.getDisplayName());
                if (label == null) {
                    label = trimToNull(role.getName());
                }
                if (label != null) {
                    roleLabelById.put(role.getId(), label);
                }
            }
        }
        for (UserDto user : users) {
            if (user == null || user.getId() == null) {
                continue;
            }
            List<Long> roleIds = roleIdsByUser.getOrDefault(user.getId(), List.of());
            if (roleIds.isEmpty()) {
                user.setRoleNames(null);
                continue;
            }
            String joined = roleIds.stream()
                .map(roleLabelById::get)
                .filter(Objects::nonNull)
                .distinct()
                .collect(Collectors.joining("、"));
            user.setRoleNames(joined.isEmpty() ? null : joined);
        }
    }

    /**
     * 创建用户
     */
    public UserDto create(CreateUserRequest request) {
        if (request.getUserName() == null || request.getUserName().trim().isEmpty()) {
            throw new ValidationException("用户名不能为空");
        }
        String userName = request.getUserName().trim();
        assertActiveUserNameAvailable(userName, null);
        assertActiveEmailAvailable(request.getEmail(), null);

        User user = new User();
        user.setUserName(userName);
        user.setName(request.getName());
        user.setSurname(request.getSurname());
        user.setEmail(trimToNull(request.getEmail()));
        user.setPhoneNumber(trimToNull(request.getPhoneNumber()));
        user.setPasswordHash(passwordEncoder.encode(request.getPassword()));
        boolean isActive = true;
        if (request.getIsActive() != null) {
            // 请求显式指定启用态；缺省视为启用
            isActive = request.getIsActive();
        }
        user.setIsActive(isActive);
        user.setExtraProperties(request.getExtraProperties());

        user = userRepository.save(user);
        bindUserToCurrentTenant(user.getId());
        return toDto(user);
    }

    /**
     * 将用户绑定到当前登录租户（{@code zxplat_user_tenants}）。
     * <p>无当前租户（宿主上下文）时跳过。</p>
     */
    private void bindUserToCurrentTenant(Long userId) {
        Long tenantId = TenantUtils.getCurrentTenantId();
        if (tenantId == null || userId == null) {
            return;
        }
        UserTenant existing = userTenantRepository.findByUserIdAndTenantId(userId, tenantId);
        if (existing == null) {
            UserTenant userTenant = new UserTenant();
            userTenant.setUserId(userId);
            userTenant.setTenantId(tenantId);
            userTenantRepository.save(userTenant);
            return;
        }
        if (Boolean.TRUE.equals(existing.getIsDeleted())) {
            existing.setIsDeleted(false);
            existing.setDeletedAt(null);
            existing.setDeletedBy(null);
            userTenantRepository.save(existing);
        }
    }

    /**
     * 更新用户
     */
    public UserDto update(Long id, UpdateUserRequest request) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("用户", id));

        if (request.getName() != null) {
            user.setName(request.getName());
        }

        if (request.getSurname() != null) {
            user.setSurname(request.getSurname());
        }

        if (request.getEmail() != null) {
            assertActiveEmailAvailable(request.getEmail(), id);
            user.setEmail(trimToNull(request.getEmail()));
        }

        if (request.getPhoneNumber() != null) {
            user.setPhoneNumber(trimToNull(request.getPhoneNumber()));
        }

        if (request.getIsActive() != null) {
            user.setIsActive(request.getIsActive());
        }

        if (request.getExtraProperties() != null) {
            user.setExtraProperties(request.getExtraProperties());
        }

        user = userRepository.save(user);
        return toDto(user);
    }

    /**
     * 删除用户（软删除）；发布 {@link UserDeletedEvent} 供 health 联动注销医务人员。
     */
    @Transactional
    public void delete(DeleteUserRequest request) {
        if (request.getId() == null) {
            throw new ValidationException("用户ID不能为空");
        }

        User user = userRepository.findById(request.getId())
                .orElseThrow(() -> new EntityNotFoundException("用户", request.getId()));

        // 保护：平台内置运维账号不能被删除
        if (RolePlatformConstants.ADMIN_USERNAME.equalsIgnoreCase(user.getUserName())) {
            throw new BusinessException("系统管理员账户不能被删除");
        }

        // 软删除：设置删除标记，而不是调用repository.delete()
        user.setIsDeleted(true);
        user.setDeletedAt(java.time.LocalDateTime.now());

        // 设置删除人
        Long currentUserId = currentOperatorResolver.findOperatorIdOrNull();
        if (currentUserId != null) {
            user.setDeletedBy(currentUserId);
        }

        userRepository.save(user);  // 保存更新（软删除）
        // Cmd：用户软删时同步软删登录角色绑定，避免残留 zxplat_user_roles
        this.softDeleteUserRoles(user.getId());
        // Event：发布 UserDeletedEvent，health 联动 retire 绑定 adm_practitioner / adm_pr_assign
        domainEventPublisher.publish(new UserDeletedEvent(user.getId(), currentUserId));
    }

    /**
     * 软删指定用户全部有效 {@code zxplat_user_roles} 行。
     *
     * @param userId 用户主键
     */
    private void softDeleteUserRoles(Long userId) {
        if (userId == null) {
            return;
        }
        List<UserRole> existingRows = userRoleRepository.findByUserId(userId);
        LocalDateTime deletedAt = LocalDateTime.now();
        for (UserRole row : existingRows) {
            if (row == null || Boolean.TRUE.equals(row.getIsDeleted())) {
                continue;
            }
            row.setIsDeleted(true);
            row.setDeletedAt(deletedAt);
            userRoleRepository.save(row);
        }
    }

    /**
     * 启用用户
     */
    public void enable(IdRequest request) {
        if (request.getId() == null) {
            throw new ValidationException("用户ID不能为空");
        }

        User user = userRepository.findById(request.getId())
                .orElseThrow(() -> new EntityNotFoundException("用户", request.getId()));
        user.setIsActive(true);
        userRepository.save(user);
    }

    /**
     * 禁用用户
     */
    public void disable(IdRequest request) {
        if (request.getId() == null) {
            throw new ValidationException("用户ID不能为空");
        }

        User user = userRepository.findById(request.getId())
                .orElseThrow(() -> new EntityNotFoundException("用户", request.getId()));
        user.setIsActive(false);
        userRepository.save(user);
    }

    /**
     * 锁定用户
     */
    public void lock(IdRequest request) {
        if (request.getId() == null) {
            throw new ValidationException("用户ID不能为空");
        }

        User user = userRepository.findById(request.getId())
                .orElseThrow(() -> new EntityNotFoundException("用户", request.getId()));
        user.setIsLockedOut(true);
        user.setLockoutEnd(LocalDateTime.now().plusMinutes(30));
        userRepository.save(user);
    }

    /**
     * 解锁用户
     */
    public void unlock(IdRequest request) {
        if (request.getId() == null) {
            throw new ValidationException("用户ID不能为空");
        }

        User user = userRepository.findById(request.getId())
                .orElseThrow(() -> new EntityNotFoundException("用户", request.getId()));
        user.setIsLockedOut(false);
        user.setLockoutEnd(null);
        user.setAccessFailedCount(0);
        userRepository.save(user);
    }

    /**
     * 修改密码（用户管理「改密」）。
     * <p>入参与前端 {@code { id, newPassword }} 对齐为单 DTO，避免双简单类型依赖方法参数名绑定；
     * 写哈希后同步解锁，避免「密码已改但仍因锁定无法登录」被误认为改密无效。</p>
     *
     * @param request 用户 ID 与新密码
     */
    /**
     * 权限与用户管理菜单对齐（种子授予 {@code Navigation.UserManagement}，勿用未普遍授权的 Identity.Users.Update）。
     */
    @RequirePermission("Navigation.UserManagement")
    public void changePassword(ResetPasswordRequest request) {
        userPasswordResetSupport.resetPassword(request);
    }

    /**
     * 重置密码：校验入参、更新密码哈希，并清除锁定状态。
     *
     * @param request 用户 ID 与新密码
     */
    @RequirePermission("Navigation.UserManagement")
    public void resetPassword(ResetPasswordRequest request) {
        userPasswordResetSupport.resetPassword(request);
    }

    /**
     * 分配角色
     */
    public void assignRoles(Long id, AssignRolesRequest request) {
        User user = userRepository.findById(id)
            .orElseThrow(() -> new EntityNotFoundException("用户", id));

        List<UserRole> allRoles = userRoleRepository.findAllByUserId(id);

        List<Long> requestedRoleIds = request.getRoleIds();
        if (requestedRoleIds == null) {
            // 未传角色列表视为清空（admin 随后仍会被补全全部角色）
            requestedRoleIds = List.of();
        }
        Set<Long> newRoleIds = new HashSet<>(requestedRoleIds);
        ensureAllRolesForAdminUser(user, newRoleIds);
        Set<Long> satisfiedRoleIds = new HashSet<>();

        for (UserRole existingRole : allRoles) {
            Long roleId = existingRole.getRoleId();

            if (newRoleIds.contains(roleId)) {
                if (Boolean.TRUE.equals(existingRole.getIsDeleted())) {
                    existingRole.setIsDeleted(false);
                    existingRole.setDeletedAt(null);
                    existingRole.setDeletedBy(null);
                    userRoleRepository.save(existingRole);
                }
                satisfiedRoleIds.add(roleId);
            } else if (!Boolean.TRUE.equals(existingRole.getIsDeleted())) {
                existingRole.setIsDeleted(true);
                existingRole.setDeletedAt(LocalDateTime.now());
                userRoleRepository.save(existingRole);
            }
        }

        for (Long roleId : newRoleIds) {
            if (!satisfiedRoleIds.contains(roleId)) {
                UserRole userRole = new UserRole();
                userRole.setUserId(id);
                userRole.setRoleId(roleId);
                userRoleRepository.save(userRole);
            }
        }
    }

    /**
     * 岗位分配追加登录角色：已存在有效绑定时跳过。
     */
    public void addRoleIfAbsent(Long userId, Long roleId) {
        if (userId == null || roleId == null) {
            return;
        }
        userRepository.findById(userId)
            .orElseThrow(() -> new EntityNotFoundException("用户", userId));
        roleRepository.findById(roleId)
            .orElseThrow(() -> new EntityNotFoundException("角色", roleId));

        Optional<UserRole> existing = userRoleRepository.findByUserIdAndRoleId(userId, roleId);
        if (existing.isPresent()) {
            UserRole row = existing.get();
            if (!Boolean.TRUE.equals(row.getIsDeleted())) {
                return;
            }
            row.setIsDeleted(false);
            row.setDeletedAt(null);
            row.setDeletedBy(null);
            userRoleRepository.save(row);
            return;
        }
        UserRole userRole = new UserRole();
        userRole.setUserId(userId);
        userRole.setRoleId(roleId);
        userRoleRepository.save(userRole);
    }

    /**
     * 岗位删除后移除登录角色：仅删除对应 roleId 绑定，不影响其它角色。
     */
    public void removeRoleIfPresent(Long userId, Long roleId) {
        if (userId == null || roleId == null) {
            return;
        }
        User user = userRepository.findById(userId).orElse(null);
        if (isAdminAccount(user)) {
            return;
        }
        List<UserRole> existingRows = userRoleRepository.findByUserId(userId);
        for (UserRole row : existingRows) {
            if (!roleId.equals(row.getRoleId())) {
                continue;
            }
            if (Boolean.TRUE.equals(row.getIsDeleted())) {
                continue;
            }
            row.setIsDeleted(true);
            row.setDeletedAt(LocalDateTime.now());
            userRoleRepository.save(row);
        }
    }

    /**
     * 判定是否为平台 admin 登录账号（用户名 {@code admin}，大小写不敏感）。
     *
     * <p>与角色全量同步、科室/药房运行时超管范围同源判定。</p>
     *
     * @param userId 用户主键；{@code null} 时返回 {@code false}
     * @return {@code true} 表示平台 admin 账号
     */
    public boolean isAdminAccount(Long userId) {
        if (userId == null) {
            return false;
        }
        return userRepository.findById(userId).map(UserAppService::isAdminAccount).orElse(false);
    }

    /**
     * 解析平台内置 admin 用户主键（用户名 {@code admin}，未软删）。
     *
     * <p>供业务人员下拉剔除运维账号时定位绑定医务人员。</p>
     *
     * @return admin 用户主键；不存在或已软删时 {@code null}
     */
    public Long findAdminUserIdOrNull() {
        return userRepository.findByUserName(RolePlatformConstants.ADMIN_USERNAME)
            .filter(user -> !Boolean.TRUE.equals(user.getIsDeleted()))
            .map(User::getId)
            .orElse(null);
    }

    /**
     * 将平台 admin 账号与当前租户下全部有效角色对齐（新建角色、打开用户详情时补偿同步）。
     */
    public void syncAllRolesForAdminUser(Long userId) {
        if (userId == null) {
            return;
        }
        User user = userRepository.findById(userId).orElse(null);
        if (!isAdminAccount(user)) {
            return;
        }
        AssignRolesRequest request = new AssignRolesRequest();
        request.setRoleIds(listAllActiveRoleIds());
        assignRoles(userId, request);
    }

    /**
     * 新建角色后追加至 admin 账号（admin 须拥有全部角色）。
     */
    public void attachRoleToAdminUser(Long roleId) {
        if (roleId == null) {
            return;
        }
        userRepository.findByUserName(RolePlatformConstants.ADMIN_USERNAME)
            .filter(user -> !Boolean.TRUE.equals(user.getIsDeleted()))
            .ifPresent(user -> addRoleIfAbsent(user.getId(), roleId));
    }

    /**
     * 按平台角色主键解析 {@code zxplat_roles.code}；未命中时返回 {@code null}。
     *
     * @param roleId 平台角色主键
     * @return 角色 code 或 null
     */
    public String findRoleCodeById(Long roleId) {
        if (roleId == null) {
            return null;
        }
        return roleRepository.findById(roleId).map(Role::getCode).orElse(null);
    }

    /**
     * 按 {@code zxplat_roles.code} 解析平台角色主键。
     *
     * @param roleCode 平台角色 code，空白时返回 null
     * @return 角色主键或 null
     */
    public Long findRoleIdByCode(String roleCode) {
        if (roleCode == null || roleCode.isBlank()) {
            return null;
        }
        return roleRepository.findByCode(roleCode.trim()).map(Role::getId).orElse(null);
    }

    /**
     * 内置静态角色 code（大写）→ id 映射，供岗位查人收窄等高频路径缓存。
     *
     * @return 不可变映射视图
     */
    public Map<String, Long> findStaticRoleCodeToIdMap() {
        Map<String, Long> map = new HashMap<>();
        for (Role role : roleRepository.findByIsStaticTrueAndIsDeletedFalseOrderByIdAsc()) {
            if (role == null || role.getCode() == null || role.getId() == null) {
                continue;
            }
            map.put(role.getCode().trim().toUpperCase(Locale.ROOT), role.getId());
        }
        return Map.copyOf(map);
    }

    /**
     * 批量解析仍绑定且启用的用户 id（未软删、{@code isActive=true}）。
     *
     * @param userIds 候选用户主键
     * @return 仍有效的用户 id 集合
     */
    public Set<Long> findActiveBoundUserIds(Iterable<Long> userIds) {
        LinkedHashSet<Long> distinct = new LinkedHashSet<>();
        if (userIds != null) {
            for (Long userId : userIds) {
                if (userId != null) {
                    distinct.add(userId);
                }
            }
        }
        if (distinct.isEmpty()) {
            return Set.of();
        }
        Set<Long> activeUserIds = new HashSet<>();
        for (User user : userRepository.findAllById(distinct)) {
            if (user == null || user.getId() == null) {
                continue;
            }
            if (Boolean.TRUE.equals(user.getIsDeleted())) {
                continue;
            }
            if (!Boolean.TRUE.equals(user.getIsActive())) {
                continue;
            }
            activeUserIds.add(user.getId());
        }
        return activeUserIds;
    }

    /**
     * 持有指定平台角色且账号仍启用的用户主键列表（读 {@code zxplat_user_roles}）。
     *
     * @param roleCode 平台角色 code，如 {@code ROLE_ACCOUNTANT}；空白返回空列表
     * @return 启用用户主键；角色不存在或无绑定时为空列表
     */
    public List<Long> listActiveUserIdsByRoleCode(String roleCode) {
        Long roleId = this.findRoleIdByCode(roleCode);
        if (roleId == null) {
            return List.of();
        }
        List<UserRole> userRoles = this.userRoleRepository.findByRoleId(roleId);
        LinkedHashSet<Long> candidateUserIds = new LinkedHashSet<>();
        for (UserRole userRole : userRoles) {
            if (userRole == null || userRole.getUserId() == null) {
                continue;
            }
            if (Boolean.TRUE.equals(userRole.getIsDeleted())) {
                continue;
            }
            candidateUserIds.add(userRole.getUserId());
        }
        if (candidateUserIds.isEmpty()) {
            return List.of();
        }
        Set<Long> activeUserIds = this.findActiveBoundUserIds(candidateUserIds);
        List<Long> result = new ArrayList<>();
        for (Long userId : candidateUserIds) {
            if (activeUserIds.contains(userId)) {
                result.add(userId);
            }
        }
        return result;
    }

    /**
     * 获取用户已分配角色列表；admin 账号会先同步全量角色再回读。
     *
     * @param id 用户主键；为 null 时返回空列表，避免 findAllById(null) 触发全表误查
     * @return 角色 DTO 列表（不含已软删关联）
     */
    public List<RoleDto> getRoles(Long id) {
        // Gate：无用户主键时直接空列表，防止脏调用拖垮角色仓储
        if (id == null) {
            return List.of();
        }
        User user = userRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("用户", id));
        if (isAdminAccount(user)) {
            syncAllRolesForAdminUser(id);
        }

        List<UserRole> userRoles = userRoleRepository.findByUserId(id);
        List<Long> roleIds = userRoles.stream()
                .filter(ur -> !Boolean.TRUE.equals(ur.getIsDeleted()))
                .map(UserRole::getRoleId)
                // Pre：跳过 role_id 为空的脏关联行，避免 findAllById 误匹配
                .filter(Objects::nonNull)
                .collect(Collectors.toList());

        List<Role> roles = roleRepository.findAllById(roleIds);
        return roles.stream()
                .map(role -> {
                    RoleDto dto = new RoleDto();
                    BeanUtils.copyProperties(role, dto);
                    return dto;
                })
                .collect(Collectors.toList());
    }

    /**
     * 获取用户声明列表
     */
    public List<UserClaimDto> getClaims(Long id) {
        userRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("用户", id));

        List<UserClaim> claims = userClaimRepository.findByUserId(id);
        return claims.stream()
                .map(claim -> {
                    UserClaimDto dto = new UserClaimDto();
                    BeanUtils.copyProperties(claim, dto);
                    return dto;
                })
                .collect(Collectors.toList());
    }

    /**
     * 添加用户声明
     */
    public UserClaimDto addClaim(Long id, AddUserClaimRequest request) {
        userRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("用户", id));

        // 检查声明是否已存在
        if (userClaimRepository.findByUserIdAndClaimTypeAndClaimValue(
                id, request.getClaimType(), request.getClaimValue()).isPresent()) {
            throw new BusinessException("用户声明已存在");
        }

        UserClaim claim = new UserClaim();
        claim.setUserId(id);
        claim.setClaimType(request.getClaimType());
        claim.setClaimValue(request.getClaimValue());
        claim.setTenantId(TenantUtils.getCurrentTenantId());

        claim = userClaimRepository.save(claim);

        UserClaimDto dto = new UserClaimDto();
        BeanUtils.copyProperties(claim, dto);
        return dto;
    }

    /**
     * 删除用户声明
     */
    public void removeClaim(Long id, String claimType, String claimValue) {
        userRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("用户", id));

        userClaimRepository.deleteByUserIdAndClaimTypeAndClaimValue(id, claimType, claimValue);
    }

    /**
     * 删除用户的所有指定类型声明
     */
    public void removeClaimsByType(Long id, String claimType) {
        userRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("用户", id));

        userClaimRepository.deleteByUserIdAndClaimType(id, claimType);
    }

    /**
     * 租户可见性：与 {@code zxplat_user_tenants} 一致（替代已移除的 {@code zxplat_users.tenant_id}）。
     * <p>有当前租户时：属于该租户的用户，或无任何租户关联的「全局」用户；宿主上下文：仅无任何租户关联的用户。</p>
     */
    private Specification<User> userTenantVisibilitySpec() {
        return (root, query, cb) -> {
            if (query == null) {
                return cb.conjunction();
            }
            Long tid = TenantUtils.getCurrentTenantId();
            if (tid != null) {
                Subquery<Long> inThisTenant = query.subquery(Long.class);
                Root<UserTenant> ut = inThisTenant.from(UserTenant.class);
                inThisTenant.select(ut.get("id"));
                inThisTenant.where(
                    cb.equal(ut.get("userId"), root.get("id")),
                    cb.equal(ut.get("tenantId"), tid),
                    cb.isFalse(ut.get("isDeleted"))
                );
                Subquery<Long> anyMembership = query.subquery(Long.class);
                Root<UserTenant> ut2 = anyMembership.from(UserTenant.class);
                anyMembership.select(ut2.get("id"));
                anyMembership.where(
                    cb.equal(ut2.get("userId"), root.get("id")),
                    cb.isFalse(ut2.get("isDeleted"))
                );
                return cb.or(cb.exists(inThisTenant), cb.not(cb.exists(anyMembership)));
            }
            // 宿主/未选租户：不按租户过滤（用户-租户关系仅在 zxplat_user_tenants）
            return cb.conjunction();
        };
    }

    /**
     * 组装用户列表 Specification（租户可见性 + 未删 + 业务筛选）。
     *
     * @param request 查询条件
     * @return 组合后的 Specification
     */
    private Specification<User> buildSpecification(UserQueryRequest request) {
        return userTenantVisibilitySpec()
            .and(SpecificationUtils.<User>notDeleted())
            .and((root, query, cb) -> {
                List<Predicate> predicates = new ArrayList<>();

                if (request.getKeyword() != null && !request.getKeyword().trim().isEmpty()) {
                    // 关键词命中用户名/姓名/邮箱/手机号任一即保留
                    String keyword = "%" + request.getKeyword().trim() + "%";
                    Predicate userNameLike = cb.like(root.get("userName"), keyword);
                    Predicate emailLike = cb.like(root.get("email"), keyword);
                    Predicate nameLike = cb.like(root.get("name"), keyword);
                    Predicate surnameLike = cb.like(root.get("surname"), keyword);
                    Predicate phoneLike = cb.like(root.get("phoneNumber"), keyword);
                    predicates.add(cb.or(userNameLike, emailLike, nameLike, surnameLike, phoneLike));
                }

                if (request.getIsActive() != null) {
                    // 按启用/停用精确过滤
                    predicates.add(cb.equal(root.get("isActive"), request.getIsActive()));
                }

                if (request.getIsLockedOut() != null) {
                    // 按锁定状态精确过滤
                    predicates.add(cb.equal(root.get("isLockedOut"), request.getIsLockedOut()));
                }

                // 角色多选：命中任一所选角色即纳入结果
                List<Long> roleIds = request.getRoleIds();
                if (roleIds != null && !roleIds.isEmpty() && query != null) {
                    Subquery<Long> roleSub = query.subquery(Long.class);
                    Root<UserRole> ur = roleSub.from(UserRole.class);
                    roleSub.select(ur.get("id"));
                    roleSub.where(
                        cb.equal(ur.get("userId"), root.get("id")),
                        ur.get("roleId").in(roleIds),
                        cb.isFalse(ur.get("isDeleted"))
                    );
                    predicates.add(cb.exists(roleSub));
                }

                // 出诊科室：只保留该科室挂了激活医师岗的平台用户（与 roleIds 取交集）
                this.appendVisitingOrganizationPredicate(root, cb, predicates, request.getOrganizationId());

                if (predicates.isEmpty()) {
                    // 无业务筛选：仅租户可见性 + 未删
                    return cb.conjunction();
                }
                // 有筛选：条件全部同时成立（科室与角色为交集）
                return cb.and(predicates.toArray(new Predicate[0]));
            });
    }

    /**
     * 按 HIS 出诊科室把用户主键 IN 条件追加到列表筛选。
     *
     * @param root           用户根
     * @param cb             Criteria 构造器
     * @param predicates     已累积谓词
     * @param organizationId HIS 科室主键；空则不追加
     */
    private void appendVisitingOrganizationPredicate(
            Root<User> root,
            CriteriaBuilder cb,
            List<Predicate> predicates,
            Long organizationId) {
        if (organizationId == null) {
            // 未选科室：不按出诊岗收窄
            return;
        }
        IUserIdsByVisitingOrganizationQuery visitingQuery =
            userIdsByVisitingOrganizationQuery.getIfAvailable();
        if (visitingQuery == null) {
            // 未装配 health Port：拒绝查询，避免管理员以为已按科室过滤却看到全院用户
            throw new ValidationException("当前服务未装配出诊科室检索能力");
        }
        List<Long> userIds = visitingQuery.findUserIdsByVisitingOrganizationId(organizationId);
        if (userIds == null || userIds.isEmpty()) {
            // 该科室无出诊医生：强制空结果
            predicates.add(cb.disjunction());
            return;
        }
        predicates.add(this.buildUserIdInPredicate(root, cb, userIds));
    }

    /**
     * 用户主键 IN 谓词；超过分批上限时拆成 OR 连接的多段 IN。
     *
     * @param root    用户根
     * @param cb      Criteria 构造器
     * @param userIds 非空用户主键
     * @return IN 或 OR(IN, …) 谓词
     */
    private Predicate buildUserIdInPredicate(
            Root<User> root,
            CriteriaBuilder cb,
            List<Long> userIds) {
        int chunkSize = IdentityQueryConstants.ID_IN_QUERY_CHUNK_SIZE;
        if (userIds.size() <= chunkSize) {
            // 单批可下推：一次 IN 即可
            return root.get("id").in(userIds);
        }
        List<Predicate> chunks = new ArrayList<>();
        // 超长科室医生名单：分段 IN 再 OR，避免单次参数过多
        for (int fromIndex = 0; fromIndex < userIds.size(); fromIndex += chunkSize) {
            int toIndex = Math.min(fromIndex + chunkSize, userIds.size());
            chunks.add(root.get("id").in(userIds.subList(fromIndex, toIndex)));
        }
        return cb.or(chunks.toArray(new Predicate[0]));
    }

    /**
     * 将用户实体转为列表/详情 DTO，并回填租户主键（多租户绑定时取首个）。
     *
     * @param user 用户实体
     * @return 用户 DTO
     */
    private UserDto toDto(User user) {
        UserDto dto = new UserDto();
        BeanUtils.copyProperties(user, dto);
        List<Long> tenantIds = userTenantRepository.findByUserId(user.getId()).stream()
            .map(UserTenant::getTenantId)
            .toList();
        if (tenantIds.isEmpty()) {
            // 无租户绑定时不回填 tenantId
            dto.setTenantId(null);
        } else {
            dto.setTenantId(tenantIds.get(0));
        }
        return dto;
    }

    /**
     * admin 账号须拥有当前租户下全部有效角色，不可通过界面手动裁剪。
     */
    private void ensureAllRolesForAdminUser(User user, Set<Long> newRoleIds) {
        if (user == null || newRoleIds == null || !isAdminAccount(user)) {
            return;
        }
        newRoleIds.addAll(listAllActiveRoleIds());
    }

    /**
     * 判定是否为平台内置运维账号（用户名与 {@link RolePlatformConstants#ADMIN_USERNAME} 同口径）。
     *
     * @param user 用户实体；可空
     * @return 是平台 admin 时 {@code true}
     */
    private static boolean isAdminAccount(User user) {
        return user != null
            && user.getUserName() != null
            && RolePlatformConstants.ADMIN_USERNAME.equalsIgnoreCase(user.getUserName().trim());
    }

    private List<Long> listAllActiveRoleIds() {
        Specification<Role> spec = SpecificationUtils.<Role>tenantFilter()
            .and(SpecificationUtils.notDeleted());
        List<Long> roleIds = new ArrayList<>();
        for (Role role : roleRepository.findAll(spec)) {
            if (role.getId() != null) {
                roleIds.add(role.getId());
            }
        }
        return roleIds;
    }

    /**
     * 用户名占用校验：仅未软删用户（{@code is_deleted = false}）参与判重。
     */

    private void assertActiveUserNameAvailable(String userName, Long excludeUserId) {
        if (userName == null || userName.isBlank()) {
            return;
        }
        if (userRepository.exists(activeUserByUserNameSpec(userName.trim(), excludeUserId))) {
            throw new ValidationException("用户名已存在");
        }
    }

    /**
     * 邮箱占用校验：仅未软删用户参与判重。
     */
    private void assertActiveEmailAvailable(String email, Long excludeUserId) {
        if (email == null || email.isBlank()) {
            return;
        }
        if (userRepository.exists(activeUserByEmailSpec(email.trim(), excludeUserId))) {
            String message = "邮箱已被其他用户使用";
            if (excludeUserId == null) {
                // 新建场景：邮箱已被占用
                message = "邮箱已存在";
            }
            throw new ValidationException(message);
        }
    }

    private Specification<User> activeUserByUserNameSpec(String userName, Long excludeUserId) {
        return SpecificationUtils.<User>notDeleted()
            .and(SpecificationUtils.equal("userName", userName))
            .and(excludeUserIdSpec(excludeUserId));
    }

    private Specification<User> activeUserByEmailSpec(String email, Long excludeUserId) {
        return SpecificationUtils.<User>notDeleted()
            .and(SpecificationUtils.equal("email", email))
            .and(excludeUserIdSpec(excludeUserId));
    }

    /**
     * 占用校验时排除当前用户自身（编辑场景）。
     *
     * @param excludeUserId 编辑中的用户主键；新建时为空
     * @return 排除自身的 Specification；新建时恒真
     */
    private Specification<User> excludeUserIdSpec(Long excludeUserId) {
        return (root, query, cb) -> {
            if (excludeUserId == null) {
                // 新建：不排除任何用户
                return cb.conjunction();
            }
            return cb.notEqual(root.get("id"), excludeUserId);
        };
    }
}
