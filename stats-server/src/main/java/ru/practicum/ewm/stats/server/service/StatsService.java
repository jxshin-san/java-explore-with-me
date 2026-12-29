package ru.practicum.ewm.stats.server.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.practicum.ewm.stats.dto.EndpointHitDto;
import ru.practicum.ewm.stats.dto.ViewStatsDto;
import ru.practicum.ewm.stats.server.model.EndpointHit;
import ru.practicum.ewm.stats.server.repository.EndpointHitRepository;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;

@Service
@RequiredArgsConstructor
public class StatsService {
    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private final EndpointHitRepository repository;

    @Transactional
    public EndpointHitDto saveHit(EndpointHitDto dto) {
        LocalDateTime timestamp = parse(dto.getTimestamp());
        EndpointHit saved = repository.save(EndpointHit.builder()
                .app(dto.getApp()).uri(dto.getUri()).ip(dto.getIp()).timestamp(timestamp).build());
        dto.setId(saved.getId());
        return dto;
    }

    @Transactional(readOnly = true)
    public List<ViewStatsDto> getStats(String startValue, String endValue, List<String> uris, boolean unique) {
        LocalDateTime start = parse(startValue);
        LocalDateTime end = parse(endValue);
        if (start.isAfter(end)) {
            throw new IllegalArgumentException("Дата начала не может быть позже даты окончания");
        }
        List<String> safeUris = uris == null ? List.of() : uris;
        return unique
                ? repository.findUniqueStats(start, end, safeUris, safeUris.isEmpty())
                : repository.findStats(start, end, safeUris, safeUris.isEmpty());
    }

    private LocalDateTime parse(String value) {
        try {
            return LocalDateTime.parse(value, FORMATTER);
        } catch (DateTimeParseException | NullPointerException e) {
            throw new IllegalArgumentException("Дата должна иметь формат yyyy-MM-dd HH:mm:ss");
        }
    }
}
