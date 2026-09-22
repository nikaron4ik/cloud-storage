CREATE TABLE users (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  email varchar(255) UNIQUE,
  password_hash varchar(72),
  display_name varchar(100),
  quota_bytes bigint,
  used_bytes bigint,
  created_at timestamptz
);

CREATE TABLE refresh_tokens (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash varchar(64) UNIQUE,
    expires_at timestamptz,
    revoked_at timestamptz
);