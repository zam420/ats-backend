package com.deepconnect.ats.user.service;

import com.deepconnect.ats.common.constant.enums.CommonStatus;
import com.deepconnect.ats.notification.model.Notification;
import com.deepconnect.ats.notification.repo.NotificationRepository;
import com.deepconnect.ats.user.dto.UserSummaryRes;
import com.deepconnect.ats.user.model.*;
import com.deepconnect.ats.rbac.model.Role;
import com.deepconnect.ats.rbac.service.RoleService;
import com.deepconnect.ats.user.repo.*;
import com.deepconnect.ats.rbac.model.UserRole;
import com.deepconnect.ats.rbac.model.RolePermission;

import com.deepconnect.ats.rbac.repo.UserRoleRepository;
import com.deepconnect.ats.rbac.repo.RolePermissionRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserService {

    @Value("${account.activationCodeLength}")
    private Integer activationCodeLength;

    @Value("${account.passwordResetCodeLength:8}")
    private Integer passwordResetCodeLength;

    @Value("${account.passwordResetCodeValidMinutes:15}")
    private Integer passwordResetCodeValidMinutes;
    private final RoleService roleService;

    private final UserRepository userRepository;
    private final UserRoleRepository userRoleRepository;
    private final RolePermissionRepository rolePermissionRepository;
    private final UserSettingsRepository userSettingsRepository;
    private final NotificationRepository notificationRepository;

    public User getById(Long id) {
        return userRepository.findById(id).orElse(null);
    }

    public User getByEmail(String email) {
        email = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        return userRepository.findByEmailIgnoreCase(email).orElse(null);
    }

    public Set<String> getRoleCodesByUserId(Long userId) {
        Set<UserRole> userRoles = userRoleRepository.findByUserId(userId);
        if (userRoles.isEmpty()) return new HashSet<>();
        return userRoles.stream().map(UserRole::getRoleCode).collect(Collectors.toSet());
    }

    public Set<Role> getRolesByUserId(Long userId) {
        Set<UserRole> userRoles = userRoleRepository.findByUserId(userId);
        if (userRoles.isEmpty()) return new HashSet<>();
        Set<Long> roleIds = userRoles.stream().map(UserRole::getRoleId).collect(Collectors.toSet());
        return new HashSet<>(roleService.findAllById(roleIds));
    }

    public Set<String> getPermissionCodesByRoleIds(Set<Long> roleIds) {
        if (roleIds.isEmpty()) return Set.of();
        Set<RolePermission> rolePermissions = rolePermissionRepository.findByRoleIdIn(roleIds);
        return rolePermissions.stream().map(RolePermission::getPermissionCode).distinct().collect(Collectors.toSet());
    }

    public Set<String> getPermissionCodesByUserId(Long userId) {
        Set<UserRole> userRoles = userRoleRepository.findByUserId(userId);
        if (userRoles.isEmpty()) return Set.of();
        Set<Long> roleIds = userRoles.stream().map(UserRole::getRoleId).collect(Collectors.toSet());
        Set<RolePermission> rolePermissions = rolePermissionRepository.findByRoleIdIn(roleIds);
        return rolePermissions.stream().map(RolePermission::getPermissionCode).distinct().collect(Collectors.toSet());
    }

    // roleCode may be a comma-separated list; users in any of the roles are returned
    public List<UserSummaryRes> listByRole(String roleCode) {
        Set<Long> userIds = new HashSet<>();
        for (String code : roleCode.split(",")) {
            Role role = roleService.findByCode(code.trim()).orElse(null);
            if (role == null) continue;
            userRoleRepository.findByRoleId(role.getId()).forEach(ur -> userIds.add(ur.getUserId()));
        }
        if (userIds.isEmpty()) return new ArrayList<>();
        return userRepository.findByIdIn(userIds).stream()
                .filter(u -> CommonStatus.ACTIVE.getValue().equals(u.getDeactivated()))
                .map(UserSummaryRes::from)
                .collect(Collectors.toList());
    }

    @Transactional
    public void saveUserSettings(Long userId, Integer type, Map<String, Object> settings) {
        UserSettings userSettings = userSettingsRepository.findByUserIdAndType(userId, type)
                .orElse(UserSettings.builder()
                        .userId(userId)
                        .type(type)
                        .build());
        userSettings.setSettings(settings);
        userSettingsRepository.save(userSettings);
    }

    public Map<String, Object> getUserSettings(Long userId, Integer type) {
        return userSettingsRepository.findByUserIdAndType(userId, type)
                .map(UserSettings::getSettings)
                .orElse(null);
    }

    public List<Notification> getNotifications(Long userId, boolean task) {
        return notificationRepository.findByUserIdOrderByCreateTimeDesc(userId).stream()
                .filter(n -> Boolean.valueOf(task).equals(n.getTask()) && !Boolean.TRUE.equals(n.getComplete()))
                .collect(Collectors.toList());
    }

    @Transactional
    public void removeNotificationById(Long notificationId) {
        notificationRepository.findById(notificationId).ifPresent(n -> {
            n.setComplete(true);
            notificationRepository.save(n);
        });
    }

    @Transactional
    public void removeAllNotifications(Long userId) {
        List<Notification> list = notificationRepository.findByUserIdOrderByCreateTimeDesc(userId);
        for (Notification n : list) {
            n.setComplete(true);
        }
        notificationRepository.saveAll(list);
    }

    public Optional<User> findByEmail(String email){
        return userRepository.findByEmailIgnoreCase(email);
    }

    public Optional<User> findByUserId(Long userId){
        return userRepository.findById(userId);
    }

    public Optional<User> findByPublicId(String publicId){
        return userRepository.findByDeactivatedFalseAndPublicId(publicId);
    }

    public Set<User> getByPublicIds(Set<String> publicIds) {
        return userRepository.findByDeactivatedFalseAndPublicIdIn(publicIds);
    }
    
}
