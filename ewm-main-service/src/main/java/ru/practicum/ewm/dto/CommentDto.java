пшеpackage ru.practicum.ewm.dto;

public record CommentDto(
        Long id,
        String text,
        Long authorId,
        String authorName,
        Long eventId,
        String createdOn,
        String updatedOn
) {
}
