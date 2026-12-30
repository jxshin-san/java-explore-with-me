package ru.practicum.ewm.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record UpdateEventAdminRequest(
        @Size(min = 3, max = 120) String title,
        @Size(min = 20, max = 2000) String annotation,
        @Size(min = 20, max = 7000) String description,
        Long category,
        String eventDate,
        @Valid LocationDto location,
        Boolean paid,
        @PositiveOrZero Integer participantLimit,
        Boolean requestModeration,
        AdminEventAction stateAction
) {
}
