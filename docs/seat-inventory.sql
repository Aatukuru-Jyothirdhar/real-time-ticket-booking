-- Optional PostgreSQL lab for the roadmap. Run once in a NEW learning database.
-- The in-memory Java starter never reads this file.
-- For Flyway, split the schema and sample data at the marker near the end.

CREATE TABLE shows (
    id bigint PRIMARY KEY,
    title text NOT NULL,
    starts_at timestamptz NOT NULL,
    venue text NOT NULL,
    time_zone text NOT NULL,
    currency char(3) NOT NULL
);

-- A server-assigned UUID can represent a guest now and an account later.
-- It is also a row we can lock to serialize one buyer's requests.
CREATE TABLE buyers (
    id uuid PRIMARY KEY
);

CREATE TABLE holds (
    id uuid PRIMARY KEY,
    show_id bigint NOT NULL REFERENCES shows,
    buyer_id uuid NOT NULL REFERENCES buyers,
    expires_at timestamptz NOT NULL,
    UNIQUE (show_id, id)
);
CREATE INDEX holds_for_buyer ON holds(buyer_id, show_id, expires_at);

CREATE TABLE bookings (
    id uuid PRIMARY KEY,
    show_id bigint NOT NULL,
    hold_id uuid NOT NULL UNIQUE,
    total_cents integer NOT NULL CHECK (total_cents >= 0),
    confirmed_at timestamptz NOT NULL,
    cancelled_at timestamptz,
    UNIQUE (show_id, id),
    FOREIGN KEY (show_id, hold_id) REFERENCES holds(show_id, id)
);

-- One mutable inventory row per seat and performance.
-- An empty row is available. An expired hold also counts as available.
CREATE TABLE show_seats (
    show_id bigint NOT NULL REFERENCES shows,
    seat_id text NOT NULL,
    price_cents integer NOT NULL CHECK (price_cents >= 0),
    hold_id uuid,
    booking_id uuid,
    PRIMARY KEY (show_id, seat_id),
    FOREIGN KEY (show_id, hold_id) REFERENCES holds(show_id, id),
    FOREIGN KEY (show_id, booking_id) REFERENCES bookings(show_id, id),
    CHECK (hold_id IS NULL OR booking_id IS NULL)
);
CREATE INDEX seats_by_hold ON show_seats(hold_id) WHERE hold_id IS NOT NULL;

-- Keep the original group and quote even after release, expiry or cancellation.
CREATE TABLE hold_items (
    show_id bigint NOT NULL,
    hold_id uuid NOT NULL,
    seat_id text NOT NULL,
    price_cents integer NOT NULL CHECK (price_cents >= 0),
    PRIMARY KEY (hold_id, seat_id),
    FOREIGN KEY (show_id, hold_id) REFERENCES holds(show_id, id),
    FOREIGN KEY (show_id, seat_id) REFERENCES show_seats(show_id, seat_id)
);

-- SAMPLE DATA. Use only in a demo database.
INSERT INTO shows VALUES
    (1, 'The Blue Hour Quartet', '2027-04-17 20:00:00-05', 'Meridian Hall, Chicago', 'America/Chicago', 'USD');

INSERT INTO show_seats (show_id, seat_id, price_cents)
SELECT 1, row_name || n,
       CASE WHEN row_name IN ('A', 'B') THEN 8500
            WHEN row_name IN ('C', 'D') THEN 6500 ELSE 4500 END
FROM unnest(ARRAY['A','B','C','D','E']) AS r(row_name)
CROSS JOIN generate_series(1, 10) AS numbers(n);

-- Create one example booking for each of the nine occupied seats.
DO $$
DECLARE
    buyer uuid := gen_random_uuid();
    h uuid;
    b uuid;
    seat record;
BEGIN
    INSERT INTO buyers VALUES (buyer);
    FOR seat IN SELECT * FROM show_seats WHERE show_id = 1
        AND seat_id IN ('A4','A5','B2','B8','C6','C7','C8','D3','E9')
    LOOP
        h := gen_random_uuid();
        b := gen_random_uuid();
        INSERT INTO holds VALUES (h, 1, buyer, CURRENT_TIMESTAMP - INTERVAL '1 day');
        INSERT INTO hold_items VALUES (1, h, seat.seat_id, seat.price_cents);
        INSERT INTO bookings VALUES (b, 1, h, seat.price_cents, CURRENT_TIMESTAMP - INTERVAL '2 days', NULL);
        UPDATE show_seats SET booking_id = b
        WHERE show_id = 1 AND seat_id = seat.seat_id;
    END LOOP;
END $$;
