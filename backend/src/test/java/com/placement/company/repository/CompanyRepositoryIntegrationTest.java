package com.placement.company.repository;

import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.repository.UserRepository;
import com.placement.company.entity.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@ActiveProfiles("test")
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class CompanyRepositoryIntegrationTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CompanyRepository companyRepository;

    @Test
    void persistsCompanyWithRecruiterInfoAndFiltersViaSpecification() {
        User user = new User();
        user.setFullName("Vikram Rao");
        user.setEmail("vikram@zenith.io");
        user.setPassword("hashed-password");
        user.setRole(UserRole.COMPANY);
        user.setEnabled(true);
        User savedUser = userRepository.save(user);

        Company company = new Company();
        company.setUser(savedUser);
        company.setCompanyName("Zenith Systems");
        company.setIndustry("FinTech");
        company.setWebsite("https://zenith.io");
        company.setDescription("Payments infrastructure company.");
        company.setLocation("Hyderabad, India");
        company.setCompanySize(CompanySize.MEDIUM_201_1000);
        company.setContactEmail("campus@zenith.io");
        company.setContactNumber("+91 4012345678");
        company.setLogoUrl("https://zenith.io/logo.svg");
        company.setVerificationStatus(CompanyVerificationStatus.VERIFIED);
        company.setRecruiterInfo(new RecruiterInfo(
                "Anjali Menon",
                "Lead Campus Recruiter",
                "anjali@zenith.io",
                "+91 9811122233",
                "https://linkedin.com/in/anjalimenon"
        ));

        Company saved = companyRepository.saveAndFlush(company);

        Company fetched = companyRepository.findDetailedByUserId(savedUser.getId()).orElseThrow();
        assertThat(fetched.getId()).isEqualTo(saved.getId());
        assertThat(fetched.getRecruiterInfo().getName()).isEqualTo("Anjali Menon");
        assertThat(companyRepository.existsByCompanyNameIgnoreCase("zenith systems")).isTrue();

        Page<Company> filtered = companyRepository.findAll(
                CompanySpecifications.filterBy(
                        "fintech",
                        "hyderabad",
                        CompanySize.MEDIUM_201_1000,
                        CompanyVerificationStatus.VERIFIED,
                        "anjali"
                ),
                PageRequest.of(0, 10)
        );
        assertThat(filtered.getTotalElements()).isEqualTo(1);
        assertThat(filtered.getContent().get(0).getUser().getEmail()).isEqualTo("vikram@zenith.io");
    }

    @Test
    void findUnprofiledCompanyUsers_excludesDisabledAndProfiledUsers() {
        User enabledUnprofiled = new User();
        enabledUnprofiled.setFullName("Enabled Company User");
        enabledUnprofiled.setEmail("enabled.hr@newcorp.io");
        enabledUnprofiled.setPassword("hashed-password");
        enabledUnprofiled.setRole(UserRole.COMPANY);
        enabledUnprofiled.setEnabled(true);
        userRepository.save(enabledUnprofiled);

        User disabledUnprofiled = new User();
        disabledUnprofiled.setFullName("Disabled Company User");
        disabledUnprofiled.setEmail("disabled.hr@oldcorp.io");
        disabledUnprofiled.setPassword("hashed-password");
        disabledUnprofiled.setRole(UserRole.COMPANY);
        disabledUnprofiled.setEnabled(false);
        userRepository.saveAndFlush(disabledUnprofiled);

        Page<User> result = companyRepository.findUnprofiledCompanyUsers(null, PageRequest.of(0, 10));

        assertThat(result.getContent())
                .extracting(User::getEmail)
                .containsExactly("enabled.hr@newcorp.io");
    }
}
