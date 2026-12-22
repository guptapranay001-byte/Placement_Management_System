package com.placement.auth.service;

import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.repository.UserRepository;
import com.placement.common.exception.BadRequestException;
import com.placement.common.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Module-facing user lookup service so other domain modules do not inject auth repositories directly.
 */
@Service
@RequiredArgsConstructor
public class UserAccountLookupService {

    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public User getRequiredUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));
    }

    /**
     * Batch-loads all requested user accounts in one query while failing if any requested ID is missing.
     */
    @Transactional(readOnly = true)
    public Map<Long, User> getRequiredUsersByIds(Collection<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        Set<Long> uniqueIds = new LinkedHashSet<>(userIds);
        Map<Long, User> usersById = userRepository.findAllById(uniqueIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
        List<Long> missingIds = uniqueIds.stream()
                .filter(id -> !usersById.containsKey(id))
                .toList();
        if (!missingIds.isEmpty()) {
            throw new ResourceNotFoundException("User not found with id: " + missingIds.getFirst());
        }
        return usersById;
    }

    @Transactional
    public User getRequiredUserForUpdate(Long userId) {
        return userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));
    }

    @Transactional(readOnly = true)
    public List<User> findEnabledUsersByRoles(Collection<UserRole> roles) {
        if (roles == null || roles.isEmpty()) {
            return List.of();
        }
        return userRepository.findByRoleInAndEnabledTrue(roles);
    }

    @Transactional(readOnly = true)
    public List<User> findEnabledUsersByRoleAndBranch(UserRole role, DepartmentBranch branch) {
        if (role == null || branch == null) {
            return List.of();
        }
        return userRepository.findByRoleAndBranchAndEnabledTrue(role, branch);
    }

    @Transactional(readOnly = true)
    public List<User> findEnabledAdminsForBranches(Collection<DepartmentBranch> branches) {
        if (branches == null || branches.isEmpty()) {
            return userRepository.findByRoleInAndEnabledTrue(List.of(UserRole.SUPER_ADMIN));
        }
        return userRepository.findEnabledAdminsForBranches(branches);
    }

    @Transactional(readOnly = true)
    public List<User> getRequiredEnabledUsersByIds(Collection<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return List.of();
        }
        Set<Long> uniqueIds = new LinkedHashSet<>(userIds);
        Map<Long, User> usersById = userRepository.findAllById(uniqueIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
        List<Long> missingIds = uniqueIds.stream()
                .filter(id -> !usersById.containsKey(id))
                .toList();
        if (!missingIds.isEmpty()) {
            throw new ResourceNotFoundException("Recipient users not found for ids: " + missingIds);
        }
        List<Long> disabledIds = uniqueIds.stream()
                .filter(id -> !usersById.get(id).isEnabled())
                .toList();
        if (!disabledIds.isEmpty()) {
            throw new BadRequestException("Cannot notify disabled user accounts: " + disabledIds);
        }
        return uniqueIds.stream()
                .map(usersById::get)
                .toList();
    }
}
