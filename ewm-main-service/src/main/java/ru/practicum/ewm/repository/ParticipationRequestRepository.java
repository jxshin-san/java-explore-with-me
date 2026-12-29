package ru.practicum.ewm.repository;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import ru.practicum.ewm.model.ParticipationRequest;
import ru.practicum.ewm.model.RequestStatus;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
public interface ParticipationRequestRepository extends JpaRepository<ParticipationRequest, Long> {
 @Override
 @EntityGraph(attributePaths = {"event", "requester"})
 List<ParticipationRequest> findAllById(Iterable<Long> ids);
 @EntityGraph(attributePaths = {"event", "requester"})
 List<ParticipationRequest> findByRequesterId(Long requesterId);
 List<ParticipationRequest> findByEventIdAndRequesterId(Long eventId, Long requesterId);
 @EntityGraph(attributePaths = {"event", "requester"})
 List<ParticipationRequest> findByEventId(Long eventId);
 long countByEventIdAndStatus(Long eventId, RequestStatus status);
 @Query("select r.event.id, count(r.id) from ParticipationRequest r where r.event.id in :ids and r.status = :" +
         "status group by r.event.id")
 List<Object[]> countConfirmedByEventIds(@Param("ids") List<Long> ids, @Param("status") RequestStatus status);
}
