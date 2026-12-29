package ru.practicum.ewm.dto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
public record NewEventDto(
 @NotBlank @Size(min=3,max=120) String title,
 @NotBlank @Size(min=20,max=2000) String annotation,
 @NotBlank @Size(min=20,max=7000) String description,
 @NotNull Long category,
 @NotBlank String eventDate,
 @NotNull @Valid LocationDto location,
 Boolean paid, @PositiveOrZero Integer participantLimit, Boolean requestModeration) { }
