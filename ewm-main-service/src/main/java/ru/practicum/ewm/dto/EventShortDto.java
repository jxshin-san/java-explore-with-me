package ru.practicum.ewm.dto;


public record EventShortDto(String annotation, CategoryDto category, Long confirmedRequests, String eventDate,
Long id, UserShortDto initiator, Boolean paid, String title, Long views) {
}
