package ru.practicum.ewm.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ru.practicum.ewm.model.Event;
import java.util.List;

public interface EventRepository extends JpaRepository<Event, Long>, JpaSpecificationExecutor<Event> {
    @Override
    @EntityGraph(attributePaths = {"category", "initiator"})
    Page<Event> findAll(Specification<Event> spec, Pageable pageable);
    @Override
    @EntityGraph(attributePaths = {"category", "initiator"})
    List<Event> findAll(Specification<Event> spec, Sort sort);
    List<Event> findByInitiatorIdOrderById(Long initiatorId);
    boolean existsByCategoryId(Long categoryId);
    @Query("select e from Event e where e.id in :ids")
    List<Event> findAllByIds(@Param("ids") List<Long> ids);
}
