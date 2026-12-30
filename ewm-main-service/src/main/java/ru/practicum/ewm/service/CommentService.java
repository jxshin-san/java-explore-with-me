package ru.practicum.ewm.service;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.practicum.ewm.dto.CommentDto;
import ru.practicum.ewm.dto.NewCommentDto;
import ru.practicum.ewm.dto.UpdateCommentDto;
import ru.practicum.ewm.exception.BadRequestException;
import ru.practicum.ewm.exception.NotFoundException;
import ru.practicum.ewm.model.Comment;
import ru.practicum.ewm.model.Event;
import ru.practicum.ewm.model.EventState;
import ru.practicum.ewm.model.User;
import ru.practicum.ewm.repository.CommentRepository;
import ru.practicum.ewm.repository.EventRepository;
import ru.practicum.ewm.repository.OffsetBasedPageRequest;
import ru.practicum.ewm.repository.UserRepository;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CommentService {

    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final CommentRepository comments;
    private final UserRepository users;
    private final EventRepository events;

    @Transactional
    public CommentDto addComment(Long userId, Long eventId, NewCommentDto dto) {
        User author = findUser(userId);
        Event event = findPublishedEvent(eventId);

        LocalDateTime now = LocalDateTime.now();
        Comment comment = new Comment();
        comment.setText(dto.text().trim());
        comment.setAuthor(author);
        comment.setEvent(event);
        comment.setCreatedOn(now);
        comment.setUpdatedOn(now);

        return toDto(comments.save(comment));
    }

    public List<CommentDto> getEventComments(Long eventId, int from, int size) {
        if (from < 0 || size < 1) {
            throw new BadRequestException(
                    "from must be non-negative and size must be positive"
            );
        }

        findPublishedEvent(eventId);

        return comments.findAllByEventId(
                        eventId,
                        new OffsetBasedPageRequest(
                                from,
                                size,
                                Sort.by(
                                        Sort.Order.desc("createdOn"),
                                        Sort.Order.desc("id")
                                )
                        )
                )
                .map(this::toDto)
                .getContent();
    }

    public CommentDto getComment(Long commentId) {
        Comment comment = findComment(commentId);
        if (comment.getEvent().getState() != EventState.PUBLISHED) {
            throw new NotFoundException(
                    "Comment with id=" + commentId + " was not found"
            );
        }
        return toDto(comment);
    }

    @Transactional
    public CommentDto updateComment(
            Long userId,
            Long commentId,
            UpdateCommentDto dto
    ) {
        Comment comment = findComment(commentId);
        checkAuthor(comment, userId);

        comment.setText(dto.text().trim());
        comment.setUpdatedOn(LocalDateTime.now());

        return toDto(comments.save(comment));
    }

    @Transactional
    public void deleteComment(Long userId, Long commentId) {
        Comment comment = findComment(commentId);
        checkAuthor(comment, userId);
        comments.delete(comment);
    }

    private User findUser(Long userId) {
        return users.findById(userId)
                .orElseThrow(() -> new NotFoundException(
                        "User with id=" + userId + " was not found"
                ));
    }

    private Event findPublishedEvent(Long eventId) {
        Event event = events.findById(eventId)
                .orElseThrow(() -> new NotFoundException(
                        "Event with id=" + eventId + " was not found"
                ));

        if (event.getState() != EventState.PUBLISHED) {
            throw new NotFoundException(
                    "Event with id=" + eventId + " was not found"
            );
        }
        return event;
    }

    private Comment findComment(Long commentId) {
        return comments.findById(commentId)
                .orElseThrow(() -> new NotFoundException(
                        "Comment with id=" + commentId + " was not found"
                ));
    }

    private void checkAuthor(Comment comment, Long userId) {
        if (!comment.getAuthor().getId().equals(userId)) {
            throw new NotFoundException(
                    "Comment with id=" + comment.getId() + " was not found"
            );
        }
    }

    private CommentDto toDto(Comment comment) {
        return new CommentDto(
                comment.getId(),
                comment.getText(),
                comment.getAuthor().getId(),
                comment.getAuthor().getName(),
                comment.getEvent().getId(),
                comment.getCreatedOn().format(DATE_FORMAT),
                comment.getUpdatedOn().format(DATE_FORMAT)
        );
    }
}
