CREATE TABLE diary_visit (
    owner varchar(32) NOT NULL REFERENCES diary_account(username),
    id uuid NOT NULL,
    position bigint GENERATED ALWAYS AS IDENTITY,
    visit_date date NOT NULL,
    doctor varchar(160) NOT NULL CHECK (btrim(doctor) <> ''),
    note varchar(4000) NOT NULL,
    PRIMARY KEY (owner, id)
);

CREATE TABLE diary_visit_attachment (
    owner varchar(32) NOT NULL,
    visit_id uuid NOT NULL,
    pdf bytea NOT NULL CHECK (octet_length(pdf) BETWEEN 5 AND 5242880
        AND substring(pdf FROM 1 FOR 5) = decode('255044462d', 'hex')),
    PRIMARY KEY (owner, visit_id),
    FOREIGN KEY (owner, visit_id) REFERENCES diary_visit(owner, id) ON DELETE CASCADE
);

CREATE TABLE diary_measurement (
    owner varchar(32) NOT NULL REFERENCES diary_account(username),
    id uuid NOT NULL,
    position bigint GENERATED ALWAYS AS IDENTITY,
    measured_at timestamp NOT NULL,
    metric text NOT NULL CHECK (metric IN ('PULSE', 'SYS', 'DIA', 'GLUCOSE')),
    reading double precision NOT NULL CHECK (reading > 0 AND reading < 'Infinity'::double precision),
    lower_bound double precision CHECK (lower_bound >= 0 AND lower_bound < 'Infinity'::double precision),
    upper_bound double precision CHECK (upper_bound >= 0 AND upper_bound < 'Infinity'::double precision),
    context varchar(100),
    CHECK (lower_bound <= upper_bound),
    PRIMARY KEY (owner, id)
);

CREATE TABLE diary_meal (
    owner varchar(32) NOT NULL REFERENCES diary_account(username),
    id uuid NOT NULL,
    position bigint GENERATED ALWAYS AS IDENTITY,
    eaten_at timestamp NOT NULL,
    food varchar(150) NOT NULL CHECK (btrim(food) <> ''),
    grams double precision NOT NULL CHECK (grams > 0 AND grams < 'Infinity'::double precision),
    kcal_per_100g double precision NOT NULL CHECK (kcal_per_100g >= 0 AND kcal_per_100g < 'Infinity'::double precision),
    protein_per_100g double precision NOT NULL CHECK (protein_per_100g >= 0 AND protein_per_100g < 'Infinity'::double precision),
    fat_per_100g double precision NOT NULL CHECK (fat_per_100g >= 0 AND fat_per_100g < 'Infinity'::double precision),
    carbs_per_100g double precision NOT NULL CHECK (carbs_per_100g >= 0 AND carbs_per_100g < 'Infinity'::double precision),
    source varchar(40),
    meal_type text CHECK (meal_type IN ('BREAKFAST', 'LUNCH', 'SNACK', 'DINNER')),
    PRIMARY KEY (owner, id)
);

CREATE TABLE diary_medication_schedule (
    owner varchar(32) NOT NULL REFERENCES diary_account(username),
    id uuid NOT NULL,
    position bigint GENERATED ALWAYS AS IDENTITY,
    medicine varchar(150) NOT NULL CHECK (btrim(medicine) <> ''),
    take_at time NOT NULL,
    start_date date NOT NULL,
    end_date date NOT NULL,
    zone_id text NOT NULL CHECK (btrim(zone_id) <> ''),
    CHECK (start_date <= end_date),
    PRIMARY KEY (owner, id)
);

CREATE TABLE diary_planned_activity (
    owner varchar(32) NOT NULL REFERENCES diary_account(username),
    id uuid NOT NULL,
    position bigint GENERATED ALWAYS AS IDENTITY,
    activity text NOT NULL CHECK (activity IN ('DOCTOR', 'RUNNING', 'GYM', 'SWIMMING', 'OTHER')),
    starts_at timestamp NOT NULL,
    zone_id varchar(80) NOT NULL CHECK (btrim(zone_id) <> ''),
    title varchar(80),
    calories integer CHECK (calories BETWEEN 1 AND 20000 AND activity <> 'DOCTOR'),
    PRIMARY KEY (owner, id)
);

CREATE INDEX diary_visit_owner_date_idx ON diary_visit(owner, visit_date);
CREATE INDEX diary_measurement_owner_date_idx ON diary_measurement(owner, measured_at);
CREATE INDEX diary_meal_owner_date_idx ON diary_meal(owner, eaten_at);
CREATE INDEX diary_medication_schedule_owner_end_idx ON diary_medication_schedule(owner, end_date);
CREATE INDEX diary_medication_schedule_end_idx ON diary_medication_schedule(end_date);
CREATE INDEX diary_planned_activity_owner_start_idx ON diary_planned_activity(owner, starts_at);
CREATE INDEX diary_planned_activity_start_idx ON diary_planned_activity(starts_at);

ALTER TABLE diary_nutrition_goal ADD CONSTRAINT diary_nutrition_goal_finite_check CHECK (
    kcal < 'Infinity'::numeric AND protein < 'Infinity'::numeric
    AND fat < 'Infinity'::numeric AND carbs < 'Infinity'::numeric
);

