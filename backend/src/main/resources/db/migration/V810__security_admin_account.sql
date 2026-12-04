-- T-102 (US-043): papel ADMIN e troca obrigatória de senha no primeiro acesso.
-- must_change_password marca a conta default (admin/procoach) até a troca;
-- password_changed_at é a âncora para invalidar refresh tokens antigos (T-106).
ALTER TABLE app_user
    ADD COLUMN must_change_password BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN password_changed_at TIMESTAMPTZ;
