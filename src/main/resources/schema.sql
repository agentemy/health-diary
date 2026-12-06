CREATE TABLE IF NOT EXISTS diary_account (
    username varchar(32) PRIMARY KEY,
    password_hash varchar(100) NOT NULL
);

CREATE TABLE IF NOT EXISTS diary_record (
    owner varchar(32) NOT NULL REFERENCES diary_account (username),
    collection varchar(32) NOT NULL,
    id uuid NOT NULL,
    position bigint GENERATED ALWAYS AS IDENTITY,
    payload text NOT NULL,
    PRIMARY KEY (owner, collection, id)
);

CREATE TABLE IF NOT EXISTS diary_notice (
    owner varchar(32) NOT NULL REFERENCES diary_account (username),
    schedule_id uuid NOT NULL,
    due_date date NOT NULL,
    medicine varchar(150) NOT NULL,
    shown_at timestamp NOT NULL,
    delivery text NOT NULL,
    PRIMARY KEY (owner, schedule_id, due_date)
);

CREATE INDEX IF NOT EXISTS diary_notice_owner_time ON diary_notice (owner, shown_at DESC);
CREATE TABLE IF NOT EXISTS diary_notification_preference (
    owner varchar(32) PRIMARY KEY REFERENCES diary_account(username) ON DELETE CASCADE,
    channel varchar(7) NOT NULL CHECK (channel IN ('WEBSITE', 'EMAIL')),
    email_address varchar(254)
);
ALTER TABLE diary_notification_preference ADD COLUMN IF NOT EXISTS email_address varchar(254);
CREATE TABLE IF NOT EXISTS diary_nutrition_goal (
    owner varchar(32) NOT NULL REFERENCES diary_account(username) ON DELETE CASCADE,
    goal_date date NOT NULL,
    kcal numeric NOT NULL CHECK (kcal > 0),
    protein numeric NOT NULL CHECK (protein >= 0),
    fat numeric NOT NULL CHECK (fat >= 0),
    carbs numeric NOT NULL CHECK (carbs >= 0),
    PRIMARY KEY (owner, goal_date)
);
