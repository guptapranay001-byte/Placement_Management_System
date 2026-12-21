package com.placement.student.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
public class UpdateSkillsRequest {

    @NotNull(message = "Skills list must not be null")
    @Size(max = 50, message = "Skills list must not exceed 50 entries")
    private List<@NotBlank(message = "Skill name must not be blank") @Size(max = 80, message = "Skill name must not exceed 80 characters") String> skills = new ArrayList<>();
}
