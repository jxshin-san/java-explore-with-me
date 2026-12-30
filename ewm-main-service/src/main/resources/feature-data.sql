-- Fixed data for the Postman comments feature tests.
-- Loaded only with the feature-test Spring profile.

INSERT INTO users (id, name, email)
VALUES
    (1, 'Comments test author', 'comments-author@example.com'),
    (2, 'Comments test another user', 'comments-other@example.com')
ON CONFLICT (id) DO UPDATE
SET name = EXCLUDED.name,
    email = EXCLUDED.email;

INSERT INTO categories (id, name)
VALUES (1, 'Comments test category')
ON CONFLICT (id) DO UPDATE
SET name = EXCLUDED.name;

INSERT INTO events (
    id,
    title,
    annotation,
    description,
    category_id,
    initiator_id,
    event_date,
    paid,
    participant_limit,
    request_moderation,
    lat,
    lon,
    state,
    created_on,
    published_on
)
VALUES (
    1,
    'Comments test event',
    'Event for automated comments API tests',
    'This event is created by the feature-test SQL fixture and is used only for comments API tests.',
    1,
    1,
    TIMESTAMP '2035-01-01 12:00:00',
    FALSE,
    0,
    FALSE,
    55.7558,
    37.6173,
    'PUBLISHED',
    TIMESTAMP '2026-12-30 00:00:00',
    TIMESTAMP '2026-12-30 00:00:00'
)
ON CONFLICT (id) DO UPDATE
SET title = EXCLUDED.title,
    annotation = EXCLUDED.annotation,
    description = EXCLUDED.description,
    category_id = EXCLUDED.category_id,
    initiator_id = EXCLUDED.initiator_id,
    event_date = EXCLUDED.event_date,
    paid = EXCLUDED.paid,
    participant_limit = EXCLUDED.participant_limit,
    request_moderation = EXCLUDED.request_moderation,
    lat = EXCLUDED.lat,
    lon = EXCLUDED.lon,
    state = EXCLUDED.state,
    created_on = EXCLUDED.created_on,
    published_on = EXCLUDED.published_on;

-- Keep identity sequences ahead of the explicitly inserted IDs.
SELECT setval(pg_get_serial_sequence('users', 'id'), (SELECT MAX(id) FROM users));
SELECT setval(pg_get_serial_sequence('categories', 'id'), (SELECT MAX(id) FROM categories));
SELECT setval(pg_get_serial_sequence('events', 'id'), (SELECT MAX(id) FROM events));
