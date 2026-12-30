package ru.practicum.ewm.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "participation_requests", uniqueConstraints = @UniqueConstraint(name = "uq_request_event_requester",
        columnNames = {"event_id", "requester_id"}), indexes = @Index(name = "idx_request_event_status",
        columnList = "event_id,status"))
@Getter @Setter @NoArgsConstructor
public class ParticipationRequest {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "event_id") private Event event;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "requester_id") private User requester;
    @Column(nullable = false) private LocalDateTime created;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20) private RequestStatus status;
}
