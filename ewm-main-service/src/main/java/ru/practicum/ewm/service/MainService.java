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
    private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private final CategoryRepository categories;
    private final UserRepository users;
    private final EventRepository events;
    private final CompilationRepository compilations;
    private final ParticipationRequestRepository requests;
    private final StatsClient statsClient;

    private LocalDateTime parseDate(String value) {
        try { return LocalDateTime.parse(value, FORMAT); }
        catch (Exception e) { throw new BadRequestException("Date must have format yyyy-MM-dd HH:mm:ss"); }
    }
    private String date(LocalDateTime value) { return value == null ? null : value.format(FORMAT); }
    private Category category(Long id) { return categories.findById(id).orElseThrow(() -> new NotFoundException("Category with id=" + id + " was not found")); }
    private User user(Long id) { return users.findById(id).orElseThrow(() -> new NotFoundException("User with id=" + id + " was not found")); }
    private Event event(Long id) { return events.findById(id).orElseThrow(() -> new NotFoundException("Event with id=" + id + " was not found")); }
    private Compilation compilation(Long id) { return compilations.findById(id).orElseThrow(() -> new NotFoundException("Compilation with id=" + id + " was not found")); }

    @Transactional public CategoryDto addCategory(NewCategoryDto dto) {
        Category c = new Category(null, dto.name()); return categoryDto(categories.save(c));
    }
    @Transactional public CategoryDto updateCategory(Long id, CategoryDto dto) {
        Category c = category(id); c.setName(dto.name()); return categoryDto(categories.save(c));
    }
    @Transactional public void deleteCategory(Long id) {
        Category c = category(id); if (events.existsByCategoryId(id)) throw new ConflictException("The category is not empty"); categories.delete(c);
    }
    public List<CategoryDto> getCategories(int from, int size) { return categories.findAll(page(from,size,Sort.by("id").ascending())).map(this::categoryDto).getContent(); }
    public CategoryDto getCategory(Long id) { return categoryDto(category(id)); }
    private CategoryDto categoryDto(Category c) { return new CategoryDto(c.getId(), c.getName()); }

    @Transactional public UserDto addUser(NewUserRequest dto) { return userDto(users.save(new User(null,dto.name(),dto.email()))); }
    public List<UserDto> getUsers(List<Long> ids, int from, int size) {
        if (ids != null && !ids.isEmpty()) return users.findAllById(ids).stream().map(this::userDto).toList();
        return users.findAll(page(from,size,Sort.by("id").ascending())).map(this::userDto).getContent();
    }
    @Transactional public void deleteUser(Long id) { users.delete(user(id)); }
    private UserDto userDto(User u) { return new UserDto(u.getId(),u.getName(),u.getEmail()); }
    private UserShortDto userShort(User u) { return new UserShortDto(u.getId(),u.getName()); }

    @Transactional public EventFullDto addEvent(Long userId, NewEventDto dto) {
        LocalDateTime eventDate = parseDate(dto.eventDate());
        if (eventDate.isBefore(LocalDateTime.now().plusHours(2))) throw new ConflictException("Event date must be at least two hours in the future");
        Event e = new Event(); e.setTitle(dto.title()); e.setAnnotation(dto.annotation()); e.setDescription(dto.description());
        e.setCategory(category(dto.category())); e.setInitiator(user(userId)); e.setEventDate(eventDate);
        e.setLat(dto.location().lat()); e.setLon(dto.location().lon()); e.setPaid(Boolean.TRUE.equals(dto.paid()));
        e.setParticipantLimit(dto.participantLimit() == null ? 0 : dto.participantLimit());
        e.setRequestModeration(dto.requestModeration() == null || dto.requestModeration()); e.setState(EventState.PENDING); e.setCreatedOn(LocalDateTime.now());
        return full(events.save(e), 0L, 0L);
    }
    public List<EventShortDto> getUserEvents(Long userId, int from, int size) {
        user(userId); Page<Event> p = events.findAll((root,q,cb)->cb.equal(root.get("initiator").get("id"),userId), page(from,size,Sort.by("id").ascending()));
        return shortDtos(p.getContent(), confirmedCounts(p.getContent()), views(p.getContent()));
    }
    public EventFullDto getUserEvent(Long userId, Long eventId) {
        Event e = event(eventId); if (!e.getInitiator().getId().equals(userId)) throw new NotFoundException("Event with id="+eventId+" was not found");
        return full(e, confirmedCounts(List.of(e)).getOrDefault(e.getId(),0L), views(List.of(e)).getOrDefault(e.getId(), 0L));
    }
    @Transactional public EventFullDto updateUserEvent(Long userId, Long eventId, UpdateEventUserRequest dto) {
        Event e = event(eventId); if (!e.getInitiator().getId().equals(userId)) throw new NotFoundException("Event with id="+eventId+" was not found");
        if (e.getState() != EventState.PENDING && e.getState() != EventState.CANCELED) throw new ConflictException("Only pending or canceled events can be changed");
        if (dto.stateAction() != null && !dto.stateAction().equals("SEND_TO_REVIEW") && !dto.stateAction().equals("CANCEL_REVIEW")) throw new BadRequestException("Unknown stateAction: " + dto.stateAction());
        if (dto.title()!=null) e.setTitle(dto.title()); if(dto.annotation()!=null)e.setAnnotation(dto.annotation()); if(dto.description()!=null)e.setDescription(dto.description());
        if(dto.category()!=null)e.setCategory(category(dto.category())); if(dto.eventDate()!=null){LocalDateTime d=parseDate(dto.eventDate()); if(d.isBefore(LocalDateTime.now().plusHours(2)))throw new ConflictException("Event date must be at least two hours in the future");e.setEventDate(d);}
        if(dto.location()!=null){e.setLat(dto.location().lat());e.setLon(dto.location().lon());} if(dto.paid()!=null)e.setPaid(dto.paid());
        if(dto.participantLimit()!=null)e.setParticipantLimit(dto.participantLimit()); if(dto.requestModeration()!=null)e.setRequestModeration(dto.requestModeration());
        if("SEND_TO_REVIEW".equals(dto.stateAction()))e.setState(EventState.PENDING); else if("CANCEL_REVIEW".equals(dto.stateAction()))e.setState(EventState.CANCELED);
        Event saved = events.save(e);
        return full(saved, requests.countByEventIdAndStatus(saved.getId(),RequestStatus.CONFIRMED), views(List.of(saved)).getOrDefault(saved.getId(), 0L));
    }

    @Transactional public EventFullDto updateAdminEvent(Long eventId, UpdateEventAdminRequest dto) {
        Event e=event(eventId);
        if (dto.stateAction() != null && !dto.stateAction().equals("PUBLISH_EVENT") && !dto.stateAction().equals("REJECT_EVENT")) throw new BadRequestException("Unknown stateAction: " + dto.stateAction());
        if(dto.title()!=null)e.setTitle(dto.title()); if(dto.annotation()!=null)e.setAnnotation(dto.annotation()); if(dto.description()!=null)e.setDescription(dto.description());
        if(dto.category()!=null)e.setCategory(category(dto.category())); if(dto.eventDate()!=null){LocalDateTime d=parseDate(dto.eventDate()); if(d.isBefore(LocalDateTime.now().plusHours(1)))throw new ConflictException("Event date must be at least one hour from publication");e.setEventDate(d);}
        if(dto.location()!=null){e.setLat(dto.location().lat());e.setLon(dto.location().lon());} if(dto.paid()!=null)e.setPaid(dto.paid());
        if(dto.participantLimit()!=null)e.setParticipantLimit(dto.participantLimit()); if(dto.requestModeration()!=null)e.setRequestModeration(dto.requestModeration());
        if("PUBLISH_EVENT".equals(dto.stateAction())){
            if(e.getState()!=EventState.PENDING)throw new ConflictException("Cannot publish the event because it's not in the right state: "+e.getState());
            if(e.getEventDate().isBefore(LocalDateTime.now().plusHours(1)))throw new ConflictException("Event date must be at least one hour from publication");
            e.setState(EventState.PUBLISHED);e.setPublishedOn(LocalDateTime.now());
        }
        else if("REJECT_EVENT".equals(dto.stateAction())){if(e.getState()==EventState.PUBLISHED)throw new ConflictException("Published event cannot be rejected");e.setState(EventState.CANCELED);}
        Event saved = events.save(e);
        return full(saved,requests.countByEventIdAndStatus(eventId,RequestStatus.CONFIRMED),views(List.of(saved)).getOrDefault(eventId, 0L));
    }

    public List<EventFullDto> getAdminEvents(List<Long> userIds,List<String> states,List<Long> categoryIds,String start,String end,int from,int size) {
        LocalDateTime s=start==null?null:parseDate(start), en=end==null?null:parseDate(end);
        if (s != null && en != null && s.isAfter(en)) {
            throw new BadRequestException("rangeStart must not be after rangeEnd");
        }
        Specification<Event> spec=(root,q,cb)->{List<Predicate> ps=new ArrayList<>(); if(userIds!=null&&!userIds.isEmpty())ps.add(root.get("initiator").get("id").in(userIds));
            if(states!=null&&!states.isEmpty())ps.add(root.get("state").in(states.stream().map(v->EventState.valueOf(v.toUpperCase())).toList()));
            if(categoryIds!=null&&!categoryIds.isEmpty())ps.add(root.get("category").get("id").in(categoryIds)); if(s!=null)ps.add(cb.greaterThanOrEqualTo(root.get("eventDate"),s)); if(en!=null)ps.add(cb.lessThanOrEqualTo(root.get("eventDate"),en)); return cb.and(ps.toArray(Predicate[]::new));};
        List<Event> found = events.findAll(spec,page(from,size,Sort.by("id").ascending())).getContent();
        Map<Long,Long> counts = confirmedCounts(found);
        Map<Long,Long> eventViews = views(found);
        return found.stream().map(e->full(e,counts.getOrDefault(e.getId(),0L),eventViews.getOrDefault(e.getId(),0L))).toList();
    }

    public List<EventShortDto> getPublicEvents(String text,List<Long> categoryIds,Boolean paid,String start,String end,Boolean onlyAvailable,String sort,int from,int size,String ip) {
        if (from < 0 || size < 1) throw new BadRequestException("from must be non-negative and size must be positive");
        if (text != null && (text.isEmpty() || text.length() > 7000)) throw new BadRequestException("text length must be between 1 and 7000 characters");
        LocalDateTime now=LocalDateTime.now(), s=start==null?null:parseDate(start), en=end==null?null:parseDate(end);
        if(s==null&&en==null)s=now; if(s!=null&&en!=null&&s.isAfter(en))throw new BadRequestException("rangeStart must not be after rangeEnd");
        if (sort != null && !sort.equals("EVENT_DATE") && !sort.equals("VIEWS")) throw new BadRequestException("Unknown sort: " + sort);
        recordHit(ip, "/events");
        Specification<Event> spec=(root,q,cb)->{List<Predicate> ps=new ArrayList<>();ps.add(cb.equal(root.get("state"),EventState.PUBLISHED));
            if(text!=null&&!text.isBlank()){String pattern="%"+text.toLowerCase()+"%";ps.add(cb.or(cb.like(cb.lower(root.get("annotation")),pattern),cb.like(cb.lower(root.get("description")),pattern)));}
            if(categoryIds!=null&&!categoryIds.isEmpty())ps.add(root.get("category").get("id").in(categoryIds));if(paid!=null)ps.add(cb.equal(root.get("paid"),paid));
            if(s!=null)ps.add(cb.greaterThanOrEqualTo(root.get("eventDate"),s));if(en!=null)ps.add(cb.lessThanOrEqualTo(root.get("eventDate"),en));
            if (Boolean.TRUE.equals(onlyAvailable)) {
                jakarta.persistence.criteria.Subquery<Long> countQuery = q.subquery(Long.class);
                jakarta.persistence.criteria.Root<ParticipationRequest> requestRoot = countQuery.from(ParticipationRequest.class);
                countQuery.select(cb.count(requestRoot));
                countQuery.where(cb.equal(requestRoot.get("event").get("id"), root.get("id")), cb.equal(requestRoot.get("status"), RequestStatus.CONFIRMED));
                ps.add(cb.or(cb.equal(root.get("participantLimit"), 0), cb.greaterThan(root.get("participantLimit").as(Long.class), countQuery)));
            }
            return cb.and(ps.toArray(Predicate[]::new));};
        if (!"VIEWS".equals(sort)) {
            List<Event> selected = events.findAll(spec, page(from, size, Sort.by("eventDate").ascending())).getContent();
            Map<Long,Long> confirmed = confirmedCounts(selected);
            return shortDtos(selected, confirmed, views(selected));
        }
        List<Event> all = events.findAll(spec, Sort.by("eventDate").ascending());
        Map<Long,Long> confirmed = confirmedCounts(all);
        Map<Long,Long> views = views(all);
        all = all.stream().sorted(Comparator.comparingLong((Event e) -> views.getOrDefault(e.getId(), 0L)).reversed()).toList();
        int fromIndex = Math.min(from, all.size()), toIndex = Math.min(fromIndex + size, all.size());
        return shortDtos(all.subList(fromIndex, toIndex), confirmed, views);
    }
    public EventFullDto getPublicEvent(Long id,String ip) {
        Event e=event(id);if(e.getState()!=EventState.PUBLISHED)throw new NotFoundException("Event with id="+id+" was not found");
        recordHit(ip, "/events/"+id);
        Map<Long,Long> v=views(List.of(e));return full(e,requests.countByEventIdAndStatus(id,RequestStatus.CONFIRMED),v.getOrDefault(id,0L));
    }
    private void recordHit(String ip, String uri) {
        try {
            statsClient.hit(new EndpointHitDto(null,"ewm-main-service",uri,ip==null?"unknown":ip,date(LocalDateTime.now())));
        } catch (Exception e) {
            org.slf4j.LoggerFactory.getLogger(MainService.class)
                    .warn("Failed to record statistics hit for endpoint {}: {}", uri, e.getMessage(), e);
        }
    }
    private Map<Long,Long> views(List<Event> list) {
        if(list.isEmpty())return Map.of();
        List<String> uris=list.stream().map(e->"/events/"+e.getId()).toList();
        try {
            List<ViewStatsDto> result=statsClient.getStats(LocalDateTime.of(2000,1,1,0,0),LocalDateTime.now().plusMinutes(1),uris,false);
            Map<Long,Long> out=new HashMap<>();
            for (ViewStatsDto v : result) {
                try {
                    long id=Long.parseLong(v.getUri().substring(v.getUri().lastIndexOf('/')+1));
                    out.put(id,v.getHits());
                } catch (RuntimeException e) {
                    org.slf4j.LoggerFactory.getLogger(MainService.class)
                            .warn("Unable to parse event id from statistics URI {}", v.getUri(), e);
                }
            }
            return out;
        } catch (Exception e) {
            org.slf4j.LoggerFactory.getLogger(MainService.class)
                    .warn("Failed to retrieve event views from statistics service: {}", e.getMessage(), e);
            return Map.of();
        }
    }
    private Map<Long,Long> confirmedCounts(List<Event> list) {
        if(list.isEmpty())return Map.of();List<Long> ids=list.stream().map(Event::getId).toList();Map<Long,Long> result=new HashMap<>();
        for(Object[] row:requests.countConfirmedByEventIds(ids, RequestStatus.CONFIRMED))result.put((Long)row[0],(Long)row[1]);return result;
    }
    private List<EventShortDto> shortDtos(List<Event> list,Map<Long,Long> confirmed,Map<Long,Long> views) {
        return list.stream().map(e->new EventShortDto(e.getAnnotation(),categoryDto(e.getCategory()),confirmed.getOrDefault(e.getId(),0L),date(e.getEventDate()),e.getId(),userShort(e.getInitiator()),e.getPaid(),e.getTitle(),views.getOrDefault(e.getId(),0L))).toList();
    }
    private EventFullDto full(Event e,Long confirmed,Long views) {
        return new EventFullDto(e.getAnnotation(),categoryDto(e.getCategory()),confirmed,date(e.getCreatedOn()),e.getDescription(),date(e.getEventDate()),e.getId(),userShort(e.getInitiator()),new LocationDto(e.getLat(),e.getLon()),e.getPaid(),e.getParticipantLimit(),date(e.getPublishedOn()),e.getRequestModeration(),e.getState().name(),e.getTitle(),views);
    }

    @Transactional public ParticipationRequestDto addRequest(Long userId,Long eventId) {
        User requester=user(userId);Event e=event(eventId);if(e.getInitiator().getId().equals(userId))throw new ConflictException("Initiator cannot request own event");
        if(e.getState()!=EventState.PUBLISHED)throw new ConflictException("Event must be published");
        if(!requests.findByEventIdAndRequesterId(eventId,userId).isEmpty())throw new ConflictException("Request already exists");
        long approved=requests.countByEventIdAndStatus(eventId,RequestStatus.CONFIRMED);if(e.getParticipantLimit()>0&&approved>=e.getParticipantLimit())throw new ConflictException("The participant limit has been reached");
        ParticipationRequest r=new ParticipationRequest();r.setEvent(e);r.setRequester(requester);r.setCreated(LocalDateTime.now());
        r.setStatus(!e.getRequestModeration()||e.getParticipantLimit()==0?RequestStatus.CONFIRMED:RequestStatus.PENDING);return requestDto(requests.save(r));
    }
    public List<ParticipationRequestDto> getUserRequests(Long userId) { user(userId);return requests.findByRequesterId(userId).stream().map(this::requestDto).toList(); }
    @Transactional public ParticipationRequestDto cancelRequest(Long userId,Long requestId) {
        user(userId);ParticipationRequest r=requests.findById(requestId).orElseThrow(()->new NotFoundException("Request with id="+requestId+" was not found"));
        if(!r.getRequester().getId().equals(userId))throw new NotFoundException("Request with id="+requestId+" was not found");r.setStatus(RequestStatus.CANCELED);return requestDto(r);
    }
    public List<ParticipationRequestDto> getEventRequests(Long userId,Long eventId) {
        Event e=event(eventId);if(!e.getInitiator().getId().equals(userId))throw new NotFoundException("Event with id="+eventId+" was not found");return requests.findByEventId(eventId).stream().map(this::requestDto).toList();
    }
    @Transactional public EventRequestStatusUpdateResult updateRequestStatuses(Long userId,Long eventId,EventRequestStatusUpdateRequest dto) {
        Event e=event(eventId);if(!e.getInitiator().getId().equals(userId))throw new NotFoundException("Event with id="+eventId+" was not found");
        if (dto.requestIds() == null || dto.requestIds().isEmpty() || dto.status() == null) throw new BadRequestException("Request ids and status are required");
        RequestStatus target;try{target=RequestStatus.valueOf(dto.status());}catch(Exception ex){throw new BadRequestException("Unknown request status");}
        if(target!=RequestStatus.CONFIRMED&&target!=RequestStatus.REJECTED)throw new BadRequestException("Status must be CONFIRMED or REJECTED");
        List<ParticipationRequest> selected=requests.findAllById(dto.requestIds());if(selected.size()!=dto.requestIds().size()||selected.stream().anyMatch(r->!r.getEvent().getId().equals(eventId)))throw new NotFoundException("Request was not found");
        if(selected.stream().anyMatch(r->r.getStatus()!=RequestStatus.PENDING))throw new ConflictException("Request must have status PENDING");
        long already=requests.countByEventIdAndStatus(eventId,RequestStatus.CONFIRMED);if(target==RequestStatus.CONFIRMED&&e.getParticipantLimit()>0&&already+selected.size()>e.getParticipantLimit())throw new ConflictException("The participant limit has been reached");
        List<ParticipationRequestDto> confirmed=new ArrayList<>(),rejected=new ArrayList<>();
        for(ParticipationRequest r:selected){r.setStatus(target);(target==RequestStatus.CONFIRMED?confirmed:rejected).add(requestDto(r));}
        if(target==RequestStatus.CONFIRMED&&e.getParticipantLimit()>0&&already+selected.size()>=e.getParticipantLimit()){
            for(ParticipationRequest r:requests.findByEventId(eventId))if(r.getStatus()==RequestStatus.PENDING){r.setStatus(RequestStatus.REJECTED);rejected.add(requestDto(r));}
        }
        return new EventRequestStatusUpdateResult(confirmed,rejected);
    }
    private ParticipationRequestDto requestDto(ParticipationRequest r){return new ParticipationRequestDto(date(r.getCreated()),r.getEvent().getId(),r.getId(),r.getRequester().getId(),r.getStatus().name());}

    @Transactional public CompilationDto addCompilation(NewCompilationDto dto) {
        Compilation c=new Compilation();c.setTitle(dto.title());c.setPinned(Boolean.TRUE.equals(dto.pinned()));if(dto.events()!=null&&!dto.events().isEmpty())c.setEvents(resolveEvents(dto.events()));return compilationDto(compilations.save(c));
    }
    @Transactional public CompilationDto updateCompilation(Long id,UpdateCompilationRequest dto) {
        Compilation c=compilation(id);if(dto.title()!=null){if(dto.title().isBlank())throw new BadRequestException("Compilation title must not be blank");c.setTitle(dto.title());}if(dto.pinned()!=null)c.setPinned(dto.pinned());if(dto.events()!=null)c.setEvents(resolveEvents(dto.events()));return compilationDto(c);
    }
    @Transactional public void deleteCompilation(Long id){compilations.delete(compilation(id));}
    public List<CompilationDto> getCompilations(Boolean pinned,int from,int size){Page<Compilation> p=pinned==null?compilations.findAll(page(from,size,Sort.by("id").ascending())):compilations.findByPinned(pinned,page(from,size,Sort.by("id").ascending()));return p.getContent().stream().map(this::compilationDto).toList();}
    public CompilationDto getCompilation(Long id){return compilationDto(compilation(id));}
    private List<Event> resolveEvents(List<Long> ids){if(ids.isEmpty())return new ArrayList<>();List<Event> found=events.findAllById(ids);if(found.size()!=ids.stream().distinct().count())throw new NotFoundException("One or more events were not found");return new ArrayList<>(found);}
    private CompilationDto compilationDto(Compilation c){List<Event> es=c.getEvents();Map<Long,Long> counts=confirmedCounts(es);return new CompilationDto(shortDtos(es,counts,views(es)),c.getId(),c.getPinned(),c.getTitle());}
    private Pageable page(int from,int size,Sort sort){if(from<0||size<1)throw new BadRequestException("from must be non-negative and size must be positive");return new OffsetBasedPageRequest(from,size,sort);}
}
