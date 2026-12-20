package com.placement.auth.entity;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum Institution {
    JECRC_FOUNDATION("JECRC Foundation"),
    JECRC_UNIVERSITY("JECRC University");

    private final String displayName;
}
