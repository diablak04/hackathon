-- Automatyzacje wyzwalane czujnikiem: "gdy temperatura spadnie ponizej 20 stopni, wlacz ogrzewanie".
-- Nowe wartosci w CHECK (trigger_type 'temp', repeat_mode 'always') - ograniczenia z V4 nie maja nazw,
-- wiec przebudowujemy tabele (dziala tak samo w H2 i PostgreSQL).
CREATE TABLE automations_v5 (
    id            VARCHAR(16)  PRIMARY KEY,
    summary       VARCHAR(300) NOT NULL,
    command       VARCHAR(500),
    owner_id      UUID REFERENCES household_members(id) ON DELETE SET NULL,
    owner_name    VARCHAR(60),
    trigger_type  VARCHAR(8)   NOT NULL CHECK (trigger_type IN ('at', 'in', 'temp')),
    at_time       VARCHAR(5),
    delay_seconds INT,
    -- temp: below = spadnie ponizej, above = wzrosnie powyzej; temp_room NULL = dowolny czujnik
    temp_op       VARCHAR(5)   CHECK (temp_op IN ('below', 'above')),
    temp_value    DOUBLE PRECISION,
    temp_room     VARCHAR(40),
    -- always = za kazdym razem, gdy temperatura przekroczy prog (tylko temp)
    repeat_mode   VARCHAR(8)   NOT NULL DEFAULT 'once' CHECK (repeat_mode IN ('once', 'daily', 'always')),
    actions       TEXT         NOT NULL,
    status        VARCHAR(12)  NOT NULL DEFAULT 'active'
                  CHECK (status IN ('active', 'done', 'cancelled', 'missed')),
    next_fire     TIMESTAMP,
    created_at    TIMESTAMP    NOT NULL,
    last_fired_at TIMESTAMP,
    source        VARCHAR(30)
);

INSERT INTO automations_v5 (id, summary, command, owner_id, owner_name, trigger_type, at_time, delay_seconds,
                            repeat_mode, actions, status, next_fire, created_at, last_fired_at, source)
SELECT id, summary, command, owner_id, owner_name, trigger_type, at_time, delay_seconds,
       repeat_mode, actions, status, next_fire, created_at, last_fired_at, source
FROM automations;

DROP TABLE automations;
ALTER TABLE automations_v5 RENAME TO automations;
CREATE INDEX idx_automations_status ON automations (status, next_fire);
