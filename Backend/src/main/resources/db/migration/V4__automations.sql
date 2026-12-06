-- Automatyzacje utworzone przez AI ("o 19 zgaś światło", "codziennie o 7 zapal lampkę").
-- Wczesniej tylko w pamieci - restart backendu je kasowal.
CREATE TABLE automations (
    id            VARCHAR(16)  PRIMARY KEY,
    summary       VARCHAR(300) NOT NULL,
    command       VARCHAR(500),
    -- kto utworzyl (NULL = osoba usunieta albo utworzone bez Face ID)
    owner_id      UUID REFERENCES household_members(id) ON DELETE SET NULL,
    owner_name    VARCHAR(60),
    trigger_type  VARCHAR(8)   NOT NULL CHECK (trigger_type IN ('at', 'in')),
    at_time       VARCHAR(5),
    delay_seconds INT,
    repeat_mode   VARCHAR(8)   NOT NULL DEFAULT 'once' CHECK (repeat_mode IN ('once', 'daily')),
    -- JSON: [{"deviceId":"l1","on":false,"value":null}, ...]
    actions       TEXT         NOT NULL,
    status        VARCHAR(12)  NOT NULL DEFAULT 'active'
                  CHECK (status IN ('active', 'done', 'cancelled', 'missed')),
    next_fire     TIMESTAMP,
    created_at    TIMESTAMP    NOT NULL,
    last_fired_at TIMESTAMP,
    source        VARCHAR(30)
);

CREATE INDEX idx_automations_status ON automations (status, next_fire);
