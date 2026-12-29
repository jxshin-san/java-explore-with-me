package ru.practicum.ewm.dto;


public record EventFullDto(String annotation, CategoryDto category, Long confirmedRequests, String createdOn,
String description, String eventDate, Long id, UserShortDto initiator, LocationDto location, Boolean paid,
Integer participantLimit, String publishedOn, Boolean requestModeration, String state, String title, Long views) {
}
