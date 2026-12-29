package ru.practicum.ewm.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "events", indexes = {
        @Index(name = "idx_event_state_date", columnList = "state,event_date"),
        @Index(name = "idx_event_category", columnList = "category_id"),
        @Index(name = "idx_event_initiator", columnList = "initiator_id")
})
@Getter @Setter @NoArgsConstructor
public class Event {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable = false, length = 120) private String title;
    @Column(nullable = false, length = 2000) private String annotation;
    @Column(nullable = false, length = 7000) private String description;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "category_id") private Category category;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "initiator_id") private User initiator;
    @Column(name = "event_date", nullable = false) private LocalDateTime eventDate;
    @Column(nullable = false) private Boolean paid = false;
    @Column(name = "participant_limit", nullable = false) private Integer participantLimit = 0;
    @Column(name = "request_moderation", nullable = false) private Boolean requestModeration = true;
    @Column(nullable = false) private Double lat;
    @Column(nullable = false) private Double lon;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20) private EventState state = EventState.PENDING;
    @Column(name = "created_on", nullable = false) private LocalDateTime createdOn;
    @Column(name = "published_on") private LocalDateTime publishedOn;
}
