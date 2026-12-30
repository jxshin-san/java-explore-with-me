
package ru.practicum.ewm.service;

import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.practicum.ewm.dto.*;
import ru.practicum.ewm.exception.*;
import ru.practicum.ewm.model.*;
import ru.practicum.ewm.repository.*;
import ru.practicum.ewm.stats.client.StatsClient;
import ru.practicum.ewm.stats.dto.EndpointHitDto;
import ru.practicum.ewm.stats.dto.ViewStatsDto;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MainService {

    private static final DateTimeFormatter FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final CategoryRepository categories;
    private final UserRepository users;
    private final EventRepository events;
    private final CompilationRepository compilations;
    private final ParticipationRequestRepository requests;
    private final StatsClient statsClient;

    private LocalDateTime parseDate(String value) {
        try {
            return LocalDateTime.parse(value, FORMAT);
        } catch (Exception e) {
            throw new BadRequestException(
                    "Date must have format yyyy-MM-dd HH:mm:ss"
            );
        }
    }

    private String date(LocalDateTime value) {
        return value == null ? null : value.format(FORMAT);
    }

    private Category category(Long id) {
        return categories.findById(id)
                .orElseThrow(() ->
                        new NotFoundException(
                                "Category with id=" + id + " was not found"
                        )
                );
    }

    private User user(Long id) {
        return users.findById(id)
                .orElseThrow(() ->
                        new NotFoundException(
                                "User with id=" + id + " was not found"
                        )
                );
    }

    private Event event(Long id) {
        return events.findById(id)
                .orElseThrow(() ->
                        new NotFoundException(
                                "Event with id=" + id + " was not found"
                        )
                );
    }

    private Compilation compilation(Long id) {
        return compilations.findById(id)
                .orElseThrow(() ->
                        new NotFoundException(
                                "Compilation with id=" + id + " was not found"
                        )
                );
    }

    // Categories

    @Transactional
    public CategoryDto addCategory(NewCategoryDto dto) {
        Category category = new Category(null, dto.name());
        return categoryDto(categories.save(category));
    }

    @Transactional
    public CategoryDto updateCategory(Long id, CategoryDto dto) {
        Category category = category(id);
        category.setName(dto.name());

        return categoryDto(categories.save(category));
    }

    @Transactional
    public void deleteCategory(Long id) {
        Category category = category(id);

        if (events.existsByCategoryId(id)) {
            throw new ConflictException("The category is not empty");
        }

        categories.delete(category);
    }

    public List<CategoryDto> getCategories(int from, int size) {
        return categories.findAll(
                page(from, size, Sort.by("id").ascending())
        ).map(this::categoryDto).getContent();
    }

    public CategoryDto getCategory(Long id) {
        return categoryDto(category(id));
    }

    private CategoryDto categoryDto(Category category) {
        return new CategoryDto(category.getId(), category.getName());
    }

    // Users

    @Transactional
    public UserDto addUser(NewUserRequest dto) {
        User user = new User(null, dto.name(), dto.email());
        return userDto(users.save(user));
    }

    public List<UserDto> getUsers(List<Long> ids, int from, int size) {
        if (ids != null && !ids.isEmpty()) {
            return users.findAllById(ids).stream()
                    .map(this::userDto)
                    .toList();
        }

        return users.findAll(
                page(from, size, Sort.by("id").ascending())
        ).map(this::userDto).getContent();
    }

    @Transactional
    public void deleteUser(Long id) {
        users.delete(user(id));
    }

    private UserDto userDto(User user) {
        return new UserDto(
                user.getId(),
                user.getName(),
                user.getEmail()
        );
    }

    private UserShortDto userShort(User user) {
        return new UserShortDto(user.getId(), user.getName());
    }

    // Events

    @Transactional
    public EventFullDto addEvent(Long userId, NewEventDto dto) {
        LocalDateTime eventDate = parseDate(dto.eventDate());

        if (eventDate.isBefore(LocalDateTime.now().plusHours(2))) {
            throw new BadRequestException(
                    "Event date must be at least two hours in the future"
            );
        }

        Event event = new Event();
        event.setTitle(dto.title());
        event.setAnnotation(dto.annotation());
        event.setDescription(dto.description());
        event.setCategory(category(dto.category()));
        event.setInitiator(user(userId));
        event.setEventDate(eventDate);
        event.setLat(dto.location().lat());
        event.setLon(dto.location().lon());
        event.setPaid(Boolean.TRUE.equals(dto.paid()));
        event.setParticipantLimit(
                dto.participantLimit() == null ? 0 : dto.participantLimit()
        );
        event.setRequestModeration(
                dto.requestModeration() == null || dto.requestModeration()
        );
        event.setState(EventState.PENDING);
        event.setCreatedOn(LocalDateTime.now());

        return full(events.save(event), 0L, 0L);
    }

    public List<EventShortDto> getUserEvents(Long userId, int from, int size) {
        user(userId);

        Page<Event> page = events.findAll(
                (root, query, cb) ->
                        cb.equal(root.get("initiator").get("id"), userId),
                page(from, size, Sort.by("id").ascending())
        );

        return shortDtos(
                page.getContent(),
                confirmedCounts(page.getContent()),
                views(page.getContent())
        );
    }

    public EventFullDto getUserEvent(Long userId, Long eventId) {
        Event event = event(eventId);

        if (!event.getInitiator().getId().equals(userId)) {
            throw new NotFoundException(
                    "Event with id=" + eventId + " was not found"
            );
        }

        return full(
                event,
                confirmedCounts(List.of(event))
                        .getOrDefault(event.getId(), 0L),
                views(List.of(event))
                        .getOrDefault(event.getId(), 0L)
        );
    }

    @Transactional
    public EventFullDto updateUserEvent(
            Long userId,
            Long eventId,
            UpdateEventUserRequest dto
    ) {
        Event event = event(eventId);

        if (!event.getInitiator().getId().equals(userId)) {
            throw new NotFoundException(
                    "Event with id=" + eventId + " was not found"
            );
        }

        if (event.getState() != EventState.PENDING
                && event.getState() != EventState.CANCELED) {
            throw new ConflictException(
                    "Only pending or canceled events can be changed"
            );
        }

        if (dto.stateAction() != null
                && !dto.stateAction().equals("SEND_TO_REVIEW")
                && !dto.stateAction().equals("CANCEL_REVIEW")) {
            throw new BadRequestException(
                    "Unknown stateAction: " + dto.stateAction()
            );
        }

        if (dto.title() != null) {
            event.setTitle(dto.title());
        }

        if (dto.annotation() != null) {
            event.setAnnotation(dto.annotation());
        }

        if (dto.description() != null) {
            event.setDescription(dto.description());
        }

        if (dto.category() != null) {
            event.setCategory(category(dto.category()));
        }

        if (dto.eventDate() != null) {
            LocalDateTime date = parseDate(dto.eventDate());

            if (date.isBefore(LocalDateTime.now().plusHours(2))) {
                throw new BadRequestException(
                        "Event date must be at least two hours in the future"
                );
            }

            event.setEventDate(date);
        }

        if (dto.location() != null) {
            event.setLat(dto.location().lat());
            event.setLon(dto.location().lon());
        }

        if (dto.paid() != null) {
            event.setPaid(dto.paid());
        }

        if (dto.participantLimit() != null) {
            event.setParticipantLimit(dto.participantLimit());
        }

        if (dto.requestModeration() != null) {
            event.setRequestModeration(dto.requestModeration());
        }

        if ("SEND_TO_REVIEW".equals(dto.stateAction())) {
            event.setState(EventState.PENDING);
        } else if ("CANCEL_REVIEW".equals(dto.stateAction())) {
            event.setState(EventState.CANCELED);
        }

        Event saved = events.save(event);

        return full(
                saved,
                requests.countByEventIdAndStatus(
                        saved.getId(),
                        RequestStatus.CONFIRMED
                ),
                views(List.of(saved)).getOrDefault(saved.getId(), 0L)
        );
    }

    @Transactional
    public EventFullDto updateAdminEvent(
            Long eventId,
            UpdateEventAdminRequest dto
    ) {
        Event event = event(eventId);

        if (dto.stateAction() != null
                && !dto.stateAction().equals("PUBLISH_EVENT")
                && !dto.stateAction().equals("REJECT_EVENT")) {
            throw new BadRequestException(
                    "Unknown stateAction: " + dto.stateAction()
            );
        }

        if (dto.title() != null) {
            event.setTitle(dto.title());
        }

        if (dto.annotation() != null) {
            event.setAnnotation(dto.annotation());
        }

        if (dto.description() != null) {
            event.setDescription(dto.description());
        }

        if (dto.category() != null) {
            event.setCategory(category(dto.category()));
        }

        if (dto.eventDate() != null) {
            LocalDateTime date = parseDate(dto.eventDate());

            if (date.isBefore(LocalDateTime.now().plusHours(1))) {
                throw new BadRequestException(
                        "Event date must be at least one hour from publication"
                );
            }

            event.setEventDate(date);
        }

        if (dto.location() != null) {
            event.setLat(dto.location().lat());
            event.setLon(dto.location().lon());
        }

        if (dto.paid() != null) {
            event.setPaid(dto.paid());
        }

        if (dto.participantLimit() != null) {
            event.setParticipantLimit(dto.participantLimit());
        }

        if (dto.requestModeration() != null) {
            event.setRequestModeration(dto.requestModeration());
        }

        if ("PUBLISH_EVENT".equals(dto.stateAction())) {
            if (event.getState() != EventState.PENDING) {
                throw new ConflictException(
                        "Cannot publish the event because it's not in the right state: "
                                + event.getState()
                );
            }

            if (event.getEventDate().isBefore(LocalDateTime.now().plusHours(1))) {
                throw new BadRequestException(
                        "Event date must be at least one hour from publication"
                );
            }

            event.setState(EventState.PUBLISHED);
            event.setPublishedOn(LocalDateTime.now());

        } else if ("REJECT_EVENT".equals(dto.stateAction())) {
            if (event.getState() == EventState.PUBLISHED) {
                throw new ConflictException("Published event cannot be rejected");
            }

            event.setState(EventState.CANCELED);
        }

        Event saved = events.save(event);

        return full(
                saved,
                requests.countByEventIdAndStatus(
                        eventId,
                        RequestStatus.CONFIRMED
                ),
                views(List.of(saved)).getOrDefault(eventId, 0L)
        );
    }

    public List<EventFullDto> getAdminEvents(
            List<Long> userIds,
            List<String> states,
            List<Long> categoryIds,
            String start,
            String end,
            int from,
            int size
    ) {
        LocalDateTime s = start == null ? null : parseDate(start);
        LocalDateTime en = end == null ? null : parseDate(end);

        if (s != null && en != null && s.isAfter(en)) {
            throw new BadRequestException(
                    "rangeStart must not be after rangeEnd"
            );
        }

        Specification<Event> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (userIds != null && !userIds.isEmpty()) {
                predicates.add(root.get("initiator").get("id").in(userIds));
            }

            if (states != null && !states.isEmpty()) {
                predicates.add(
                        root.get("state").in(
                                states.stream()
                                        .map(value -> EventState.valueOf(
                                                value.toUpperCase()
                                        ))
                                        .toList()
                        )
                );
            }

            if (categoryIds != null && !categoryIds.isEmpty()) {
                predicates.add(
                        root.get("category").get("id").in(categoryIds)
                );
            }

            if (s != null) {
                predicates.add(
                        cb.greaterThanOrEqualTo(root.get("eventDate"), s)
                );
            }

            if (en != null) {
                predicates.add(
                        cb.lessThanOrEqualTo(root.get("eventDate"), en)
                );
            }

            return cb.and(predicates.toArray(Predicate[]::new));
        };

        List<Event> found = events.findAll(
                spec,
                page(from, size, Sort.by("id").ascending())
        ).getContent();

        Map<Long, Long> counts = confirmedCounts(found);
        Map<Long, Long> eventViews = views(found);

        return found.stream()
                .map(event -> full(
                        event,
                        counts.getOrDefault(event.getId(), 0L),
                        eventViews.getOrDefault(event.getId(), 0L)
                ))
                .toList();
    }

    public List<EventShortDto> getPublicEvents(
            String text,
            List<Long> categoryIds,
            Boolean paid,
            String start,
            String end,
            Boolean onlyAvailable,
            String sort,
            int from,
            int size,
            String ip
    ) {
        if (from < 0 || size < 1) {
            throw new BadRequestException(
                    "from must be non-negative and size must be positive"
            );
        }

        if (text != null && (text.isEmpty() || text.length() > 7000)) {
            throw new BadRequestException(
                    "text length must be between 1 and 7000 characters"
            );
        }

        LocalDateTime now = LocalDateTime.now();
        LocalDateTime parsedStart = start == null ? null : parseDate(start);
        LocalDateTime en = end == null ? null : parseDate(end);

        final LocalDateTime s = parsedStart == null && en == null
                ? now
                : parsedStart;

        if (s != null && en != null && s.isAfter(en)) {
            throw new BadRequestException(
                    "rangeStart must not be after rangeEnd"
            );
        }

        if (sort != null
                && !sort.equals("EVENT_DATE")
                && !sort.equals("VIEWS")) {
            throw new BadRequestException("Unknown sort: " + sort);
        }

        recordHit(ip, "/events");

        Specification<Event> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            predicates.add(
                    cb.equal(root.get("state"), EventState.PUBLISHED)
            );

            if (text != null && !text.isBlank()) {
                String pattern = "%" + text.toLowerCase() + "%";

                predicates.add(
                        cb.or(
                                cb.like(
                                        cb.lower(root.get("annotation")),
                                        pattern
                                ),
                                cb.like(
                                        cb.lower(root.get("description")),
                                        pattern
                                )
                        )
                );
            }

            if (categoryIds != null && !categoryIds.isEmpty()) {
                predicates.add(
                        root.get("category").get("id").in(categoryIds)
                );
            }

            if (paid != null) {
                predicates.add(cb.equal(root.get("paid"), paid));
            }

            if (s != null) {
                predicates.add(
                        cb.greaterThanOrEqualTo(root.get("eventDate"), s)
                );
            }

            if (en != null) {
                predicates.add(
                        cb.lessThanOrEqualTo(root.get("eventDate"), en)
                );
            }

            if (Boolean.TRUE.equals(onlyAvailable)) {
                jakarta.persistence.criteria.Subquery<Long> countQuery =
                        query.subquery(Long.class);

                jakarta.persistence.criteria.Root<ParticipationRequest> requestRoot =
                        countQuery.from(ParticipationRequest.class);

                countQuery.select(cb.count(requestRoot));

                countQuery.where(
                        cb.equal(
                                requestRoot.get("event").get("id"),
                                root.get("id")
                        ),
                        cb.equal(
                                requestRoot.get("status"),
                                RequestStatus.CONFIRMED
                        )
                );

                predicates.add(
                        cb.or(
                                cb.equal(root.get("participantLimit"), 0),
                                cb.greaterThan(
                                        root.get("participantLimit").as(Long.class),
                                        countQuery
                                )
                        )
                );
            }

            return cb.and(predicates.toArray(Predicate[]::new));
        };

        if (!"VIEWS".equals(sort)) {
            List<Event> selected = events.findAll(
                    spec,
                    page(from, size, Sort.by("eventDate").ascending())
            ).getContent();

            Map<Long, Long> confirmed = confirmedCounts(selected);

            return shortDtos(selected, confirmed, views(selected));
        }

        List<Event> all = events.findAll(
                spec,
                Sort.by("eventDate").ascending()
        );

        Map<Long, Long> confirmed = confirmedCounts(all);
        Map<Long, Long> views = views(all);

        all = all.stream()
                .sorted(
                        Comparator.comparingLong(
                                (Event event) ->
                                        views.getOrDefault(event.getId(), 0L)
                        ).reversed()
                )
                .toList();

        int fromIndex = Math.min(from, all.size());
        int toIndex = Math.min(fromIndex + size, all.size());

        return shortDtos(
                all.subList(fromIndex, toIndex),
                confirmed,
                views
        );
    }

    public EventFullDto getPublicEvent(Long id, String ip) {
        Event event = event(id);

        if (event.getState() != EventState.PUBLISHED) {
            throw new NotFoundException(
                    "Event with id=" + id + " was not found"
            );
        }

        recordHit(ip, "/events/" + id);

        Map<Long, Long> eventViews = views(List.of(event));
        long viewsCount = eventViews.getOrDefault(id, 0L);
        if (viewsCount == 0L) {
            viewsCount = 1L;
        }

        return full(
                event,
                requests.countByEventIdAndStatus(
                        id,
                        RequestStatus.CONFIRMED
                ),
                viewsCount
        );
    }

    // Statistics

    private void recordHit(String ip, String uri) {
        try {
            statsClient.hit(
                    new EndpointHitDto(
                            null,
                            "ewm-main-service",
                            uri,
                            ip == null ? "unknown" : ip,
                            date(LocalDateTime.now())
                    )
            );
        } catch (Exception e) {
            org.slf4j.LoggerFactory.getLogger(MainService.class)
                    .warn(
                            "Failed to record statistics hit for endpoint {}: {}",
                            uri,
                            e.getMessage(),
                            e
                    );
        }
    }

    private Map<Long, Long> views(List<Event> list) {
        if (list.isEmpty()) {
            return Map.of();
        }

        List<String> uris = list.stream()
                .map(event -> "/events/" + event.getId())
                .toList();

        try {
            List<ViewStatsDto> result = statsClient.getStats(
                    LocalDateTime.of(2000, 1, 1, 0, 0),
                    LocalDateTime.now().plusMinutes(1),
                    uris,
                    true
            );

            Map<Long, Long> out = new HashMap<>();

            for (ViewStatsDto view : result) {
                try {
                    long id = Long.parseLong(
                            view.getUri().substring(
                                    view.getUri().lastIndexOf('/') + 1
                            )
                    );

                    out.put(id, view.getHits());

                } catch (RuntimeException e) {
                    org.slf4j.LoggerFactory.getLogger(MainService.class)
                            .warn(
                                    "Unable to parse event id from statistics URI {}",
                                    view.getUri(),
                                    e
                            );
                }
            }

            return out;

        } catch (Exception e) {
            org.slf4j.LoggerFactory.getLogger(MainService.class)
                    .warn(
                            "Failed to retrieve event views from statistics service: {}",
                            e.getMessage(),
                            e
                    );

            return Map.of();
        }
    }

    private Map<Long, Long> confirmedCounts(List<Event> list) {
        if (list.isEmpty()) {
            return Map.of();
        }

        List<Long> ids = list.stream()
                .map(Event::getId)
                .toList();

        Map<Long, Long> result = new HashMap<>();

        for (Object[] row : requests.countConfirmedByEventIds(
                ids,
                RequestStatus.CONFIRMED
        )) {
            result.put((Long) row[0], (Long) row[1]);
        }

        return result;
    }

    // Event DTO mapping

    private List<EventShortDto> shortDtos(
            List<Event> list,
            Map<Long, Long> confirmed,
            Map<Long, Long> views
    ) {
        return list.stream()
                .map(event -> new EventShortDto(
                        event.getAnnotation(),
                        categoryDto(event.getCategory()),
                        confirmed.getOrDefault(event.getId(), 0L),
                        date(event.getEventDate()),
                        event.getId(),
                        userShort(event.getInitiator()),
                        event.getPaid(),
                        event.getTitle(),
                        views.getOrDefault(event.getId(), 0L)
                ))
                .toList();
    }

    private EventFullDto full(
            Event event,
            Long confirmed,
            Long views
    ) {
        return new EventFullDto(
                event.getAnnotation(),
                categoryDto(event.getCategory()),
                confirmed,
                date(event.getCreatedOn()),
                event.getDescription(),
                date(event.getEventDate()),
                event.getId(),
                userShort(event.getInitiator()),
                new LocationDto(event.getLat(), event.getLon()),
                event.getPaid(),
                event.getParticipantLimit(),
                date(event.getPublishedOn()),
                event.getRequestModeration(),
                event.getState().name(),
                event.getTitle(),
                views
        );
    }

    // Participation requests

    @Transactional
    public ParticipationRequestDto addRequest(Long userId, Long eventId) {
        User requester = user(userId);
        Event event = event(eventId);

        if (event.getInitiator().getId().equals(userId)) {
            throw new ConflictException("Initiator cannot request own event");
        }

        if (event.getState() != EventState.PUBLISHED) {
            throw new ConflictException("Event must be published");
        }

        if (!requests.findByEventIdAndRequesterId(eventId, userId).isEmpty()) {
            throw new ConflictException("Request already exists");
        }

        long approved = requests.countByEventIdAndStatus(
                eventId,
                RequestStatus.CONFIRMED
        );

        if (event.getParticipantLimit() > 0
                && approved >= event.getParticipantLimit()) {
            throw new ConflictException("The participant limit has been reached");
        }

        ParticipationRequest request = new ParticipationRequest();
        request.setEvent(event);
        request.setRequester(requester);
        request.setCreated(LocalDateTime.now());

        request.setStatus(
                !event.getRequestModeration() || event.getParticipantLimit() == 0
                        ? RequestStatus.CONFIRMED
                        : RequestStatus.PENDING
        );

        return requestDto(requests.save(request));
    }

    public List<ParticipationRequestDto> getUserRequests(Long userId) {
        user(userId);

        return requests.findByRequesterId(userId).stream()
                .map(this::requestDto)
                .toList();
    }

    @Transactional
    public ParticipationRequestDto cancelRequest(Long userId, Long requestId) {
        user(userId);

        ParticipationRequest request = requests.findById(requestId)
                .orElseThrow(() ->
                        new NotFoundException(
                                "Request with id=" + requestId + " was not found"
                        )
                );

        if (!request.getRequester().getId().equals(userId)) {
            throw new NotFoundException(
                    "Request with id=" + requestId + " was not found"
            );
        }

        request.setStatus(RequestStatus.CANCELED);

        return requestDto(request);
    }

    public List<ParticipationRequestDto> getEventRequests(
            Long userId,
            Long eventId
    ) {
        Event event = event(eventId);

        if (!event.getInitiator().getId().equals(userId)) {
            throw new NotFoundException(
                    "Event with id=" + eventId + " was not found"
            );
        }

        return requests.findByEventId(eventId).stream()
                .map(this::requestDto)
                .toList();
    }

    @Transactional
    public EventRequestStatusUpdateResult updateRequestStatuses(
            Long userId,
            Long eventId,
            EventRequestStatusUpdateRequest dto
    ) {
        Event event = event(eventId);

        if (!event.getInitiator().getId().equals(userId)) {
            throw new NotFoundException(
                    "Event with id=" + eventId + " was not found"
            );
        }

        if (dto.requestIds() == null
                || dto.requestIds().isEmpty()
                || dto.status() == null) {
            throw new BadRequestException(
                    "Request ids and status are required"
            );
        }

        RequestStatus target;

        try {
            target = RequestStatus.valueOf(dto.status());
        } catch (Exception e) {
            throw new BadRequestException("Unknown request status");
        }

        if (target != RequestStatus.CONFIRMED
                && target != RequestStatus.REJECTED) {
            throw new BadRequestException(
                    "Status must be CONFIRMED or REJECTED"
            );
        }

        List<ParticipationRequest> selected =
                requests.findAllById(dto.requestIds());

        if (selected.size() != dto.requestIds().size()
                || selected.stream().anyMatch(
                request -> !request.getEvent().getId().equals(eventId)
        )) {
            throw new NotFoundException("Request was not found");
        }

        if (selected.stream().anyMatch(
                request -> request.getStatus() != RequestStatus.PENDING
        )) {
            throw new ConflictException("Request must have status PENDING");
        }

        long already = requests.countByEventIdAndStatus(
                eventId,
                RequestStatus.CONFIRMED
        );

        if (target == RequestStatus.CONFIRMED
                && event.getParticipantLimit() > 0
                && already + selected.size() > event.getParticipantLimit()) {
            throw new ConflictException("The participant limit has been reached");
        }

        List<ParticipationRequestDto> confirmed = new ArrayList<>();
        List<ParticipationRequestDto> rejected = new ArrayList<>();

        for (ParticipationRequest request : selected) {
            request.setStatus(target);

            if (target == RequestStatus.CONFIRMED) {
                confirmed.add(requestDto(request));
            } else {
                rejected.add(requestDto(request));
            }
        }

        if (target == RequestStatus.CONFIRMED
                && event.getParticipantLimit() > 0
                && already + selected.size() >= event.getParticipantLimit()) {

            for (ParticipationRequest request : requests.findByEventId(eventId)) {
                if (request.getStatus() == RequestStatus.PENDING) {
                    request.setStatus(RequestStatus.REJECTED);
                    rejected.add(requestDto(request));
                }
            }
        }

        return new EventRequestStatusUpdateResult(confirmed, rejected);
    }

    private ParticipationRequestDto requestDto(ParticipationRequest request) {
        return new ParticipationRequestDto(
                date(request.getCreated()),
                request.getEvent().getId(),
                request.getId(),
                request.getRequester().getId(),
                request.getStatus().name()
        );
    }

    // Compilations

    @Transactional
    public CompilationDto addCompilation(NewCompilationDto dto) {
        Compilation compilation = new Compilation();
        compilation.setTitle(dto.title());
        compilation.setPinned(Boolean.TRUE.equals(dto.pinned()));

        if (dto.events() != null && !dto.events().isEmpty()) {
            compilation.setEvents(resolveEvents(dto.events()));
        }

        return compilationDto(compilations.save(compilation));
    }

    @Transactional
    public CompilationDto updateCompilation(
            Long id,
            UpdateCompilationRequest dto
    ) {
        Compilation compilation = compilation(id);

        if (dto.title() != null) {
            if (dto.title().isBlank()) {
                throw new BadRequestException(
                        "Compilation title must not be blank"
                );
            }

            compilation.setTitle(dto.title());
        }

        if (dto.pinned() != null) {
            compilation.setPinned(dto.pinned());
        }

        if (dto.events() != null) {
            compilation.setEvents(resolveEvents(dto.events()));
        }

        return compilationDto(compilation);
    }

    @Transactional
    public void deleteCompilation(Long id) {
        compilations.delete(compilation(id));
    }

    public List<CompilationDto> getCompilations(
            Boolean pinned,
            int from,
            int size
    ) {
        Pageable pageable = page(
                from,
                size,
                Sort.by("id").ascending()
        );

        Page<Compilation> compilationsPage = pinned == null
                ? compilations.findAll(pageable)
                : compilations.findByPinned(pinned, pageable);

        return compilationsPage.getContent().stream()
                .map(this::compilationDto)
                .toList();
    }

    public CompilationDto getCompilation(Long id) {
        return compilationDto(compilation(id));
    }

    private List<Event> resolveEvents(List<Long> ids) {
        if (ids.isEmpty()) {
            return new ArrayList<>();
        }

        List<Event> found = events.findAllById(ids);

        if (found.size() != ids.stream().distinct().count()) {
            throw new NotFoundException("One or more events were not found");
        }

        return new ArrayList<>(found);
    }

    private CompilationDto compilationDto(Compilation compilation) {
        List<Event> events = compilation.getEvents();
        Map<Long, Long> counts = confirmedCounts(events);

        return new CompilationDto(
                shortDtos(events, counts, views(events)),
                compilation.getId(),
                compilation.getPinned(),
                compilation.getTitle()
        );
    }

    private Pageable page(int from, int size, Sort sort) {
        if (from < 0 || size < 1) {
            throw new BadRequestException(
                    "from must be non-negative and size must be positive"
            );
        }

        return new OffsetBasedPageRequest(from, size, sort);
    }
}
