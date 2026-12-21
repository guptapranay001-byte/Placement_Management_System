package com.placement.student.repository;

import com.placement.student.dto.StudentSummaryResponse;
import com.placement.student.entity.Student;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.lang.Nullable;

public interface StudentRepositoryCustom {

    Page<StudentSummaryResponse> findSummaryPage(@Nullable Specification<Student> spec, Pageable pageable);
}
