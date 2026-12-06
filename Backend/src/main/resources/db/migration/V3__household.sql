-- Domownicy, Face ID i uprawnienia (pakiet household/).
-- Role: OWNER (jeden, zarzadza wszystkim i jako jedyny dodaje osoby), ADMIN (drugi rodzic),
-- USER (dorosly), CHILD (ograniczone konto), GUEST (jedno wspolne konto systemowe).

CREATE TABLE IF NOT EXISTS household_members (
    id          UUID PRIMARY KEY,
    name        VARCHAR(60)  NOT NULL,
    role        VARCHAR(20)  NOT NULL CHECK (role IN ('OWNER', 'ADMIN', 'USER', 'CHILD', 'GUEST')),
    pin_hash    VARCHAR(255),                         -- PIN rodzica (hash), uzupelniany pozniej
    is_system   BOOLEAN      NOT NULL DEFAULT FALSE,  -- TRUE tylko dla wspolnego konta goscia
    active      BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Odciski twarzy (kilka na osobe). Usuniecie osoby kasuje jej dane biometryczne.
CREATE TABLE IF NOT EXISTS face_embeddings (
    id          UUID PRIMARY KEY,
    member_id   UUID         NOT NULL REFERENCES household_members (id) ON DELETE CASCADE,
    embedding   BYTEA        NOT NULL,               -- float32 little-endian
    dims        INTEGER      NOT NULL,
    model       VARCHAR(40)  NOT NULL,               -- odciski z innego modelu nie sa porownywalne
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_face_embeddings_member ON face_embeddings (member_id);

-- To, co osoba LUBI (zmienia sama): preferred_temp=21, radio=chill ...
CREATE TABLE IF NOT EXISTS member_preferences (
    id          UUID PRIMARY KEY,
    member_id   UUID         NOT NULL REFERENCES household_members (id) ON DELETE CASCADE,
    pref_key    VARCHAR(60)  NOT NULL,
    pref_value  VARCHAR(255) NOT NULL,
    updated_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_member_preferences UNIQUE (member_id, pref_key)
);

-- Zasady i limity (zmienia TYLKO owner/admin): hours:WATCH_TV=16:00-19:00, deny:CONTROL_DEVICES=true ...
CREATE TABLE IF NOT EXISTS member_rules (
    id          UUID PRIMARY KEY,
    member_id   UUID         NOT NULL REFERENCES household_members (id) ON DELETE CASCADE,
    rule_key    VARCHAR(60)  NOT NULL,
    rule_value  VARCHAR(255) NOT NULL,
    updated_by  UUID         REFERENCES household_members (id) ON DELETE SET NULL,
    updated_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_member_rules UNIQUE (member_id, rule_key)
);

-- Jednorazowe zgody rodzica ("dzis telewizja do 21:00"), docelowo potwierdzane PIN-em.
CREATE TABLE IF NOT EXISTS permission_grants (
    id          UUID PRIMARY KEY,
    member_id   UUID         NOT NULL REFERENCES household_members (id) ON DELETE CASCADE,
    permission  VARCHAR(40)  NOT NULL,
    granted_by  UUID         REFERENCES household_members (id) ON DELETE SET NULL,
    valid_until TIMESTAMP WITH TIME ZONE NOT NULL,
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_permission_grants_member ON permission_grants (member_id);

-- Ustawienia domu (np. guest_mode_until).
CREATE TABLE IF NOT EXISTS household_settings (
    setting_key   VARCHAR(60)  PRIMARY KEY,
    setting_value VARCHAR(255) NOT NULL,
    updated_at    TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Jedno wspolne konto goscia (stale id, bez twarzy).
INSERT INTO household_members (id, name, role, is_system)
SELECT '00000000-0000-0000-0000-000000000001', 'Gość', 'GUEST', TRUE
WHERE NOT EXISTS (SELECT 1 FROM household_members WHERE id = '00000000-0000-0000-0000-000000000001');

-- Zadania przypisane do konkretnej osoby (NULL = "Wszyscy"). Kolumna "owner" (imie) zostaje dla frontendu.
ALTER TABLE hub_tasks ADD COLUMN IF NOT EXISTS owner_id UUID REFERENCES household_members (id) ON DELETE SET NULL;
