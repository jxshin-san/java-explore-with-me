package ru.practicum.ewm.stats.server.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ru.practicum.ewm.stats.server.model.EndpointHit;
import ru.practicum.ewm.stats.dto.ViewStatsDto;

import java.time.LocalDateTime;
import java.util.List;

public interface EndpointHitRepository extends JpaRepository<EndpointHit, Long> {
    @Query("""
        select new ru.practicum.ewm.stats.dto.ViewStatsDto(h.app, h.uri, count(h.id))
        from EndpointHit h
        where h.timestamp >= :start and h.timestamp <= :end
          and (:filterUrisEmpty = true or h.uri in :uris)
        group by h.app, h.uri
        order by count(h.id) desc
        """)
    List<ViewStatsDto> findStats(@Param("start") LocalDateTime start,
                                 @Param("end") LocalDateTime end,
                                 @Param("uris") List<String> uris,
                                 @Param("filterUrisEmpty") boolean filterUrisEmpty);

    @Query("""
        select new ru.practicum.ewm.stats.dto.ViewStatsDto(h.app, h.uri, count(distinct h.ip))
        from EndpointHit h
        where h.timestamp >= :start and h.timestamp <= :end
          and (:filterUrisEmpty = true or h.uri in :uris)
        group by h.app, h.uri
        order by count(distinct h.ip) desc
        """)
    List<ViewStatsDto> findUniqueStats(@Param("start") LocalDateTime start,
                                       @Param("end") LocalDateTime end,
                                       @Param("uris") List<String> uris,
                                       @Param("filterUrisEmpty") boolean filterUrisEmpty);
}
