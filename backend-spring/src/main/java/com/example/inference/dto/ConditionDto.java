package com.example.inference.dto;

public record ConditionDto(
        // Risk group name shown in the table row.
        String risk,
        // Condition type such as BI, PD, or DED.
        String type,
        // Monetary value kept as text for a simple mock UI.
        String value
) {
}
