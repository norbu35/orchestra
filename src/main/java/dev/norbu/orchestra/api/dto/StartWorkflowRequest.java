package dev.norbu.orchestra.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StartWorkflowRequest {
    @NotBlank(message = "The goal of the workflow must be specified")
    @Size(max = 10000, message = "Goal must not exceed 10,000 characters")
    @Pattern(regexp = "[^<>\"'&;]", flags = Pattern.Flag.CASE_INSENSITIVE,
            message = "Goal contains invalid characters")
    private String goal;
}
