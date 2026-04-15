package com.example.inference.fastapi;

import com.example.inference.dto.ConditionDto;
import java.util.List;

public record FastApiCreateJobRequest(
        List<String> coverages,
        List<String> risks,
        List<ConditionDto> lolConditions,
        List<ConditionDto> dedConditions
) {
}
