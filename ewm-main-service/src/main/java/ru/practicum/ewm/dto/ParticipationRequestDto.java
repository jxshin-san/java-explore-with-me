package ru.practicum.ewm.dto;


public record ParticipationRequestDto(
        String created,
        Long event,
        Long id,
        Long requester,
        String status
    ) {
}
