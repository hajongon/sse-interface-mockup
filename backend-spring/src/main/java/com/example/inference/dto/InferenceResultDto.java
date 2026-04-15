package com.example.inference.dto;

import java.util.List;

public record InferenceResultDto(
        // Final coverage values returned by the mock AI result.
        List<String> coverages,
        // Final risk values returned by the mock AI result.
        List<String> risks,
        List<ConditionDto> lolConditions,
        List<ConditionDto> dedConditions
) {
}
