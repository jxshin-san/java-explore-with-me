package ru.practicum.ewm.dto;

import java.util.List;
import jakarta.validation.constraints.*;

public record NewCompilationDto(
        List<Long> events,
        Boolean pinned,
        @NotBlank @Size(max=50) String title
    ) {
}
