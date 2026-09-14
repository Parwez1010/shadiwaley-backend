Run locally with `mvn spring-boot:run "-Dspring-boot.run.profiles=local"`.
In IntelliJ, select the shared **Shadiwaley Local** run configuration and click Run.
It uses the project's Java 21 SDK, the `Shadiwaley` module, and
`--spring.profiles.active=local`. The startup log must report the `local` profile.
Supply any credential overrides through your local environment, not the shared run file.
The `application-local.yml` profile uses `postgres` as the local database password
and generates a fresh JWT signing key at startup, and returns OTPs in responses.
Local tokens become invalid after a restart unless you supply a stable `JWT_SECRET`.
Set `DB_PASSWORD` and `JWT_SECRET` in the process environment to override these values;
never commit actual credentials to either application YAML file. If your local
PostgreSQL password differs, set it in PowerShell without putting it in shell history:

```powershell
$localDbCredential = Get-Credential -UserName postgres -Message 'Local PostgreSQL credentials'
$env:DB_PASSWORD = $localDbCredential.GetNetworkCredential().Password
try {
    mvn spring-boot:run "-Dspring-boot.run.profiles=local"
} finally {
    Remove-Item Env:DB_PASSWORD
    Remove-Variable localDbCredential
}
```

Use this profile only for local development. Existing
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
