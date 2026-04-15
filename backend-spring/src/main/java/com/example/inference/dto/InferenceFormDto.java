package com.example.inference.dto;

import jakarta.validation.constraints.NotNull;
import java.util.List;

public record InferenceFormDto(
        // Top-level coverage tokens entered by the user.
        @NotNull List<String> coverages,
        // Top-level risk tokens entered by the user.
        @NotNull List<String> risks,
        // LOL grid rows.
        @NotNull List<ConditionDto> lolConditions,
        // DED grid rows.
        @NotNull List<ConditionDto> dedConditions
) {
}