ALTER TABLE diary_notice ADD COLUMN medication_schedule_id uuid, ADD COLUMN planned_activity_id uuid;

DO $migration$
BEGIN
    IF to_regclass('diary_record') IS NULL THEN
        RETURN;
    END IF;

    LOCK TABLE diary_record IN SHARE ROW EXCLUSIVE MODE;
    IF EXISTS (SELECT 1 FROM diary_record
        WHERE collection NOT IN ('history', 'monitoring', 'nutrition', 'reminders', 'weekly-plan')) THEN
        RAISE EXCEPTION 'Unknown diary_record collection. Migration stopped to preserve those records.';
    END IF;

    INSERT INTO diary_visit(owner, id, visit_date, doctor, note)
    SELECT owner, id, (payload::jsonb #>> '{visit,date}')::date,
           payload::jsonb #>> '{visit,doctor}', payload::jsonb #>> '{visit,note}'
    FROM diary_record WHERE collection = 'history' ORDER BY position;

    INSERT INTO diary_visit_attachment(owner, visit_id, pdf)
    SELECT owner, id, decode(payload::jsonb ->> 'pdf', 'base64')
    FROM diary_record WHERE collection = 'history' AND payload::jsonb ->> 'pdf' IS NOT NULL;

    INSERT INTO diary_measurement(owner, id, measured_at, metric, reading, lower_bound, upper_bound, context)
    SELECT owner, id, (data ->> 'time')::timestamp, data ->> 'metric', (data ->> 'value')::double precision,
           (data ->> 'low')::double precision, (data ->> 'high')::double precision, data ->> 'context'
    FROM (SELECT owner, id, position, payload::jsonb AS data FROM diary_record WHERE collection = 'monitoring') records
    ORDER BY position;

    INSERT INTO diary_meal(owner, id, eaten_at, food, grams, kcal_per_100g, protein_per_100g,
                           fat_per_100g, carbs_per_100g, source, meal_type)
    SELECT owner, id, (portion ->> 'time')::timestamp, portion ->> 'food', (portion ->> 'grams')::double precision,
           (portion ->> 'kcal')::double precision, (portion ->> 'protein')::double precision,
           (portion ->> 'fat')::double precision, (portion ->> 'carbs')::double precision,
           portion ->> 'source', portion ->> 'mealType'
    FROM (SELECT owner, id, position, payload::jsonb -> 'portion' AS portion FROM diary_record WHERE collection = 'nutrition') records
    ORDER BY position;

    INSERT INTO diary_medication_schedule(owner, id, medicine, take_at, start_date, end_date, zone_id)
    SELECT owner, id, data ->> 'medicine', (data ->> 'time')::time, (data ->> 'start')::date,
           (data ->> 'end')::date, data ->> 'zone'
    FROM (SELECT owner, id, position, payload::jsonb AS data FROM diary_record WHERE collection = 'reminders') records
    ORDER BY position;

    INSERT INTO diary_planned_activity(owner, id, activity, starts_at, zone_id, title, calories)
    SELECT owner, id, data ->> 'activity', (data ->> 'time')::timestamp, data ->> 'zone', data ->> 'title',
           (data ->> 'calories')::integer
    FROM (SELECT owner, id, position, payload::jsonb AS data FROM diary_record WHERE collection = 'weekly-plan') records
    ORDER BY position;

    ALTER TABLE diary_record RENAME TO diary_record_legacy;
END
$migration$;

-- An ambiguous or deleted legacy source leaves the notice as a historical snapshot.
UPDATE diary_notice n SET medication_schedule_id = n.schedule_id
WHERE EXISTS (SELECT 1 FROM diary_medication_schedule s WHERE (s.owner, s.id) = (n.owner, n.schedule_id))
  AND NOT EXISTS (SELECT 1 FROM diary_planned_activity a WHERE (a.owner, a.id) = (n.owner, n.schedule_id));

UPDATE diary_notice n SET planned_activity_id = n.schedule_id
WHERE EXISTS (SELECT 1 FROM diary_planned_activity a WHERE (a.owner, a.id) = (n.owner, n.schedule_id))
  AND NOT EXISTS (SELECT 1 FROM diary_medication_schedule s WHERE (s.owner, s.id) = (n.owner, n.schedule_id));

ALTER TABLE diary_notice ADD CONSTRAINT diary_notice_medication_fk
    FOREIGN KEY (owner, medication_schedule_id) REFERENCES diary_medication_schedule(owner, id)
    ON DELETE SET NULL (medication_schedule_id),
    ADD CONSTRAINT diary_notice_activity_fk
    FOREIGN KEY (owner, planned_activity_id) REFERENCES diary_planned_activity(owner, id)
    ON DELETE SET NULL (planned_activity_id),
    ADD CONSTRAINT diary_notice_source_check CHECK (
        num_nonnulls(medication_schedule_id, planned_activity_id) <= 1
        AND (medication_schedule_id IS NULL OR medication_schedule_id = schedule_id)
        AND (planned_activity_id IS NULL OR planned_activity_id = schedule_id)
    );

CREATE INDEX diary_notice_medication_idx ON diary_notice(owner, medication_schedule_id)
    WHERE medication_schedule_id IS NOT NULL;
CREATE INDEX diary_notice_activity_idx ON diary_notice(owner, planned_activity_id)
    WHERE planned_activity_id IS NOT NULL;
