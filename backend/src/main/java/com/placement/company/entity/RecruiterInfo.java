package com.placement.company.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Embedded primary recruiter details associated with a company profile.
 */
@Embeddable
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class RecruiterInfo {

    @Column(name = "recruiter_name", nullable = false, length = 150)
    private String name;

    @Column(name = "recruiter_designation", length = 120)
    private String designation;

    @Column(name = "recruiter_email", nullable = false, length = 255)
    private String email;

    @Column(name = "recruiter_phone", length = 20)
    private String phone;

    @Column(name = "recruiter_linkedin_url", length = 300)
    private String linkedinUrl;
}
