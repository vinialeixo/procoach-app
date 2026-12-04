-- T-103 (US-043): convite de coach (primeira credencial). O admin cria o coach
-- com acesso pendente e o coach define a própria senha por um link de uso único.
-- Só o hash SHA-256 do token é guardado. V810 já foi usada pelo bootstrap do admin (T-102).
CREATE TABLE coach_invite (
    id          UUID PRIMARY KEY,
    coach_id    UUID         NOT NULL,
    user_id     UUID         NOT NULL,
    email       VARCHAR(255) NOT NULL,
    token_hash  VARCHAR(64)  NOT NULL UNIQUE,
    expires_at  TIMESTAMPTZ  NOT NULL,
    used_at     TIMESTAMPTZ,
    revoked_at  TIMESTAMPTZ,
    created_at  TIMESTAMPTZ  NOT NULL
);

CREATE INDEX idx_coach_invite_coach ON coach_invite (coach_id);
CREATE INDEX idx_coach_invite_user  ON coach_invite (user_id);
