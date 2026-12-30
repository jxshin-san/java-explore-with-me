package ru.practicum.ewm.exception;

import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;

@Slf4j
@RestControllerAdvice
public class ApiErrorHandler {
    private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private ResponseEntity<Map<String, Object>> response(HttpStatus status, String reason, String message) {
        return ResponseEntity.status(status).body(Map.of("status", status.name(), "reason", reason,
                "message", message == null ? "Unexpected error" : message, "timestamp", LocalDateTime.now().format(FORMAT)));
    }
    @ExceptionHandler(NotFoundException.class) public ResponseEntity<Map<String,Object>> notFound(NotFoundException e) {
        log.warn("Not found: {}", e.getMessage());
        return response(HttpStatus.NOT_FOUND, "The required object was not found.", e.getMessage());
    }
    @ExceptionHandler(ConflictException.class) public ResponseEntity<Map<String,Object>> conflict(ConflictException e) {
        log.warn("Conflict: {}", e.getMessage());
        return response(HttpStatus.CONFLICT, "For the requested operation the conditions are not met.", e.getMessage());
    }
    @ExceptionHandler({BadRequestException.class, MethodArgumentNotValidException.class,
            HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class, IllegalArgumentException.class})
    public ResponseEntity<Map<String,Object>> badRequest(Exception e) {
        log.warn("Bad request ({}): {}", e.getClass().getSimpleName(), e.getMessage());
        return response(HttpStatus.BAD_REQUEST, "Incorrectly made request.", e.getMessage());
    }
    @ExceptionHandler(DataIntegrityViolationException.class) public ResponseEntity<Map<String,Object>>
    integrity(DataIntegrityViolationException e) {
        log.warn("Data integrity violation: {}", e.getMostSpecificCause().getMessage());
        return response(HttpStatus.CONFLICT, "Integrity constraint has been violated.",
                e.getMostSpecificCause().getMessage());
    }
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String,Object>> unexpected(Exception e) {
        log.error("Unexpected server error", e);
        return response(HttpStatus.INTERNAL_SERVER_ERROR, "Internal server error.", "An unexpected error occurred");
    }
}
