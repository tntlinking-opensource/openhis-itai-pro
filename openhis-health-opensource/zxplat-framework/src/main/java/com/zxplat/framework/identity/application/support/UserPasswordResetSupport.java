/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.framework.identity.application.support;

import com.zxplat.framework.core.application.exception.EntityNotFoundException;
import com.zxplat.framework.core.application.exception.ValidationException;
import com.zxplat.framework.identity.application.dto.ResetPasswordRequest;
import com.zxplat.framework.identity.domain.User;
import com.zxplat.framework.identity.infrastructure.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 管理员重置密码写路径（无权限注解）：由各 AppService 入口自行 {@code @RequirePermission} 后再调用。
 */
@Component
public class UserPasswordResetSupport {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public UserPasswordResetSupport(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    /**
     * 校验入参、更新密码哈希并清除锁定。
     *
     * @param request 用户主键与新密码
     */
    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        if (request == null) {
            throw new ValidationException("重置密码请求不能为空");
        }
        if (request.getId() == null) {
            throw new ValidationException("用户ID不能为空");
        }
        if (request.getNewPassword() == null || request.getNewPassword().trim().isEmpty()) {
            throw new ValidationException("新密码不能为空");
        }
        String newPassword = request.getNewPassword().trim();
        if (newPassword.length() < 6) {
            throw new ValidationException("密码长度至少6位");
        }

        User user = userRepository.findById(request.getId())
                .orElseThrow(() -> new EntityNotFoundException("用户", request.getId()));
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        user.setIsLockedOut(false);
        user.setLockoutEnd(null);
        user.setAccessFailedCount(0);
        userRepository.save(user);
    }
}
