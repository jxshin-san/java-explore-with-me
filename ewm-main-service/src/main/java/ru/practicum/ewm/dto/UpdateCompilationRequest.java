package ru.practicum.ewm.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

public record UpdateCompilationRequest(
        List<Long> events,
        Boolean pinned,
        @Size(min=1,
        max=50) @Pattern(regexp=".*\\S.*",
        message="title must not be blank") String title
    ) {
}
