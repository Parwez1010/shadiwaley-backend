Run locally with `SPRING_PROFILES_ACTIVE=local`. This profile uses `postgres` as
the local database password and a development-only JWT key, and returns OTPs in
responses. Set `DB_PASSWORD` and `JWT_SECRET` to override these values. Existing
database, Redis, storage, and Razorpay setup requirements still apply.

For deployment, leave the `local` profile inactive and supply `DB_PASSWORD` and
`JWT_SECRET` through the environment or a secret manager. Use a randomly generated
JWT secret of at least 32 bytes (64 bytes recommended). JWT keys are validated at
startup. OTPs are omitted from responses by default. Standard Spring datasource
and `app.jwt.secret` property overrides remain supported.

Bootstrap is disabled by default in every profile. To create the initial admin,
set `BOOTSTRAP_SUPER_ADMIN_ENABLED=true`, `BOOTSTRAP_SUPER_ADMIN_EMAIL`, and
`BOOTSTRAP_SUPER_ADMIN_PASSWORD` to explicitly chosen credentials. Disable bootstrap
and remove its password after creation. If the email already exists (ignoring
case), startup leaves the account untouched and does not require a bootstrap
password. Manage existing accounts through the normal administration flows.
