-- Domownicy rozpoznawani po twarzy. Trzymamy tylko wektory cech (embeddingi z biblioteki Human), nie zdjecia.
CREATE TABLE IF NOT EXISTS household_members (
    id UUID PRIMARY KEY,
    name VARCHAR(80) NOT NULL,
    role VARCHAR(20) NOT NULL DEFAULT 'dorosly',
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS member_faces (
    id UUID PRIMARY KEY,
    member_id UUID NOT NULL REFERENCES household_members (id) ON DELETE CASCADE,
    -- JSON: tablica liczb (1024 wartosci)
    embedding TEXT NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);
