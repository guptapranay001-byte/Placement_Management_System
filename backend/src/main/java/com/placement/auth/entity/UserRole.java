package com.placement.auth.entity;

/**
 * Application roles enforcing hierarchical Admin governance and portal separation.
 */
public enum UserRole {
    SUPER_ADMIN,
    BRANCH_ADMIN,
    STUDENT,
    COMPANY;

    public boolean isAdmin() {
        return this == SUPER_ADMIN || this == BRANCH_ADMIN;
    }

    public boolean isSuperAdmin() {
        return this == SUPER_ADMIN;
    }

    public boolean isBranchAdmin() {
        return this == BRANCH_ADMIN;
    }

    public boolean isSelfRegistrable() {
        return this == STUDENT || this == COMPANY;
    }
}
