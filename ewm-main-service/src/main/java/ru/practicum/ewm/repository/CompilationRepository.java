package ru.practicum.ewm.repository;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import ru.practicum.ewm.model.Compilation;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
public interface CompilationRepository extends JpaRepository<Compilation, Long> {
    @EntityGraph(attributePaths = {"events", "events.category", "events.initiator"})
    Page<Compilation> findByPinned(Boolean pinned, Pageable pageable);
    @Override
    @EntityGraph(attributePaths = {"events", "events.category", "events.initiator"})
    Page<Compilation> findAll(Pageable pageable);
    @Override
    @EntityGraph(attributePaths = {"events", "events.category", "events.initiator"})
    java.util.Optional<Compilation> findById(Long id);
}
