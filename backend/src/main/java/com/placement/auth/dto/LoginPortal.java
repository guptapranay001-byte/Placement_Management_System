package com.placement.auth.dto;

import com.placement.auth.entity.UserRole;

/**
 * Login portal selector allowing the shared Admin portal to authenticate
 * both SUPER_ADMIN and BRANCH_ADMIN while strictly isolating STUDENT and COMPANY portals.
 */
public enum LoginPortal {
    ADMIN {
        @Override
        public boolean allows(UserRole role) {
            return role != null && role.isAdmin();
        }
    },
    STUDENT {
        @Override
        public boolean allows(UserRole role) {
            return role == UserRole.STUDENT;
        }
    },
    COMPANY {
        @Override
        public boolean allows(UserRole role) {
            return role == UserRole.COMPANY;
        }
    };

    public abstract boolean allows(UserRole role);
}
