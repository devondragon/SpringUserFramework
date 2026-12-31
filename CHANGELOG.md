# Changelog

All notable changes to this project are documented here. This project follows [Semantic Versioning](https://semver.org/) for its own public API; the supported Spring Boot versions are tracked separately (see the README compatibility matrix) and are **not** tied to this library's major version.

## [Unreleased]

## [5.4.4] - 2026-12-31

This patch fixes a race that could cause a consuming application to miss the owner’s notification email, the audit log entry, or both after a passkey was registered.

SemVer classification: patch. The fix adds no public API or configuration properties, changes no defaults, and leaves HTTP statuses and numeric JSON response `code` values unchanged.

### Security
- Applications running 5.3.3 through 5.4.3 with `user.webauthn.enabled=true` could lose passkey registration audit entries or owner notifications. No configuration changes or passkey re-enrollment are required when upgrading (#414, #415).

### Fixes
- `WebAuthnRepositoryConfig` now loads the user before publishing `WebAuthnCredentialRegisteredEvent`. Previously, the audit and notification listeners could try to load the same user through one Hibernate session from two threads. Your application’s listeners can now read the user’s email without loading it from the session. Roles and password history are still loaded lazily (#415).

### Documentation
- The README’s Maven and Gradle examples now point to 5.4.3, and its compatibility note records that 5.4.3 was built against Spring Boot 4.2.0. The 5.4.3 changelog now explains the email capitalization fix and what to check when upgrading (#412).

### Testing
- `WebAuthnCredentialRegistrationEventDatabaseTest` verifies that listeners can read the published user’s ID and email after the user is detached from the Hibernate session. It checks that the user is loaded without trying to reproduce the race (#415).

## [5.4.3] - 2026-12-31

This patch lets users log in however they capitalize their email address. Failed attempts still count against the account the login would use, so account lockout works the same way for every spelling.

SemVer classification: patch. Bug fix only; no new public API or configuration properties, and no HTTP status or response code changes.

### Behavior changes (client impact)
- Form login with a differently capitalized email now succeeds on databases that compare strings case-sensitively, such as PostgreSQL. If you added a servlet filter that lowercases the submitted `username` as a workaround, you can remove it. If your tests expect a login with a differently capitalized email to fail, update them.
- No action is required for accounts created through the framework, unless your application ran with a Turkish or Azerbaijani default locale. If your application writes `user_account` rows itself, or ran with one of those locales, read "Login no longer depends on how the email is capitalized (5.4.3)" in MIGRATION.md.

### Fixes
- Login, the failed-attempt counter, the account lock check, the passkey user lookup, and `UserService.findUserByEmail` now look up the email as given and then, if no account matches, in lowercase. Previously the login lookup used the email exactly as typed although the framework stores emails in lowercase, so a user who registered as `Pat@Example.com` could not log in by typing `Pat@Example.com` on a case-sensitive database (#410, #411).
- Accounts that your application stored with capitals can now use password reset, resend verification, and the signed-in account endpoints when the email is given exactly as stored. `UserService.findUserByEmail` previously searched only for the lowercase form.
- Emails are now trimmed and lowercased independently of the JVM default locale in registration, passwordless registration, and OAuth2 login. Under a Turkish or Azerbaijani default locale, `INFO@EXAMPLE.COM` was stored with a dotless `ı`.

### Documentation
- MIGRATION.md: new section on the login change, including what to update if you correct stored emails (`user_entities.name` and `persistent_logins`).

### Testing
- `AccountLockoutIntegrationTest` covers login, lockout, and counter reset with a differently capitalized email through the real form login. New tests cover `EmailUtils` and the passkey user lookup against a database.

## [5.4.2] - 2026-11-30

This patch restores message resolution for consuming applications by correctly registering MessageSourceEnvironmentPostProcessor so the library's bundle is appended to spring.messages.basename, and updates the build to Spring Boot 4.2.0. There are no API, configuration property, HTTP status, or response code changes.

SemVer classification: patch. Bug fix and build compatibility only; no new public API/properties and no HTTP status or response code changes.

### Fixes
- The library message bundle (messages/dsspringusermessages) is now appended to spring.messages.basename at startup. Since 5.0.0, MessageSourceEnvironmentPostProcessor was mistakenly registered in META-INF/spring/org.springframework.boot.env.EnvironmentPostProcessor.imports, which Spring Boot does not read for environment post-processors, so it never ran. As a result, library-supplied messages without inline defaults (for example, the passkey-registered email) could render as ??key?? in consuming apps. The post-processor is now registered in META-INF/spring.factories. Your application's own message keys still take precedence over the library's.

### Refactoring
- MessageSourceEnvironmentPostProcessor now implements org.springframework.boot.EnvironmentPostProcessor (the interface available since Spring Boot 4.0). Spring Boot 4.2 removes the deprecated org.springframework.boot.env.EnvironmentPostProcessor, so this change maintains compatibility. No behavior or public API change for consumers.

### Documentation
- Built and tested against Spring Boot 4.2.0 (Spring Framework 7.1, Spring Security 7.2). Spring Boot 4.0, 4.1, and 4.2 are supported; your application's Spring Boot version is what runs.
- MIGRATION.md: documents that 5.0.0 through 5.4.1 did not load the library bundle due to the incorrect registration location and that 5.4.2 fixes it by using META-INF/spring.factories. If you copied the library's message keys into your own bundle as a workaround, you can remove any you did not customize.
- README.md and badges: updated compatibility text to include Spring Boot 4.2.x and clarified that starters are compileOnly so your app selects the exact Boot patch.
- Note for reverse-proxy deployments on Spring Boot 4.2: if you set server.forward-headers-strategy, verify that user.security.trustedHosts and user.security.appUrl still produce correct links in emails.

### Testing
- MessageSourceEnvironmentPostProcessorTest now boots a real SpringApplication to verify discovery via META-INF/spring.factories and asserts that the library bundle is appended to both an explicit consumer basename and Spring Boot's default basename. The test also isolates configuration to prevent test resources from masking registration problems. A comment in META-INF/spring.factories clarifies why the registration must remain there.

### Other Changes
- Build: upgraded the Spring Boot plugin from 4.1.1 to 4.2.0, Gradle wrapper to 9.9.2, org.hibernate.validator:hibernate-validator (test scope) to 9.2.0.Final, and org.thymeleaf.extras:thymeleaf-extras-springsecurity6 to 3.1.7.RELEASE. No effect on consuming applications.

## [5.4.1] - 2026-11-04

This patch release fixes MailService's behavior on Spring Framework 7.0.0 and 7.0.1 (Spring Boot 4.0.0) so an interrupt during retry backoff is recovered and logged instead of surfacing as IllegalStateException. Documentation clarifies version compatibility and notes that 5.4.1 works on Spring Boot 4.0.0.

SemVer classification: patch. Bug fix only; no new public API, configuration properties, HTTP status, or response code changes.

### Fixes
- MailService no longer throws IllegalStateException when a send is interrupted during retry backoff on Spring Framework 7.0.0 or 7.0.1 (the versions in Spring Boot 4.0.0). Those Framework versions report the InterruptedException as the RetryException cause instead of the last MailException; MailService now keeps the interrupt flag and rethrows the last recorded MailException (or a MailSendException wrapping the interrupt) so the normal recover path (recoverSendSimpleMessage / recoverSendTemplateMessage) runs, matching behavior on 7.0.2 and later.

### Documentation
- MIGRATION.md: rebuilt the Version Compatibility Matrix from release tags and clarified line statuses; updated the Spring Boot 4.0.0 caveat to "Note on 5.4.0 and Spring Boot 4.0.0" and documented that 5.4.1 handles both interrupt shapes. Use 5.4.1 or later on Spring Boot 4.0.0.
- README.md: versioning note now states that 5.4.x runs on Spring Boot 4.0.x and explicitly calls out that on Spring Boot 4.0.0 you should use 5.4.1 or later. Earlier post-release cleanup aligned the install table/snippets to 5.4.x / 5.4.0 and Spring Boot 4.1.1.
- CHANGELOG.md (for 5.4.0): tidied the previous entry to categorize removals under Removed/Deprecated, remove duplications, and correct version ranges and wording.

### Testing
- MailServiceTest adds coverage for both Spring Framework 7.0.0/7.0.1 and 7.0.2+ exception shapes: preserves the thread's interrupt flag, recovers with the last MailException when present, and recovers with a MailSendException wrapping the interrupt when none was recorded. Tests run clean across 7.0.0, 7.0.1, 7.0.2, and the managed 7.0.9.

### Other Changes
- CI: skip the claude-review workflow on Dependabot PRs to avoid a failed check from bot-initiated runs. No effect on consuming applications.

## [5.4.0] - 2026-11-04

This release replaces spring-retry with Spring Framework core RetryTemplate for mail sending, removes the library-provided @EnableRetry, and deprecates user.retry.enabled. Mail retries now work out of the box without spring-retry; applications that use spring-retry’s @Retryable must explicitly enable it themselves.

SemVer classification: minor — deprecates a configuration property and removes library-provided @EnableRetry, which can change behavior in consuming apps that relied on it.

### Removed
- The library no longer applies @EnableRetry. If your application relied on the framework to enable spring-retry for your own @Retryable methods, add @EnableRetry to one of your @Configuration classes and keep your spring-retry dependency; otherwise those methods run once with no retry. See MIGRATION.md, "Migrating to 5.4.x".
- The library no longer declares a spring-retry dependency; consumers no longer need to add spring-retry unless their own code uses it.

### Deprecated
- user.retry.enabled is deprecated and has no effect. It previously gated the library's @EnableRetry; UserConfiguration now logs a startup warning while the key is set, and it should be removed from application configuration.

### Behavior changes (client impact)
- Mail retry is always active inside MailService and no longer depends on spring-retry being on the classpath. Apps that previously did not include spring-retry (and therefore observed no mail retry) now get retry automatically.
- With user.async.enabled=false, MailService retries (including backoff up to ~3s per failed message) run on the caller's thread since retry is now in-thread via RetryTemplate.

### Changed
- MailService now uses Spring Framework 7's org.springframework.core.retry.RetryTemplate with the same policy as before: 3 attempts total on MailException only, with exponential backoff starting at 1s and doubling. On exhaustion, it calls recoverSendSimpleMessage and recoverSendTemplateMessage, which log and suppress the failure.
  - Non-MailException failures propagate immediately on the first attempt, matching the prior behavior.
  - recoverSendSimpleMessage and recoverSendTemplateMessage remain public so subclass overrides continue to work.

### Documentation
- MIGRATION.md: new “Migrating to 5.4.x” section:
  - Notes that spring-retry is no longer required and the library no longer enables @EnableRetry.
  - Action items for applications that use spring-retry’s @Retryable/@Recover (add @EnableRetry in your app) and to remove user.retry.enabled from configuration.
  - Clarifies async/retry interaction now that MailService retries in-thread via RetryTemplate.
- README.md: removes the spring-retry install pin from the dependency snippets.
- CLAUDE.md and context/knowledge ARCHITECTURE.md and STACK.md: updated to reflect that retry is handled via Spring Framework core RetryTemplate, that @EnableRetry was removed, and that user.retry.enabled is deprecated in 5.4.0.

### Testing
- MailServiceTest now exercises real retry behavior:
  - Transient failure then success (retries once and succeeds).
  - Exhausted retries (3 sends, logs one ERROR, exception suppressed).
  - Template variant coverage.
  - Non-MailException propagates without retry.
  - Interrupt during backoff preserves the thread interrupt flag and follows the recover path.
- UserConfigurationRetryDeprecationTest verifies the startup warning when user.retry.enabled is set.
- Stabilizes log-capture tests by isolating affected classes and filtering log events by the current test thread.

### Other Changes
- Bumps org.springframework.boot to 4.1.1.
- Test dependency bumps: com.h2database:h2 from 2.4.240 to 2.5.252, org.hibernate.validator:hibernate-validator to 9.1.6.Final, com.tngtech.archunit:archunit-junit5 to 1.5.1, org.projectlombok:lombok to 1.18.48.
- Gradle wrapper updated from 9.7.0 to 9.8.0; versions plugin to 0.64.0.

## [5.3.4] - 2026-08-21

This release hardens passkey enrollment/notification, aligns the enrollment denial response with the rest of the step‑up‑gated endpoints, and fixes SERIALIZABLE deadlocks during passwordless registration. It also documents step‑up’s CSRF/session behavior so clients can successfully retry after re‑authentication.

SemVer classification: patch — security hardening and behavioral fixes with no new public configuration keys or SPI surface.

### Security
- Escapes the client‑supplied passkey label in the notification email before it reaches the Thymeleaf template (UserEmailService now HTML‑escapes the label). Prevents HTML injection in the owner notification email when labels are rendered unescaped by the template engine (CWE‑79).
- Defers passkey‑registration side effects until after the database commit. WebAuthnCredentialRegistrationListener is now @TransactionalEventListener(AFTER_COMMIT, fallbackExecution=true) so a failed commit (for example, a too‑long label) no longer emails the owner or records an audit entry for a registration that never persisted.

### Behavior changes (client impact)
- With user.webauthn.enabled=true and user.security.stepUp.enabled=true:
  - POST /webauthn/register now returns HTTP 401 with a JSON body carrying error "step-up-required" when the enrollment freshness gate denies a request (previously a bare HTTP 403 from the filter chain). This matches the passkey delete/rename endpoints and lets clients reliably detect “re‑run your login ceremony and retry.” The body shape is {"message": "...", "error": "step-up-required"}.
  - Only the freshness denial is remapped; other denials on the enrollment path (for example, CSRF) remain HTTP 403.
- Concurrent passwordless registrations no longer surface as generic HTTP 500 “System Error” on POST /user/registration/passwordless:
  - A race on the same email now deterministically returns HTTP 409 (UserAlreadyExistException).
  - Deadlocks between different emails are retried in fresh SERIALIZABLE transactions and should succeed; if all attempts fail, the error propagates as a retriable 5xx rather than being misreported as “already exists.”
- Step‑up re‑assertion preserves the servlet session id (JSESSIONID) while rotating the CSRF token. Clients that stay on the page and retry a gated operation after step‑up must refresh their CSRF token before retrying.

### Fixes
- Fixes concurrent passwordless registration deadlocks by mirroring the password path:
  - registerPasswordlessAccount now runs with Propagation.NOT_SUPPORTED and delegates each attempt to a short @Transactional(SERIALIZABLE) persist, retried on ConcurrencyFailureException with jittered backoff.
  - New persistNewPasswordlessAccount(@Transactional(SERIALIZABLE)) translates DataIntegrityViolationException to 409 and records no password history.
- Returns 401 with step‑up‑required JSON on enrollment freshness denials raised in the filter chain:
  - Adds StepUpEnrollmentAccessDeniedHandler, scoped to POST /webauthn/register, that maps AuthorizationDeniedException to the 401 + {"error":"step-up-required"} contract and delegates every other denial (e.g., CSRF) to the default handler.
  - Correctly composes access‑denied handling so only the enrollment POST is remapped; existing MFA missing‑authority handling remains in place for all other paths.

### Documentation
- CONFIG.md: clarifies that a custom StepUpService bean replaces the built‑in one, and where it is consulted per endpoint:
  - POST /user/setPassword uses the bean whenever present.
  - Passkey delete/rename/remove‑password endpoints consult it only when user.security.stepUp.enabled=true (no surprise enforcement for 5.3.1 SPI adopters).
- CONFIG.md: documents that step‑up re‑assertion preserves the session id while rotating the CSRF token, and that clients must refresh the CSRF token before retrying a gated operation.
- MIGRATION.md: adds a 5.3.3 → 5.3.4 callout noting the enrollment denial change from HTTP 403 to HTTP 401 + {"error":"step-up-required"} and directing clients that branched on 403 to also handle the new 401 contract.
- README.md: aligns install snippets to 5.3.4.

### Testing
- Adds mock‑based unit tests covering passwordless registration retries (retry‑then‑succeed, DataIntegrityViolationException→409, exhausted‑retries propagate, unrelated exception not swallowed).
- Adds database‑backed concurrency tests (MariaDB/PostgreSQL via Testcontainers) for same‑email and different‑email passwordless registration races.
- Adds StepUpEnrollmentAccessDeniedHandlerTest to verify 401 step‑up JSON is returned only for freshness denials and that non‑freshness denials delegate.
- Strengthens WebAuthnEnrollmentGateIntegrationTest to pin the 401 + step‑up‑required contract for enrollment freshness denials and ensure non‑freshness denials (e.g., CSRF, denied DELETE) remain 403.
- Adds tests ensuring AFTER_COMMIT listener behavior and HTML escaping of the passkey label in notification emails.

## [5.3.3] - 2026-08-20

This release adds an opt‑in, built‑in step‑up re‑authentication gate for credential‑altering operations and records/announces every passkey enrollment. It also hardens MFA/step‑up enforcement against counterfeit “FACTOR_*” authorities and extends login flows to stamp a factor so first‑passkey setups can proceed under step‑up.

SemVer classification: minor — introduces new public configuration keys and a built‑in StepUpService implementation while remaining backward compatible by default (feature is off until enabled; existing SPI implementations continue to work).

### Security
- Rejects counterfeit factor authorities: FactorAuthorityNameValidator now forbids any role or privilege named with the FACTOR_ prefix when MFA or step‑up is enabled. Such names could satisfy factor‑presence checks without a completed ceremony and shadow a real factor in freshness checks, enabling an authentication bypass. Startup now fails when detected (and logs an error otherwise); remove/rename any FACTOR_* entries in configuration and from the role/privilege tables.
- Detective control for passkey enrollment: every new WebAuthn credential triggers a PasskeyRegistration audit event and, by default, an owner email. Enrolling a passkey creates a durable login path that survives a password change; surfacing it reduces dwell time if an attacker added it.

### Behavior changes (client impact)
- With user.security.stepUp.enabled=true:
  - PUT /user/webauthn/credentials/{id}/label and DELETE /user/webauthn/credentials/{id} on passwordless accounts will return HTTP 401 when the user has not recently re‑authenticated. The JSON body includes code "step-up-required" (string) so clients can prompt for a passkey assertion and retry. Accounts with a password keep the existing currentPassword contract (HTTP 400 for missing/blank, 401 for wrong, 423 for locked).
  - POST /user/setPassword will return HTTP 401 with JSONResponse code 6 when step‑up is required and unsatisfied. Clients should re‑run the user’s ordinary login ceremony (for WEBAUTHN, the existing passkey login) and retry.
  - POST /webauthn/register (Spring Security endpoint) now requires a recent authentication within user.security.stepUp.enrollmentTtlSeconds; clients may need to have the user re‑authenticate if they linger before enrolling a key.
- New emails on passkey registration: when user.webauthn.enabled=true, the framework now emails the account owner on every new passkey by default. Set user.webauthn.notifyOnRegistration=false to opt out (the PasskeyRegistration audit event is always recorded).
- Enabling step‑up also enables factor authority merging on authentication filters. If your application registers a custom AbstractAuthenticationProcessingFilter, review MfaFilterMergingConfiguration notes to ensure re‑authentication merges rather than replaces authorities.
- Dev auto‑login stamps no factor by design; with step‑up enabled, passkey enrollment is unavailable under user.dev.auto-login-enabled until the user performs a real login that stamps a factor.

### Features
- Built‑in step‑up re‑authentication:
  - New properties under user.security.stepUp:
    - user.security.stepUp.enabled=false (default) — turns on the framework’s StepUpService if no application bean is provided.
    - user.security.stepUp.ttlSeconds=120 — how recently a factor must have been issued.
    - user.security.stepUp.factors=[WEBAUTHN] — any one satisfies step‑up; unknown or empty names fail startup. Startup also fails if WEBAUTHN is listed while user.webauthn.enabled=false; PASSWORD factors log a warning for accounts that can’t satisfy them.
    - user.security.stepUp.enrollmentTtlSeconds=600 — how recently the user must have authenticated (by any method) to enroll a new passkey at POST /webauthn/register.
  - The ceremony is simply the existing login run again; no new endpoints, challenge stores, or tokens. Factor freshness and merging behavior are enforced by DSFactorFreshnessStepUpService and FreshFactorAuthorizationManager when enabled.
  - StepUpService SPI gains default boolean canSatisfyStepUp(User, action) so callers can distinguish “hasn’t re‑authenticated yet” from “can’t ever satisfy this.” Existing implementations compile and behave unchanged; a consumer‑supplied StepUpService still takes precedence over the built‑in one.
  - Passkey delete/rename now key off the step‑up enabled property (not bean presence) so apps that adopted the SPI for POST /user/setPassword alone see no new gates unless they opt in.
  - WebAuthnManagementAPI maps unsatisfied step‑up on passkey operations to HTTP 401 with code "step-up-required"; clients can detect this and trigger a passkey assertion, then retry.
- Broadened factor stamping to support first‑passkey setup under step‑up:
  - Email verification and post‑registration auto‑login now stamp a factor on the session; re‑asserting while authenticated merges and refreshes its issue time. OIDC still stamped none previously and is now aligned. Dev login continues to stamp none.
- Passkey enrollment audit and notification:
  - New WebAuthnCredentialRegisteredEvent is emitted on genuine credential creation (not on signature‑counter updates); WebAuthnCredentialRegistrationListener records a PasskeyRegistration audit event and emails the owner.
  - New property user.webauthn.notifyOnRegistration=true gates email only; audit logging is unconditional and resilient to mail failures.

### Documentation
- CONFIG.md and MIGRATION.md: document built‑in step‑up, factor freshness, enrollment window, merging behavior, reserved FACTOR_* names, and client/server contracts (including HTTP 401 and response code behaviors).
- README: align install snippets to 5.3.2.

### Testing
- Added integration and unit tests pinning step‑up factor freshness/merging behavior, passkey operation gating (including the 401 "step-up-required" response), enrollment gating, and reserved FACTOR_* validation.
- Tests for credential‑registration auditing and notification ensure events fire only on true registrations and that audit logging survives mail failures.

## [5.3.2] - 2026-08-20

This release closes a missing-authorization vulnerability by denying Spring Security’s built‑in WebAuthn credential‑delete endpoint and channeling all passkey deletion through the framework’s safeguarded API. It also updates migration guidance and aligns README install snippets, with additional tests pinning factor-freshness behavior for prospective step‑up use.

SemVer classification: patch — security hardening and documentation/testing updates only; no new public APIs or configuration keys. The only behavior change is denial of a non‑framework Spring Security endpoint; consuming apps that called it must switch to the framework endpoint.

### Security
- Denied Spring Security’s built‑in WebAuthn delete endpoint to fix GHSA-3cv9-vgqh-jwpm (CWE‑862, medium): when `user.webauthn.enabled=true`, `DELETE /webauthn/register/{id}` is now blocked in the framework’s filter chain. That Spring endpoint only checked credential ownership and bypassed the framework’s protections on `DELETE /user/webauthn/credentials/{id}` (last‑credential lockout protection, current‑password re‑authentication, audit logging). An attacker with a valid session (stolen cookie/XSS/shared browser) could silently delete passkeys and lock out a passkey‑only account. All consumers should use `DELETE /user/webauthn/credentials/{id}` for passkey deletion.

### Behavior changes (client impact)
- `DELETE /webauthn/register/{id}` is now denied whenever `user.webauthn.enabled=true`:
  - Anonymous callers receive HTTP 302 (redirect to login); authenticated callers receive HTTP 403.
  - Applies under both `user.security.defaultAction=allow` and `deny` modes because the deny rule is registered before `anyRequest()`.
  - `POST /webauthn/register` (registration) is unaffected.
  - The framework‑managed `DELETE /user/webauthn/credentials/{id}` is unchanged; its HTTP status and JSON response body (including the numeric response code) are unchanged.
  - Action: if your app directly called `DELETE /webauthn/register/{id}`, switch to `DELETE /user/webauthn/credentials/{id}`.

### Fixes
- WebSecurityConfig: add `authorize.requestMatchers(HttpMethod.DELETE, "/webauthn/register/**").denyAll()` when WebAuthn is enabled, registering the rule before `anyRequest()` so it takes effect in both allow and deny modes. This closes GHSA-3cv9-vgqh-jwpm while leaving the sanctioned `DELETE /user/webauthn/credentials/{id}` path intact.

### Documentation
- MIGRATION.md: new 5.3.x note documenting the deny of Spring Security’s `DELETE /webauthn/register/{id}` and directing consumers to `DELETE /user/webauthn/credentials/{id}`; clarifies scope (`user.webauthn.enabled=true`) and unaffected registration flow.
- README: align Maven/Gradle install snippets to 5.3.1 (docs only; no runtime changes).

### Testing
- WebAuthnFeatureEnabledIntegrationTest: assert authenticated `DELETE /webauthn/register/{id}` returns 403 and the credential is not deleted.
- WebAuthnRegistrationDeleteAllowModeTest: under `user.security.defaultAction=allow`, assert anonymous `DELETE /webauthn/register/{id}` is redirected to login (302) and authenticated DELETE is 403.
- WebAuthnStepUpFactorAssumptionsTest: pin Spring Security 7.1 factor‑freshness behavior for a potential built‑in step‑up primitive:
  - `RequiredFactor.validDuration` denies stale and grants fresh `FACTOR_WEBAUTHN`.
  - A plain `SimpleGrantedAuthority("FACTOR_WEBAUTHN")` cannot satisfy freshness and can shadow a genuine factor if it sorts first.
  - `WebAuthnAuthenticationProvider` stamps exactly one fresh `FACTOR_WEBAUTHN`; re‑asserting while authenticated merges authorities and refreshes `issuedAt`.
  - Control: with merging disabled, session‑only authorities are dropped.
- WebAuthnAuthenticationSuccessHandlerTest: tightened to ensure authorities are preserved when converting the principal to `DSUserDetails`.

## [5.3.1] - 2026-08-18

This release fixes POST /user/resendRegistrationToken so consuming apps can actually resend registration verification emails. It also corrects README examples and tidies repo layout and tooling without changing any runtime APIs or configuration.

SemVer classification: patch — bug fix and documentation-only changes; no new public API, configuration keys, or behavior that would require consumer code changes beyond test expectations for the resend endpoint.

### Behavior changes (client impact)
- POST /user/resendRegistrationToken now accepts an email-only JSON body and returns HTTP 200 on valid input. Previously it incorrectly bound UserDto (requiring name and password fields), causing all resend attempts to fail fast with HTTP 400 validation errors. The JSON response body format and numeric response code are unchanged; only the HTTP status on valid requests is corrected to 200. Action: update any client/tests that were asserting HTTP 400 for successful resend attempts to expect HTTP 200.
  - Anti‑enumeration semantics are unchanged: the endpoint always returns the same generic success response regardless of whether the email is unknown, already verified, or unverified.
  - Clients that still post the legacy full registration payload continue to work; extra properties are ignored rather than rejected.
  - Blank or malformed emails continue to return HTTP 400.
  - POST /user/resetPassword already bound PasswordResetRequestDto correctly; no change.

### Fixes
- Bind ResendVerificationDto (single @NotBlank @Email @Size(max = 100) email) in UserAPI.resendRegistrationToken instead of UserDto, allowing an email-only request body to pass validation and trigger the resend flow. The handler logic and response shape (including the numeric JSON response code) are unchanged.

### Documentation
- README: corrected UserPreDeleteEvent accessors — the event exposes getUserId() and getUserEmail() (not getUser()); the example listener now compiles against the actual API.
- Post‑release alignment for the prior 5.3.0 notes: README install snippets and compatibility matrix updated to 5.3.x/5.3.0; CHANGELOG wording corrected (registration retry count is 5 with jittered backoff; remember‑me kebab‑case fix was not a regression; removed an intra‑branch accessor note that never affected released APIs). No runtime changes.

### Testing
- Expanded UserAPIUnitTest coverage for resendRegistrationToken:
  - Accepts email‑only body and successfully sends email to unverified users (now HTTP 200).
  - Continues to accept the legacy full registration payload.
  - Rejects blank or malformed emails with HTTP 400.
  - Preserves the uniform 200 response for unknown/already‑verified cases (no existence leak).
  - Test payloads built with ObjectMapper to avoid JSON escaping pitfalls.

### Other Changes
- Repository hygiene and tooling moves with no impact on consuming applications:
  - Moved release/testing/profile docs under docs/ and updated references; CONFIG.md and MIGRATION.md remain at repo root for stable deep links.
  - Moved Python release tooling to scripts/ and updated Gradle task wiring.
  - Dropped vestigial .hintrc and untracked IDE state; added logs/ and .idea/ to .gitignore.

## [5.3.0] - 2026-08-14

This release types the user.security.* configuration into strongly-typed @ConfigurationProperties, adds a secret-free ${userSecurity} model attribute for templates, and makes misconfigurations loud at startup. It also fixes a rare registration deadlock that could silently lose a registration behind a success page, and makes the kebab-case spelling of the remember‑me persistent-tokens option work (previously only the exact camelCase key did).

SemVer classification: minor — adds a new template attribute and startup validation while keeping all config keys stable; constructor signature changes affect only consumers that directly instantiate or subclass framework components.

### Breaking Changes
- For consumers that subclass or directly instantiate framework components only (Spring-injected beans are unaffected): constructors now take typed properties objects. Update the following:
  - TokenHasher(UserSecurityConfigProperties) replaces TokenHasher(String).
  - LoginSuccessService gained a UserSecurityConfigProperties parameter.
  - Lombok-generated constructors changed for: UserAPI, UserActionController, LoginAttemptService, LogoutSuccessService, UserEmailService, UserService, PasswordPolicyService, WebSecurityConfig, and HtmxAwareAuthenticationEntryPointConfiguration. See MIGRATION.md.
- WebSecurityConfig’s previously @Data-generated public URI getters (e.g., getLoginPageURI(), getUnprotectedURIsProperty()) were removed; read values from UserSecurityConfigProperties instead.

### Behavior changes (client impact)
- Startup guards:
  - Kebab-case or environment-variable spellings for user.security.* URIs that bind successfully to the typed properties but do not match the camelCase @GetMapping placeholders now fail startup with the offending keys named (UriPlaceholderParityValidator). Use the canonical camelCase keys for controller-mapped placeholders.
  - When a Bean Validation implementation is on the classpath, invalid configuration now fails startup with the property named: bcrypt strength must be 4–31; password policy requires minLength <= maxLength, similarityThreshold 0–100, and non-empty specialChars when required.
- Remember‑me configuration clarity:
  - Enabling remember‑me without a signing key, or setting usePersistentTokens=true without a PersistentTokenRepository bean, now logs explicit warnings (previously silent skip/downgrade).
  - Apps using the kebab-case property user.security.remember-me.use-persistent-tokens now get a PersistentTokenRepository as intended; previously only the exact camelCase key user.security.rememberMe.usePersistentTokens triggered the condition, silently downgrading to hash-based tokens (no server-side revocation).
- Registration error semantics under rare database serialization failures: transient deadlocks during POST /user/registration are now retried in a fresh transaction (up to 5 attempts with jittered backoff). A genuine same-email race still returns HTTP 409 (anti-enumeration). If retries are exhausted, the API now surfaces an error (HTTP 500) instead of a false success.

### Features
- Typed configuration for user.security.*:
  - New @ConfigurationProperties classes: UserSecurityConfigProperties (page/action URIs, URI lists, security scalars), PasswordPolicyConfigProperties (user.security.password.*), and RememberMeConfigProperties (user.security.remember-me.*). All existing config keys are unchanged and continue to bind via relaxed binding.
- Template convenience: a secret-free ${userSecurity} model attribute (UserSecurityUriView via UserSecurityUriControllerAdvice) exposes the configured page/action URIs to Thymeleaf without SpEL bean access. Enabled by default; opt out with user.security.expose-uris-to-model=false.

### Fixes
- Registration deadlock/misreport fixed: concurrent registrations of different emails could deadlock under SERIALIZABLE; the victim was misreported as “user already exists,” rendering the registration‑pending page while no account was created and no email sent. Serialization failures are now retried in a fresh transaction (up to 5 attempts with jittered backoff); true duplicates still yield HTTP 409 (anti‑enumeration), and exhausted retries now return HTTP 500 instead of a false success. Affects all prior versions.
- Remember‑me kebab‑case binding honored: the persistent-token repository condition now uses the canonical kebab key user.security.remember-me.use-persistent-tokens and matches all relaxed spellings. Previously, only the exact camelCase user.security.rememberMe.usePersistentTokens created the repository; kebab-case silently fell back to hash‑based tokens.

### Refactoring
- Internal refactor of user.security.* to typed @ConfigurationProperties: UserSecurityConfigProperties (page/action URIs, URI lists, security scalars), PasswordPolicyConfigProperties, and RememberMeConfigProperties. Config keys are unchanged — no consumer configuration action required.

### Documentation
- CONFIG.md documents startup guards (kebab-only URI spellings now fail fast) and startup-time Bean Validation of configuration ranges.
- MIGRATION.md lists the constructor changes, new startup checks, and context on bcryptStrength defaults.
- CHANGELOG.md documents the remember‑me kebab‑case fix, parity/validation startup checks, and new warnings.
- RELEASE-TESTING.md adds a cross-repo release integration-testing runbook; PUBLISH.md links it.
- README install versions aligned with the 5.2.0 release.

### Testing
- New Testcontainers coverage for racing distinct-email registrations on MariaDB/PostgreSQL; unit tests for transient-failure retries, duplicate-on-retry, and retry exhaustion.
- Parity tests guard defaults and URI-list values against the shipped config file; tests assert model exposure via ${userSecurity}.
- Integration test cleanup made resilient to async verification-token races by retrying FK-constrained teardown.

### Other Changes
- Build: bump Ben Manes Gradle versions plugin to io.github.ben-manes.versions 0.61.0 (replaces deprecated com.github.ben-manes.versions id).

## [5.2.0] - 2026-08-12

This release completes remember‑me (“stay signed in”) with real cookies, optional persistent tokens, and revocation on admin sign‑out/password change, and adds an optional, fail‑closed CAPTCHA layer (Turnstile adapter and a provider‑neutral SPI) for unauthenticated, email‑sending APIs. It also closes a CAPTCHA path‑matching bypass and expands docs and tests.

SemVer classification: minor — introduces new public extension points and properties (CAPTCHA SPI, remember‑me options) while keeping defaults inert unless opted in.

### Security
- CAPTCHA enforcement bypass closed: the CAPTCHA interceptor now matches the same parsed RequestPath and PathPatterns the dispatcher uses, so encoded or matrix‑parameter variants that previously slipped through enforcement can no longer reach handlers without verification. With CAPTCHA enabled, such requests now fail closed (HTTP 403 with JSON body code 8) instead of proceeding.
- Fail‑closed CAPTCHA by default:
  - The provider SPI distinguishes VERIFIED vs REJECTED vs ERROR; provider outages or unexpected errors are treated as enforcement failures (HTTP 403, code 8), preventing accidental fail‑open during incidents.
  - Startup guard: enabled CAPTCHA with no resolvable provider or a provider that reports it cannot verify anything fails application startup by default; see Behavior changes for the opt‑out.
- Persistent remember‑me token revocation: SessionInvalidationService removes a user’s persistent tokens on both invalidateUserSessions and invalidateSessionsAfterPasswordChange so tokens cannot outlive a global admin sign‑out or a password change.
- Secret handling: WebSecurityConfig excludes the remember‑me signing key from Lombok‑generated toString() to avoid leaking secrets in logs.

### Breaking Changes
- For consumers that subclass framework configuration/services only: WebSecurityConfig and SessionInvalidationService constructors now accept ObjectProvider<PersistentTokenRepository>; update subclasses accordingly. Regular consumers (not subclassing) are unaffected.

### Behavior changes (client impact)
- CAPTCHA enablement and startup behavior:
  - With user.security.captcha.enabled=true, startup now fails if no provider can verify challenges (missing Turnstile secret/site key, absent bean, or unknown provider). Set user.security.captcha.allow-unusable-provider=true to start with an ERROR banner instead (still fail‑closed at runtime).
- CAPTCHA‑protected endpoints and client contract (effective only when user.security.captcha.enabled=true):
  - Protected actions: POST /user/registration, POST /user/registration/passwordless (newly protected), POST /user/resetPassword, and POST /user/resendRegistrationToken.
  - Clients must send the CAPTCHA token as X-Captcha-Token (preferred) or cf-turnstile-response (query param). Missing/invalid/unverifiable tokens return HTTP 403 with JSON body code 8 and a customizable message.
- Remember‑me now functional when opted in:
  - If you enable remember‑me and supply a signing key and your login form posts the configured remember‑me parameter, the framework now issues remember‑me cookies and honors them for subsequent session‑less requests.
  - Opting into persistent tokens (user.security.rememberMe.usePersistentTokens=true) requires the persistent_logins table; the provided DDL is included in db-scripts (username widened to 255).
  - Behind TLS‑terminating proxies, ensure the request scheme is correctly inferred so Secure cookies are marked as such (see server.forward-headers-strategy guidance in the docs).
  - Hash‑based mode has no server‑side state (admin revocation is not possible there); password changes inherently invalidate those cookies via the signature.

### Features
- Complete remember‑me support:
  - WebSecurityConfig adds properties (defaulting to Spring Security defaults): user.security.rememberMe.tokenValiditySeconds (1209600 = 14 days), user.security.rememberMe.rememberMeParameter, user.security.rememberMe.rememberMeCookieName (default remember-me), and user.security.rememberMe.useSecureCookie (unset = follow request scheme).
  - Optional persistent token store: user.security.rememberMe.usePersistentTokens=true contributes a JdbcTokenRepositoryImpl (ConditionalOnMissingBean) backed by the consumer’s DataSource; persistent_logins DDL added.
  - SessionInvalidationService revokes persistent tokens on invalidateUserSessions and invalidateSessionsAfterPasswordChange; failures are logged and swallowed so primary operations cannot be rolled back or misreported.
- Optional CAPTCHA with provider‑neutral SPI and Turnstile adapter:
  - SPI: spring.user.captcha.CaptchaService with CaptchaContext and three‑way CaptchaVerification; actions are defined by CaptchaAction (single source for paths and per‑action toggles).
  - Auto‑configuration: CaptchaAutoConfiguration wires CaptchaValidationInterceptor for protected actions and exposes the provider’s site key to MVC templates via the captchaSiteKey model attribute.
  - Properties: user.security.captcha.enabled (default false), user.security.captcha.provider (default turnstile), user.security.captcha.allow-unusable-provider (default false), per‑action toggles user.security.captcha.protect.registration / .passwordless-registration / .reset-password / .resend-registration-token (default true each).
  - Token transport contract: clients send X-Captcha-Token or cf-turnstile-response; on failure the API responds 403 with JSON body code 8.
  - Optional dependency: the Turnstile adapter is provided via an optional ds-spring-cf-turnstile dependency; a consumer‑supplied CaptchaService bean takes precedence.

### Fixes
- Enforced CAPTCHA on path variants to close a matcher‑mismatch bypass: percent‑encoded segments and matrix parameters can no longer disagree with enforcement; unexpected inputs are treated as protected and fail closed (HTTP 403, code 8). StrictHttpFirewall still rejects matrix parameters with 400 by default; if a consumer relaxes it, the interceptor enforces 403.

### Refactoring
- CAPTCHA SPI redesign and hardening:
  - CaptchaService.verify now consumes CaptchaContext and returns CaptchaVerification (VERIFIED/REJECTED/ERROR); unknown actions fail closed.
  - Protected paths moved onto CaptchaAction; rejections publish AuditEvents, log the resolved client IP, and serialize the real JSONResponse.

### Documentation
- CONFIG.md/README.md: full remember‑me and CAPTCHA configuration, token transport, provider trade‑offs (hash‑based vs persistent), persistent_logins requirement, and proxy/Secure cookie guidance; corrected disabled‑state bean wording and noted custom PathPatternParser caveat.
- MIGRATION.md: note for the new ObjectProvider<PersistentTokenRepository> constructor parameter on WebSecurityConfig and SessionInvalidationService (subclasses only).
- Compatibility matrix updated to the 5.1.x framework family.

### Testing
- RememberMeIntegrationTest and RememberMePersistentTokenIntegrationTest cover cookie issuance, session‑less re‑auth (RememberMeAuthenticationToken), event publishing, password‑change rejection, persistent store gating/override, and revocation on both invalidation paths.
- RememberMeCustomConfigIntegrationTest validates non‑default parameter/cookie names, validity, and forced Secure flag; RememberMeDisabledByDefaultIntegrationTest proves the default is inert.
- CAPTCHA integration tests cover protection and per‑action toggles, fail‑closed behavior, provider wiring (no network), advice wiring, and executor drain on reject paths.

### Other Changes
- Dependency/tooling bumps: com.tngtech.archunit:archunit-junit5 to 1.5.0, org.hibernate.validator:hibernate-validator to 9.1.3.Final, com.github.ben-manes.versions to 0.60.0, Gradle wrapper to 9.7.0.
- Code style cleanup: standardized indentation in CAPTCHA SPI/adapter.

## [5.1.1] - 2026-07-24

This release hardens post-login redirect handling so browser auto-probes (e.g., Safari’s /apple-touch-icon.png) can no longer hijack where users land after authentication, and it auto-unprotects common probe paths so they no longer bounce unauthenticated users to the login page. No endpoints, response code contracts, or user.* properties changed.

SemVer classification: patch — security hardening and small defaults-only behavior adjustments; no new public API and no source/binary-incompatible changes for consuming applications.

### Security
- Hardened, consumer-overridable RequestCache to prevent post-login redirect hijacking:
  - A new default RequestCache bean is contributed by UserSecurityBeansAutoConfiguration (ConditionalOnMissingBean). It uses HttpSessionRequestCache with a stricter matcher that saves only plausible user navigations:
    - GET requests that explicitly accept text/html (Accept: */* is ignored — real navigations list text/html).
    - Not XHR (X-Requested-With: XMLHttpRequest), not HTMX (HX-Request), and not static-asset/auto-probe paths.
    - Excludes well-known probe/static paths: /apple-touch-icon*, /favicon*, /.well-known/, and common static file extensions (png, ico, css, js, fonts, etc.).
  - WebSecurityConfig now wires that RequestCache into http.requestCache(...), and LoginSuccessService reads from the same injected RequestCache, ensuring the save and read sides are consistent — so the user is redirected back to the original protected page they clicked, not to an auto-probed icon URL.
  - Consumer impact:
    - If you want Spring Security’s default (save-anything) semantics, define your own RequestCache bean; the framework will back off and use yours in both the filter chain and LoginSuccessService.
    - If you previously relied on saving non-HTML, XHR/HTMX, or asset fetches to the saved request, explicitly override the RequestCache to restore that behavior.

### Behavior changes (client impact)
- getUnprotectedURIsList() now auto-unprotects browser/crawler probe paths for every consumer:
  - /apple-touch-icon*.png, /favicon.*, and /.well-known/** are added to the permitAll list by default (least-privilege patterns, narrowly scoped).
  - Under user.security.defaultAction=deny, unauthenticated requests to these probe URLs will now reach your app (typically 200 if you serve the asset, or 404 if you don’t) instead of 302 redirecting to the login page. This reduces noisy, misleading login redirects triggered by the browser while the login page is rendering.
  - If your application intentionally kept any of these paths protected, define your own SecurityFilterChain bean to fully control the permitAll surface.

### Fixes
- Post-login redirect correctness: SavedRequestAwareAuthenticationSuccessHandler (via LoginSuccessService) now reads from the same RequestCache instance the filter chain writes to, so a consumer override is honored end-to-end and the redirect target can’t be silently lost or replaced by a browser probe.

### Documentation
- README installation snippets updated to 5.1.1 for Spring Boot 4.x.
- CHANGELOG housekeeping: deduplicated a prior section and removed stray titles; no behavioral impact.

### Testing
- Added RequestCacheHardeningTest to prove that an HTML navigation survives an /apple-touch-icon.png probe on the same session, and that probes/partials (HTMX/XHR), non-HTML requests, and POSTs are not saved.
- Added WebSecurityAuthorizationDenyTest coverage for the new auto-unprotected probe paths (asserting 404 rather than a 302-to-login when they aren’t listed in configuration).
- Stabilized parallel tests:
  - Introduced a thread-local StatementCountInspector (wired via spring.jpa.properties.hibernate.session_factory.statement_inspector) so N+1 query-count assertions are isolated from concurrent tests.
  - De-flaked a warning-count assertion in UserAPIUnitTest under parallel execution.

### Other Changes
- build.gradle: bumped org.hibernate.validator:hibernate-validator to 9.1.2.Final for tests.
- Release tooling: the generate_changelog.py script was hardened (never blocks a release, improved style/exemplar use); no impact on runtime behavior for consumers.

## [5.1.0] - 2026-07-10

Security hardening from the SUF review series (SUF-01 through SUF-06). Most changes are backward compatible. The one notable behavior change: `POST /user/setPassword` is now **disabled by default** (SUF-02) — see **Behavior changes** below.

This is a **minor** release (`5.1.0`): it adds new public API — the `StepUpService` SPI and new `user.security.*` properties (`appUrl`/`trustedHosts`/`requireCanonicalAppUrl`, `allowInitialPasswordSetWithoutStepUp`) — alongside the security hardening. No source- or binary-incompatible API changes were made (a consuming app compiles and its tests pass unchanged). The one runtime behavior change (`setPassword` disabled by default) is a fail-closed security default that is reversible with a single documented property, so it does not warrant a major bump; consumers whose passwordless users set an initial password must set `user.security.allowInitialPasswordSetWithoutStepUp=true` or provide a `StepUpService` bean (see **Behavior changes** and `MIGRATION.md`).

### Security
- **SUF-01 — Host-header link poisoning (CWE-640): the ordinary request host is now allow-listed, not just `X-Forwarded-Host`.** When `user.security.trustedHosts` is configured, the finally-chosen host for a password-reset / verification link — including the ordinary request server name, which on common servlet containers is derived from the attacker-influenceable `Host` header — must be in the allow-list. A non-allow-listed host now falls back to the first configured trusted host (a known-good canonical authority) instead of being emitted into the link. Matching on this ordinary-host path is case-insensitive (RFC 4343; previously only the forwarded-host path was), and blank/whitespace `trustedHosts` entries are ignored.
  - New opt-in property **`user.security.requireCanonicalAppUrl`** (default `false`): when `true`, application startup fails unless `user.security.appUrl` or a non-empty `user.security.trustedHosts` is configured — a hard guarantee that email links can never derive their authority from a spoofable `Host` header. The default stays `false` in this release (a startup warning is logged instead), and is **planned to become the default in a future major version**. Setting `user.security.appUrl` (recommended) or `trustedHosts` in production is advised regardless of this flag.
- **SUF-02 — Step-up required to set an initial password on a passwordless account.** `POST /user/setPassword` adds a durable password to a passwordless (passkey-only) account, but previously required only an authenticated session. A new SPI, **`StepUpService`**, lets a consuming application require a fresh proof of presence/possession (WebAuthn assertion, TOTP, recent-auth) before the operation. If a `StepUpService` bean is present it is required (failure → `HTTP 401`); if none is present the endpoint is **disabled by default** (`HTTP 403`). Set **`user.security.allowInitialPasswordSetWithoutStepUp=true`** to keep the previous session-only behavior. The two failure modes use distinct response `code` values so a client can tell them apart — step-up denied is `code 6` (`HTTP 401`), disabled-by-default is `code 7` (`HTTP 403`) — and the library logs a startup warning when the endpoint is left disabled-by-default so the state is visible at boot rather than only when a user hits the `403`. (The full WebAuthn step-up primitive is tracked separately; this ships the interim guard.)
- **SUF-03 — Revoke every user session on account delete/disable, after the change commits.** Deleting or disabling an account now revokes *all* of that user's active sessions (not just the caller's current request; `DSUserDetails` caches the enabled flag at login and is not re-checked per request). Revocation is deferred until *after* the delete/disable transaction commits, closing a race where a login landing between the session scan and the commit could register a new, surviving session. If the transaction rolls back, sessions are no longer revoked.
- **SUF-04 — Authenticated password change participates in brute-force lockout.** `POST /user/updatePassword` now rejects a locked account up front with `HTTP 423 Locked`, reports a wrong current password to `LoginAttemptService` (counting toward lockout, matching the login path), and resets the counter on success. **Passwordless (passkey-only / OAuth-only) accounts** — which have no current password to verify — are rejected up front with `HTTP 400` (the message directs the user to `POST /user/setPassword`) and **never feed the lockout counter**, preventing a session-holding caller from locking such an account out of every authentication method.
- **SUF-05 — Password-reset token no longer leaks via Referer or caches (CWE-598).** The reset flow carries the token in the page URL; the library now sets `Referrer-Policy: no-referrer` and `Cache-Control: no-store` on the reset pages (via a scoped interceptor over the configured reset URIs) so the token is not sent in the `Referer` header or written to shared/browser caches. The token-in-body `POST /user/savePassword` contract is unchanged (non-breaking); residual address-bar/history exposure remains and is documented.

### Fixes
- **SUF-06 (docs)** — Corrected the documented audit-log rotation default in `CONFIG.md` (rotation stays opt-in / `0` by design).
- **SUF-06 (code hardening)** — `showChangePasswordPage` no longer mints an `HttpSession` for the anonymous token-validation request (session amplification), and audits an invalid token as `Failure` rather than `Success`. Audit-log rotation intentionally remains disabled by default (rotated archives are excluded from GDPR/audit queries); rate-limiting anonymous endpoints remains delegated to Bucket4J.

### Behavior changes (client impact)
- **`POST /user/setPassword` is disabled by default (SUF-02).** It returns `HTTP 403` (response `code 7`) unless a `StepUpService` bean is provided (then step-up is required; failures return `HTTP 401`, response `code 6`), or `user.security.allowInitialPasswordSetWithoutStepUp=true` is set to restore the previous session-only behavior. Consumers whose passwordless users set an initial password must choose one of those options.
- `POST /user/updatePassword` can now return `HTTP 423 Locked` (account locked) in addition to its existing `200`/`400`. Clients that treat any non-`200` as a generic failure need no change; clients that branch on status can surface the locked state. A passwordless account calling this endpoint receives `400` with a "no password set" message and is directed to `POST /user/setPassword`.

### Documentation
- `CONFIG.md`: documented `user.security.requireCanonicalAppUrl`, the ordinary-host allow-list behavior, and `user.security.allowInitialPasswordSetWithoutStepUp` / the `StepUpService` SPI; corrected the account-lockout property prefixes to `user.security.*`; noted that `/user/updatePassword` participates in lockout.
- `MIGRATION.md`: the credential-changes section no longer states `/user/updatePassword` is "unchanged"; documented the `setPassword` step-up requirement / default-disabled behavior and the opt-in flag; documented the `requireCanonicalAppUrl` opt-in and corrected the trusted-host fallback description.
- Registered `user.security.requireCanonicalAppUrl` and `user.security.allowInitialPasswordSetWithoutStepUp` in the Spring configuration metadata (`additional-spring-configuration-metadata.json`) so both surface in IDE property auto-completion. Clarified the `StepUpService` SPI Javadoc: the request body has already been consumed by the target endpoint's `@RequestBody` binding before `isStepUpSatisfied` runs, so implementations must read the step-up proof from a header, request parameter, or the session (not the body).

### Testing
- Added unit and full-context coverage: passwordless `updatePassword` rejection without touching the lockout counter; end-to-end lockout through a real Spring context; session revocation deferred to after commit (delete and disable paths); `AppUrlResolver` ordinary-host allow-list (blank-entry filtering, case-insensitive matching, IPv6 literal); `user.security.requireCanonicalAppUrl` through real `@Value` binding plus strict-mode assertions; `setPassword` step-up guard (disabled-by-default, opt-in flag, `StepUpService` grant/deny); the distinct disabled-vs-denied response codes; the startup warning emitted when `setPassword` is left disabled-by-default; reset-page security headers; and the anonymous-session / audit-status hygiene on `showChangePasswordPage`. Added full-context tests that boot the real `ObjectProvider<StepUpService>` (a passwordless `setPassword` returns `403`) and verify the `WebInterceptorConfig`-wired reset-page headers survive the Spring Security filter chain.

## [5.0.1] - 2026-06-15
### Features
- WebAuthn credential-management re-authentication now returns distinct HTTP status codes
  - Affects: DELETE /user/webauthn/password, DELETE /user/webauthn/credentials/{id}, PUT /user/webauthn/credentials/{id}/label
  - Status mapping:
    - Missing/blank currentPassword → 400 Bad Request
    - Incorrect currentPassword → 401 Unauthorized
    - Account locked (too many failed attempts) → 423 Locked
  - Implementation details:
    - Added WebAuthnReauthenticationException (401) and WebAuthnAccountLockedException (423), both extend WebAuthnException (400 default).
    - WebAuthnManagementAPI.requireCurrentPasswordIfSet now:
      - Checks lock first; if locked, throws WebAuthnAccountLockedException (423) before any password verification.
      - Throws WebAuthnException (400) when currentPassword is missing/blank; this does not count toward lockout.
      - On wrong password, increments LoginAttemptService, then throws WebAuthnReauthenticationException (401).
      - On success, clears failed-attempt counter via LoginAttemptService.loginSucceeded to mirror login semantics.
    - WebAuthnManagementAPIAdvice maps subtypes to precise statuses; base WebAuthnException remains 400.
  - Client impact:
    - These endpoints were introduced in 5.0.0 and previously returned 400 for all failures; clients can now branch on 400/401/423 to give better UX.
    - If a client already treated any 4xx as “re-auth failed,” no change is required.

### Fixes
- Security: trustedHosts matching is now case-insensitive (RFC 4343)
  - AppUrlResolver normalizes configured user.security.trustedHosts to lower case and lower-cases X-Forwarded-Host during comparison.
  - Prevents legitimate mixed-case hosts (e.g., App.Example.Com) from being ignored on the CWE-640 path, which previously forced a fallback to the container’s server name.
  - Continues to honor only the first entry in a multi-valued X-Forwarded-Host (proxy chains).
- Model: revert Role.privileges to FetchType.EAGER (User.roles remains LAZY)
  - Addresses LazyInitializationException footgun when calling role.getPrivileges() outside an open transaction/session, for negligible performance gain.
  - Rationale: privileges are small, static reference data; there’s no bulk-load path across many Roles.
  - Performance is preserved: the authentication path still loads User → roles → privileges in one round trip via UserRepository.findWithRolesByEmail using @EntityGraph.
  - Repository Javadoc clarified: the two-level entity graph yields a Cartesian product of roles × privileges that Hibernate de-duplicates via Sets; acceptable for a single user.

### Breaking Changes
- Refined HTTP statuses on WebAuthn credential-management re-authentication failures
  - In 5.0.0, missing/incorrect/locked cases all returned 400; in 5.0.1 they return 400/401/423 respectively.
  - These endpoints are new as of 5.0.0. Most clients won’t break if they handled any 4xx generically; update only if you explicitly expected 400 for all re-auth failures.

### Documentation
- CHANGELOG and MIGRATION updated to document:
  - New WebAuthn re-authentication status codes (400 missing, 401 incorrect, 423 locked) and endpoint list.
  - Role.privileges reverted to EAGER; guidance focuses on laziness only for User.roles.
  - Clarified that the entity-graph load is a “single round trip” (bounded, typically one query).
  - JPA note: @EntityGraph fetch results in a roles × privileges Cartesian product, de-duplicated by Sets; fine for single-user loads, not intended for bulk loads.
  - Tokens (PasswordResetToken, VerificationToken): getUser() is EAGER for detached access; the associated User’s roles remain LAZY—use findWithRolesByEmail when authorities are needed.
- README updates for 5.0.0 release:
  - Installation snippets bumped to 5.0.0; compatibility table reworked (Spring Boot 4.0.x–4.1.x ↔ framework 5.0.x).
  - Notes that framework versioning is independent of Spring Boot’s major; 5.0.0 is a breaking release with a reverse-proxy configuration requirement (user.security.appUrl or trustedHosts).
  - Spring Boot badge updated to 4.0 | 4.1; spring-retry doc dependency adjusted to 2.0.13.

### Testing
- Added WebAuthnManagementAPIAdviceTest to verify precise exception-to-status mapping:
  - Base WebAuthnException → 400, WebAuthnReauthenticationException → 401, WebAuthnAccountLockedException → 423, WebAuthnUserNotFoundException → 404.
- Tightened WebAuthn API unit tests to expect specific exception subtypes:
  - Locked accounts now raise WebAuthnAccountLockedException; wrong currentPassword raises WebAuthnReauthenticationException.
  - Verified loginAttemptService integration: wrong password increments failures; success resets.
- Updated integration tests:
  - Incorrect currentPassword paths now assert 401 (previously 400) for delete/rename credential flows.
- AppUrlResolverTest
  - New case-insensitivity test to confirm mixed-case allow-list and forwarded host match correctly.
- Repository tests
  - UserRepositoryEntityGraphTest Javadoc/comments corrected to reflect Role.privileges EAGER and User.roles LAZY; continues to verify that plain findByEmail leaves roles uninitialized.

## [5.0.0] - 2026-06-15

> **Major release — contains breaking changes** across the Java API, HTTP/response contracts, database schema, required configuration, and bean/auto-configuration structure. Read [`MIGRATION.md`](MIGRATION.md) ("Migrating to 5.0.x") before upgrading.
>
> **⚠️ ACTION REQUIRED if you run behind a reverse proxy:** password-reset and email-verification links are now built from a configured canonical URL and ignore `X-Forwarded-Host` unless it is explicitly allow-listed. Set `user.security.appUrl` (recommended) or `user.security.trustedHosts`, otherwise your reset/verification links will point at the wrong host. See `MIGRATION.md`.

### Features
- Canonical app URL resolution for security emails
  - Introduced AppUrlResolver and new properties user.security.appUrl and user.security.trustedHosts.
  - Password reset and email verification links are now built from the configured canonical URL. If unset, X-Forwarded-Host is honored only when the first value in the header is on the trusted allow-list; otherwise the server name is used.
  - Forwarded port handling derives the port from X-Forwarded-Port or, if absent, from the forwarded scheme to avoid leaking internal ports. Default ports (80/443) are omitted. Trailing slashes in configured URLs are stripped to prevent double slashes in links.
  - Provided a default AppUrlResolver bean (customizable by consumers).

- Auto-configuration entry point and toggleable cross-cutting features
  - UserConfiguration is now a proper @AutoConfiguration.
  - Added independent opt-out toggles (default true): user.async.enabled, user.retry.enabled, user.scheduling.enabled, user.method-security.enabled.

- Performance: authority loading without N+1
  - Switched User.roles and Role.privileges to LAZY and added UserRepository.findWithRolesByEmail with @EntityGraph to fetch roles and privileges in a single query on the authentication path (DSUserDetailsService, OAuth2/OIDC paths).
  - Adjusted dependent services (e.g., UserService authWithoutPassword) to avoid touching lazy collections outside a session.

### Fixes
- Anti-enumeration hardening for registration flows
  - /user/registration and /user/registration/passwordless now always return the same generic 200 success-shaped body for both new and already-registered emails.
  - /user/resendRegistrationToken always returns a uniform 200 response, regardless of unknown email or already-verified accounts.
  - Added audit events (Registration/PasswordlessRegistration “Failure”) for guard denials and duplicate-email attempts; no registration event is published in duplicate cases.

- Require current password for sensitive WebAuthn operations
  - Credential-altering operations (remove password, delete/rename passkey) now require currentPassword when the account has a password set; requests missing/incorrect passwords are rejected with 400.
  - Integrated with lockout: locked accounts are rejected, wrong passwords are reported to LoginAttemptService (count toward lockout), and success resets the counter.
  - For passwordless accounts, currentPassword is not required (documented residual risk remains unchanged).

- Hardened forwarded header handling in AppUrlResolver (CWE-640)
  - Parses multi-valued X-Forwarded-Host (uses first value), validates X-Forwarded-Proto to http/https only, and sanitizes attacker-controlled values before logging.

- Validation error handling improvements
  - GlobalValidationExceptionHandler now:
    - Scopes to library controllers only (doesn’t override consumer apps’ error handling).
    - Returns 400 for class-level constraints (e.g., @PasswordMatches) and handles ConstraintViolationException with a structured body.
  
- Role/privilege setup robustness
  - Startup setup is idempotent and concurrency-safe for multi-node startup:
    - Unique constraints added to role.name and privilege.name.
    - Insertions run in REQUIRES_NEW, catch unique violations, and re-read existing rows (first-writer-wins).
    - Null/blank privilege names from configuration are now guarded and filtered with warnings.

- Message bundle registration no longer overrides consumers
  - Replaced hard-coded spring.messages.basename with a MessageSource EnvironmentPostProcessor that appends the library bundle (messages/dsspringusermessages) additively and de-duplicates entries. Consumer keys win on collisions.

- Minor stability and correctness
  - Stripped trailing slash from configured appUrl to honor “no trailing slash” contract.
  - Marked RolePrivilegeSetupService.alreadySetup volatile to ensure visibility across threads.

### Breaking Changes
- Security email host resolution
  - Reset/verification links no longer trust X-Forwarded-Host by default. Configure user.security.appUrl (recommended) or user.security.trustedHosts; otherwise links may target the internal host.

- HTTP/response contract changes (anti-enumeration)
  - /user/registration and /user/registration/passwordless for existing emails return a generic 200 success body (previously 409).
  - /user/resendRegistrationToken now always returns a generic 200 success body (previously 409 for already-verified or 500 for unknown email).
  - Clients must stop branching on the old 409/500 codes.

- Re-authentication requirement for credential changes
  - DELETE /user/webauthn/password now accepts a JSON body {"currentPassword": "..."} and requires it for password-holding accounts.
  - DELETE /user/webauthn/credentials/{id} and PUT /user/webauthn/credentials/{id}/label require currentPassword in the body when the account has a password.
  - Update clients to supply currentPassword where applicable.

- Database schema changes
  - Added UNIQUE + NOT NULL on password_reset_token.token and verification_token.token.
  - Added UNIQUE + NOT NULL on role.name and privilege.name.
  - Consumers managing schema manually must apply DDL and reconcile duplicates/nulls ahead of time.

- Bean namespacing to avoid collisions
  - Many library beans now use explicit ds*-prefixed names (e.g., dsUserService, dsMailService, dsUserEmailService, dsUserDetailsService, dsLoginAttemptService, dsSessionInvalidationService, dsPasswordPolicyService, dsAuthorityService, dsRolePrivilegeSetupService, dsMailContentBuilder, dsUserAPI, dsGdprAPI, dsMfaAPI, dsWebAuthnManagementAPI, dsUserActionController, dsUserPageController). By-type injection is unaffected; update any by-name @Qualifier/@Resource/@DependsOn references.

- Configuration model
  - UserConfiguration is now @AutoConfiguration and should not be directly @Import-ed or picked up by consumer @ComponentScan. Use the new opt-out properties for cross-cutting features as needed.

- Event payloads no longer carry entities
  - OnRegistrationCompleteEvent, UserPreDeleteEvent, and ConsentChangedEvent now carry ids/scalars (userId, userEmail, etc.) instead of live JPA User entities. Update listeners to use the new accessors and load entities as needed within a transaction.

- Entity equals/hashCode semantics
  - User, PasswordResetToken, VerificationToken, PasswordHistoryEntry, WebAuthnCredential, and WebAuthnUserEntity now use identity-based (id-only) equality (WebAuthnCredential/WebAuthnUserEntity use their assigned String keys).
  - toString excludes collections/associations and secrets (passwords, tokens, keys).
  - Avoid using unsaved (id == null) entities as Set/Map keys.

- Package consolidation
  - GlobalValidationExceptionHandler moved from com.digitalsanctuary.spring.user.exception to com.digitalsanctuary.spring.user.exceptions.

### Refactoring
- Event data model refactor to id/DTO-based payloads to eliminate detached-entity hazards in async listeners. Adjusted RegistrationListener and UserEmailService to reload User by id.
- Replaced @Data on entities with explicit id-only equals/hashCode and safer toString (no secret leakage).
- Moved EnvironmentPostProcessor registration from spring.factories to the modern .imports file.
- Continued bean namespacing (ds* names) across remaining high-collision services and helpers.

### Documentation
- Migration Guide (MIGRATION.md) expanded for 5.0.x:
  - Reverse-proxy configuration (ACTION REQUIRED).
  - Schema migrations for token and role/privilege uniqueness.
  - Anti-enumeration response changes (including passwordless registration).
  - Re-authentication requirements for credential changes.
  - Lazy-loading guidance and remediation patterns.
  - Entity id-based equality caveats.
  - Event payload changes.
  - Validation advice scope change.
  - Package consolidation.
  - Bean name namespaces.
  - Auto-configuration toggles.
- CHANGELOG.md updated with all of the above and clarified scope of security hardening.
- README dependency instructions updated to 5.0.0, with a Spring Boot compatibility note.

### Testing
- Added comprehensive tests:
  - AppUrlResolver: trusted hosts, multi-valued forwarded headers, proto validation, port derivation, IPv6, context path, trailing slash behavior.
  - WebAuthnManagementAPI: currentPassword requirement, lockout integration, success/denial paths; integration tests for delete/rename flows and error messaging.
  - Registration anti-enumeration and guard behavior: uniform responses, event/audit expectations for both form and passwordless endpoints.
  - MessageSourceEnvironmentPostProcessor: additive basename merge and message resolution across consumer and library bundles.
  - Validation advice scope and behavior: ensures only library controllers are targeted; asserts 400 handling for class-level constraints.
  - Role/Privilege setup: concurrency/idempotency behavior and uniqueness enforcement; guards for null/blank privilege names.
  - Repository entity-graph: verifies single-query fetch of roles/privileges, no LazyInitializationException after detach, bounded query count.
  - Entity equality/toString: id-only equality contract, exclusion of secrets from toString.
  - GDPR export: reload with entity-graph to output role names safely.

### Other Changes
- Dependencies: built and verified against Spring Boot 4.1.0; starters remain compileOnly for consumers to control their Boot version.
- Audit-log injection (originally slated here as a JSON-per-line format change) was already resolved in 4.4.0 via field sanitization (CR/LF and `|` stripped). The breaking JSON-per-line conversion was intentionally **not** carried into 5.0.0, as it offered no additional security benefit.

## [4.4.0] - 2026-06-15
### Features
- Token security hardened: verification and password-reset tokens are now hashed at rest (HMAC-SHA-256 when user.security.tokenHashSecret is set; plain SHA-256 otherwise). Dual-read ensures pre-upgrade plaintext tokens still work until expiry. Only one active token per user is kept; generators delete any previous token before issuing a new one. New properties:
  - user.security.tokenHashSecret
  - user.security.passwordResetTokenValidityMinutes
  - user.registration.verificationTokenValidityMinutes
- Session UX and security during password changes:
  - New default behavior preserves the current session and regenerates its ID after a self‑service password change (or removing a password), invalidating only other sessions. Toggle with user.session.invalidation.keep-current-session-on-password-change (default true). Token-based resets still invalidate all sessions.
- Extensibility and override model:
  - Security core beans (PasswordEncoder, SessionRegistry, RoleHierarchy, DaoAuthenticationProvider) moved to a dedicated auto-configuration with @ConditionalOnMissingBean so consumers can override them safely.
  - AuditLogWriter and MailService moved to an auto-configuration and guarded by @ConditionalOnMissingBean; MailService created via a bean (still lifecycle-managed), allowing full replacement.
  - SecurityFilterChain is now contributed via auto-configuration and ordered at low precedence; it coexists with additional, differently named consumer chains. Full replacement requires defining a bean named securityFilterChain.
- MFA improvements:
  - Factor merging enabled using a public-API BeanPostProcessor that sets mfaEnabled=true on authentication-processing filters when user.mfa.enabled=true. This fixes the “second factor replaces first” issue by merging factor authorities across steps.
  - When MFA is enabled, the configured factor entry-point URIs (passwordEntryPointUri and webauthnEntryPointUri) are auto-unprotected to prevent redirect loops.
- WebAuthn integration polish:
  - Success handler now converts the principal to DSUserDetails and publishes a second InteractiveAuthenticationSuccessEvent with the converted auth so profile listeners run for passkey logins too.
- Audit logging improvements:
  - Optional file rotation (maxFileSizeMb, maxFiles) and explicit durability tradeoffs documented; configurable flushOnWrite and flushRate; bounded query memory (ring buffer limited by user.audit.maxQueryResults).
  - Log writer sanitizes CR/LF and pipe characters in all fields to prevent log forging and parsing issues.
- Mail delivery hardening:
  - Dedicated bounded executor (dsMailExecutor) for @Async mail to avoid starving the shared pool during SMTP stalls; configurable override by bean name.
  - Mail is now genuinely optional: when no JavaMailSender is available, a single startup warning is logged and send operations are safely no‑ops (email-dependent features degrade gracefully).
- Session clustering: User, Role, Privilege are now Serializable, enabling distributed/persistent sessions (e.g., Spring Session).

### Fixes
- Token replay under concurrency:
  - Verification and password reset flows now use conditional DELETE-by-token as the atomic single-use guard. Exactly one concurrent caller can consume a token; losers see invalid/expired results. Expired tokens are also cleaned up on validate.
- GDPR deletion atomicity and event timing:
  - The deletion runs inside a real @Transactional boundary (self-proxied call) and publishes UserDeletedEvent only after commit via TransactionSynchronization.afterCommit. Failures during contributor cleanup roll back the entire operation and publish no event.
- Audit safety and visibility:
  - Sanitize audit fields (strip CR/LF and ‘|’); corrected comments and defaults. Rotation defaults disabled to avoid hiding older events from readers until multi-file reading is implemented.
- Security filter-chain coexistence:
  - Library filter chain no longer disappears when a consumer adds a second chain. The back-off is now by bean name (securityFilterChain), allowing additional chains to coexist. Regression tests added.
- OAuth2/OIDC hardening:
  - Enforce account status uniformly: locked/disabled accounts are rejected on OAuth2/OIDC/WebAuthn paths (not just form login).
  - Validate email_verified on Google, OIDC, and Facebook (both email_verified and verified claims); explicitly false rejects; absent claims are trusted.
  - Failure handler no longer logs PII or raw messages; stores only a generic safe message in session; maps email_not_verified to a specific generic message; uses getSession(false) so scanners cannot force session creation.
- Session security:
  - SessionRegistry is now wired into the filter chain; session invalidation and concurrent session counting work as intended.
  - Programmatic login rotates the session ID to prevent fixation; logout now uses LogoutSuccessService so a Logout audit event is published.
- Registration robustness:
  - Duplicate registration is serialized using SERIALIZABLE isolation and unique email constraint; race losers receive a UserAlreadyExistException instead of raw DB errors.
  - Internal persist* methods now protected to ensure Spring proxies can override them across packages in Spring Framework 7 (fixes NPEs due to package-private methods not being proxied).
- Brute-force lockout correctness under load:
  - Failed attempts increment is now an atomic DB UPDATE; prevents race conditions allowing attackers to avoid lockout.
- Thymeleaf templates and mail defaults:
  - Removed test-only CSRF exemption from default properties; user.mail.fromAddress now defaults to blank with a startup warning if a sender exists but no from address is set.
- Passay upgrade compatibility:
  - PasswordPolicyService adjusted for Passay 2.0 API and package changes.
- Authorities correctness:
  - Granted authorities now include role names (e.g., ROLE_ADMIN) in addition to privilege names; hasRole() checks now work correctly.

### Breaking Changes
- SecurityFilterChain override model:
  - Changing the back-off to bean-name based means additional consumer chains will now coexist with the library chain. To fully replace the library chain, define a bean named securityFilterChain. Existing apps that relied on any chain suppressing the library chain may now see both chains active; adjust bean naming or reproduce desired rules as needed.
- UserEmailService constructor signature:
  - Now requires a TokenHasher. If you subclass UserEmailService, update your constructor to accept and pass the TokenHasher to super().
- Passay upgrade to 2.0.0:
  - Package relocations (rules under org.passay.rule, character data under org.passay.data), PasswordValidator API changes. If you depend on Passay directly, update imports and ensure you don’t downgrade passay via your BOM.
- Transactional behavior of user registration/password changes:
  - Password hashing now happens outside DB transactions; DB writes run in short, separate transactions. As a result, registerNewUserAccount, changeUserPassword, and setInitialPassword no longer enlist in caller transactions. Outer transaction rollbacks won’t roll back the registration/password change; adjust flows if you previously depended on the old semantics.
- Default session handling on password change:
  - New default preserves/regenerates current session and invalidates others. Set user.session.invalidation.keep-current-session-on-password-change=false to restore prior “invalidate everything” behavior.

### Refactoring
- Moved MFA factor-merging BeanPostProcessor into a small, dependency-free MfaFilterMergingConfiguration to avoid early instantiation side-effects; extensive Javadoc added warning that enabling MFA flips mfaEnabled for all AbstractAuthenticationProcessingFilter beans (including consumer-defined filters).
- Moved unconditional security beans (methodSecurityExpressionHandler, HttpSessionEventPublisher, AuthenticationEventPublisher) into an auto-configuration and guarded with @ConditionalOnMissingBean for safe consumer override; relocated @EnableWebSecurity to the filter-chain auto-configuration.

### Documentation
- MIGRATION.md updated:
  - Name-based SecurityFilterChain replacement guidance.
  - Passay 2.0 migration notes.
  - UserEmailService TokenHasher change.
  - New session handling default and toggle.
  - Notes on hashing outside transactions and implications.
- CONFIG.md expanded:
  - Audit durability, flush rates, rotation settings, bounded query scope.
  - Mail executor details and override by bean name.
  - JPA auditing opt-out (user.jpa.auditing.enabled) to avoid hijacking consumer auditing setup.
- PROFILE.md updated with warnings that @Scope is not inherited and to use the provided @SessionScopedProfile meta-annotation.

### Testing
- Concurrency and DB-integration:
  - Token replay guard proven on PostgreSQL and MariaDB Testcontainers with two racing threads; exactly one consumption succeeds and token is removed.
  - Duplicate registration serialization verified on PostgreSQL and MariaDB Testcontainers; one success, one UserAlreadyExistException, never two rows.
- GDPR deletion:
  - After-commit behavior verified: event delivered only after deletion commits; rollback path publishes no event and keeps user.
- Web security:
  - Authorization matrix tests for defaultAction=deny/allow and fail-closed on invalid values.
  - CSRF filter behavior verified (protected URIs require token; exemptions work).
  - Session invalidation integration test ensures SessionRegistry is populated after real login.
  - Logout audit integration test asserts LogoutSuccessService is wired and publishes a Logout audit event.
- OAuth2/OIDC and WebAuthn:
  - Failure handler sanitized behavior covered (generic messages, email_not_verified mapping, no forced session).
  - Account-status enforcement tests for OAuth2/OIDC/WebAuthn paths.
  - WebAuthn success publishes converted InteractiveAuthenticationSuccessEvent.
- User API (re-enabled and modernized):
  - JSON-based flows tested for registration, reset-password request, authenticated password update, and savePassword (reset completion), including expired-token and reused-token paths. Uses an isolated H2 DB lest committed rows race with other suites.
- Miscellaneous:
  - DSUserDetails serialization round-trip test ensures session-stored principal is serializable.
  - Role/privilege authority tests verify role names are included and deduplicated.
  - WebAuthn ownership negative tests: a user cannot delete/rename another user’s credential via IDOR.
  - Numerous unit tests added for SessionInvalidationService, TokenHasher, CompositeRegistrationGuard fail-fast/null behavior, Mail executor wiring, etc.
  - H2 test DB isolation across contexts: each Spring context uses jdbc:h2:mem:testdb-${random.uuid} to prevent parallel context lock contention; restored ambient test profile for legacy @SpringBootTest contexts that rely on it.

### Other Changes
- CI pipeline:
  - Build matrix updated to Java 21 + 25; setup actions bumped to latest majors; CodeQL Action v4; Gradle actions v6; Node 24.
- Dependencies:
  - Spring Boot 4.0.6; Gradle wrapper 9.5.x; Thymeleaf extras springsecurity6 3.1.5; Lombok 1.18.46; Testcontainers 2.0.5; ArchUnit 1.4.2.
- Defaults cleanup:
  - Removed test-only CSRF exemption and test@test.com from shipping defaults; added startup warnings when mail is enabled without from address.
- Minor:
  - AuthorityService now includes role authorities and maintains privilege authorities.
  - Various internal cleanups and comments; additional-spring-configuration-metadata.json entries added for new properties.

## [4.3.2] - 2026-03-28
### Features
- HTMX-aware AuthenticationEntryPoint for session expiry handling
  - Adds HtmxAwareAuthenticationEntryPoint that detects HTMX requests (HX-Request: true) and, instead of a 302 redirect, returns:
    - Status: 401 Unauthorized
    - Header: HX-Redirect: <loginUrl>
    - Body: {"error":"authentication_required","message":"Session expired. Please log in.","loginUrl":"<loginUrl>"}
  - Preserves existing behavior for non-HTMX requests by delegating to the underlying AuthenticationEntryPoint.
  - Auto-configuration: HtmxAwareAuthenticationEntryPointConfiguration registers the entry point only if no AuthenticationEntryPoint bean is provided by the consumer (@ConditionalOnMissingBean). The bean is marked @Primary to avoid NoUniqueBeanDefinitionException if multiple candidates exist.
  - Login entry point selection:
    - When spring.security.oauth2.enabled=true, wraps CustomOAuth2AuthenticationEntryPoint (failureHandler intentionally null to allow the expected redirect behavior).
    - Otherwise wraps LoginUrlAuthenticationEntryPoint.
  - Security configuration update: WebSecurityConfig now always wires exceptionHandling().authenticationEntryPoint(authenticationEntryPoint) using the injected bean (HTMX-aware by default), not just when OAuth2 is enabled. This centralizes and standardizes exception handling.
  - Response details and robustness:
    - Sets response character encoding to UTF-8 and content type to application/json;charset=UTF-8.
    - Escapes backslash, quote, newline, carriage return, and tab in the loginUrl JSON value.
    - Processes HX-Request header case-insensitively.
    - Skips writing if the response is already committed.
  - Consumer override: Define your own AuthenticationEntryPoint bean to replace the default behavior.

### Fixes
- HTMX redirect respects servlet context path
  - When server.servlet.context-path is configured (e.g., /app), the HX-Redirect header and the JSON loginUrl now prepend the context path (e.g., /app/user/login.html), aligning with LoginUrlAuthenticationEntryPoint behavior.
- Build and test deprecation/compilation cleanups
  - Gradle: Replace deprecated Groovy space-assignment with equals assignment for testLogging.exceptionFormat (compatible with Gradle 9, required for Gradle 10).
  - Tests: Suppress “removal” warning (in addition to “deprecation”) in UserEmailServiceTest where an intentionally deprecated 4-parameter initiateAdminPasswordReset method is exercised.

### Breaking Changes
- None. The HTMX-aware entry point is opt-out (overridable) and delegates non-HTMX requests to the existing behavior. WebSecurityConfig now always sets an AuthenticationEntryPoint, but the bean is compatible and designed to preserve existing redirect behavior for standard browser flows.

### Refactoring
- Security configuration streamlined
  - Exception handling is now configured once in securityFilterChain using the injected AuthenticationEntryPoint rather than conditionally in the OAuth2 setup path, reducing duplication and potential inconsistency.

### Documentation
- Added HTMX Support documentation
  - README: New “HTMX Support” section explaining the 401 + HX-Redirect behavior, JSON payload, and how to override via a custom AuthenticationEntryPoint bean. Updated features list and table of contents accordingly.
  - CHANGELOG.md: Added [Unreleased] entry describing the new HTMX-aware AuthenticationEntryPoint and configuration/override notes.
  - CLAUDE.md: Listed HtmxAwareAuthenticationEntryPoint under Security and documented AuthenticationEntryPoint as an extension point.
- Install instructions updated to 4.3.2
  - README dependency coordinates changed from 4.3.1 to 4.3.2 (Maven and Gradle snippets).

### Testing
- Comprehensive tests for the new HTMX entry point
  - HtmxAwareAuthenticationEntryPointTest:
    - Verifies 401 status, content type with UTF-8, HX-Redirect header, JSON body content, case-insensitive HX-Request handling, response-committed shortcut, and correct delegation for non-HTMX requests.
  - Servlet context path handling tests:
    - Ensure HX-Redirect and JSON loginUrl include the servlet context path when non-empty and are unchanged when empty.
  - HtmxAwareAuthenticationEntryPointConfigurationTest:
    - Validates auto-registration for OAuth2 enabled/disabled paths, and that a user-defined AuthenticationEntryPoint prevents library bean registration (confirming @ConditionalOnMissingBean behavior).

### Other Changes
- Dependency updates
  - Spring Boot Gradle plugin: 4.0.3 → 4.0.4.
  - Testcontainers (core/junit-jupiter/mariadb/postgresql): 2.0.3 → 2.0.4.
  - Gradle wrapper: 9.4.0 → 9.4.1.
- Version bump for development
  - gradle.properties set to 4.3.2-SNAPSHOT.

## [4.3.1] - 2026-03-22
### Features
- No new user-facing features in this release.

### Fixes
- WebAuthn (MariaDB row-size limit): Prevent silent table creation failures when using ddl-auto: update/create
  - What happened: Hibernate previously mapped attestationObject and attestationClientDataJson to VARBINARY(65535). Two such large inline columns can exceed MariaDB/InnoDB’s 65,535-byte row-size limit, causing user_credentials table creation to fail silently and leading to 500s on /user/auth-methods or /user/webauthn/credentials.
  - Implementation details:
    - In WebAuthnCredential:
      - publicKey, attestationObject, attestationClientDataJson are now annotated with @Column(length = Length.LONG32).
      - This forces Hibernate to use LONGBLOB on MariaDB/MySQL (stored off-page, avoiding row-size limits) and bytea on PostgreSQL.
      - Explicitly avoids using @Lob to prevent PostgreSQL OID mapping per Hibernate docs.
      - Added Javadoc to these fields explaining the rationale to prevent regressions.
    - Additional polish: import ordering standardized.
  - Migration:
    - If user_credentials was never created on MariaDB/MySQL, it will be created successfully on next startup with ddl-auto: update.
    - If the table exists with VARBINARY columns (e.g., created on a non-MariaDB DB), convert to LONGBLOB:
      - ALTER TABLE user_credentials
          MODIFY COLUMN public_key LONGBLOB NOT NULL,
          MODIFY COLUMN attestation_object LONGBLOB,
          MODIFY COLUMN attestation_client_data_json LONGBLOB;
    - With ddl-auto: update on MariaDB/MySQL, Hibernate will handle this automatically. No change required on PostgreSQL (remains bytea).

- OAuth2/OIDC attributes: Populate DSUserDetails.getAttributes() correctly and harden against mutation
  - What happened: DSUserDetails implemented OAuth2User/OidcUser but getAttributes() returned empty for OAuth2 and null for OIDC, breaking standard patterns like getAttribute("email").
  - Implementation details:
    - DSUserDetails constructors now initialize attributes properly:
      - New 3-arg constructor accepts provider attributes and defensively copies them.
      - OIDC constructor now falls back to ID token claims, then User entity fields if provider attributes are missing.
      - Added a buildFallbackAttributes(User) helper that maps User fields to standard claims (email, given_name, family_name, name) so attributes are never null.
    - LoginHelperService:
      - Added overloads: userLoginHelper(User, Map) and userLoginHelper(User, OidcUserInfo, OidcIdToken, Map) to propagate provider attributes into DSUserDetails.
      - Original overloads retained for local/password login compatibility.
    - DSOAuth2UserService and DSOidcUserService now pass through provider attributes to LoginHelperService.
    - Security hardening: DSUserDetails.getAttributes() now returns Collections.unmodifiableMap to prevent callers from mutating internal state.
    - Name claim building now ignores missing parts to avoid values like "Test null" or "null User".
  - Result: getAttribute("email") and other attribute access now work reliably for OAuth2/OIDC users, with immutable attribute maps.

- Dependencies: Remove redundant webauthn4j-core direct dependency
  - Spring Security’s spring-security-webauthn already brings webauthn4j-core transitively, and this project has no direct com.webauthn4j.* imports.
  - Reduces transitive footprint for consuming applications and avoids unnecessarily forcing an implementation dependency.

### Breaking Changes
- None expected for typical usage.
- Subtle behavior change: DSUserDetails.getAttributes() is now unmodifiable. If your application previously mutated the returned Map (not recommended), update your code to work with an immutable view.
- Schema note: On MariaDB/MySQL, byte[] columns for WebAuthn credentials now use LONGBLOB. With ddl-auto: update, Hibernate will migrate automatically. If you manually manage schema, see the Migration section under Fixes for the ALTER TABLE commands.

### Refactoring
- Minor code hygiene:
  - Import ordering standardized (alphabetical: jakarta < java < lombok < org).
  - Javadoc added to WebAuthnCredential’s byte[] fields explaining use of Length.LONG32.

### Documentation
- README install snippets updated to reference version 4.3.1.
- MIGRATION.md expanded with clear guidance for WebAuthn schema issues on MariaDB/MySQL, including SQL to convert existing VARBINARY columns to LONGBLOB and notes about PostgreSQL behavior.

### Testing
- Database schema validation via Testcontainers (MariaDB and PostgreSQL):
  - Verifies all expected tables are created with ddl-auto: create on real containers.
  - Ensures WebAuthn byte[] columns are mapped to BLOB-compatible types (longblob on MariaDB, bytea on PostgreSQL), not inline VARBINARY.
  - Added testcontainers-junit-jupiter and testcontainers-postgresql dependencies.
- Column mapping unit test ensures WebAuthnCredential byte[] fields use Length.LONG32.
- DSUserDetails test suite substantially expanded:
  - Covers OAuth2, OIDC, and local paths; fallback behavior; getAttribute("email"); defensive copying; unmodifiable attributes; and name claim building with partial names.
- Test polish:
  - Typed ArgumentMatchers to eliminate raw types in OAuth2/OIDC service tests.
  - LoginHelperService tests updated to use typed collections and doReturn stubbing to remove unchecked warnings.

### Other Changes
- Build/versioning:
  - gradle.properties bumped to 4.3.1-SNAPSHOT.
  - Lombok upgraded from 1.18.42 to 1.18.44.
- Repo hygiene:
  - .gitignore: added docs/superpowers/ to ignore tool-generated artifacts.

## [4.3.0] - 2026-03-12
### Features
- RegistrationGuard SPI to gate all registration paths
  - Introduces a single pre-registration hook invoked before account creation across:
    - Form registration
    - Passwordless registration
    - OAuth2 social login auto-registration
    - OIDC (e.g., Keycloak) auto-registration
  - Core types:
    - RegistrationGuard (functional interface): evaluate(RegistrationContext) -> RegistrationDecision
    - RegistrationContext (record): email (nullable), source (FORM/PASSWORDLESS/OAUTH2/OIDC, non-null), providerName (nullable)
    - RegistrationDecision (record): allowed + reason, with factories allow() and deny(String)
    - RegistrationSource enum
    - DefaultRegistrationGuard (permit-all fallback)
  - Auto-configuration with bean-presence activation (@ConditionalOnMissingBean). If no custom guard is defined, a default permit-all guard is registered; startup logs at INFO: “No custom RegistrationGuard bean found — using DefaultRegistrationGuard (permit-all)”.
  - Framework integration points:
    - UserAPI: Guard is evaluated before form/passwordless registration. Denials return HTTP 403 with JSON error code 6 and the guard’s reason; denials logged at INFO.
    - DSOAuth2UserService and DSOidcUserService: Guard is evaluated before creating a new user via OAuth2/OIDC. Denials throw OAuth2AuthenticationException with error code "registration_denied" and the denial reason in the OAuth2Error description; denials logged at INFO.
  - Documentation: New REGISTRATION-GUARD.md with overview, usage examples, denial behavior (including code 6), constraints, and troubleshooting.

### Fixes
- OIDC parity and robustness with OAuth2
  - Email normalization:
    - Trim + toLowerCase(Locale.ROOT) applied to both extraction and lookup in OIDC flow to avoid case/whitespace issues.
  - Transactional boundaries:
    - DSOidcUserService now annotated @Transactional at class level to ensure DB operations are atomic (e.g., user save + role assignment).
  - Registration auditing:
    - Publish “OIDC Registration Success” AuditEvent after user save; same change mirrored for OAuth2 (“OAuth2 Registration Success”) to avoid audit records on failed saves.
  - Post-login updates and immutable tokens:
    - DSOidcUserService now uses LoginHelperService.userLoginHelper(User, OidcUserInfo, OidcIdToken) to:
      - Update lastActivityDate, process unlock checks, compute authorities.
      - Return a DSUserDetails with OIDC tokens set via constructor (preserving immutability; no setters).
  - Error detail for UI handlers:
    - On guard denial, both OAuth2 and OIDC now include the denial reason in OAuth2Error’s description, enabling AuthenticationFailureHandlers to retrieve it via getError().getDescription().
  - Consistency and cleanup:
    - Extracted USER_ROLE_NAME ("ROLE_USER") in services.
    - Fixed stale log text: “OIDC provider”.
- RegistrationGuard SPI polish
  - RegistrationContext enforces non-null source (NPE with message “source must not be null”); email/providerName can be null.
  - RegistrationDecision.deny(String) defaults to “Registration denied.” when null/blank (uses isBlank and a shared constant).
  - RegistrationGuard marked @FunctionalInterface.
  - UserAPI replaces magic number with ERROR_CODE_REGISTRATION_DENIED constant (6).
  - INFO-level denial logs added across form/passwordless/OAuth2/OIDC paths.

### Breaking Changes
- None. The default permit-all guard preserves existing behavior unless a custom RegistrationGuard bean is provided. New denial flows only apply when a custom guard denies registration.

### Refactoring
- Extracted constants:
  - UserAPI: ERROR_CODE_REGISTRATION_DENIED = 6.
  - Services: USER_ROLE_NAME = "ROLE_USER".
- Reordered imports per project guidelines; minor log message corrections.
- Moved audit publish to after save() in both OAuth2 and OIDC registration paths.

### Documentation
- Added REGISTRATION-GUARD.md and linked it from CLAUDE.md.
- README updated to reference version 4.3.0 in dependency snippets.
- REGISTRATION-GUARD.md troubleshooting enhanced:
  - Notes INFO startup log when default guard is active.
  - Documents JSON error code 6 for registration denials.
  - Advises on reading denial reason from OAuth2Error description and customizing failure handlers.

### Testing
- New and updated tests to cover the SPI and OIDC/OAuth2 flows:
  - UserAPIRegistrationGuardTest: form/passwordless denials and success paths (includes code 6 assertions).
  - DSOAuth2UserServiceRegistrationGuardTest and DSOidcUserServiceRegistrationGuardTest: guard denial handling (exception type/code).
  - DefaultRegistrationGuardTest: permit-all baseline.
  - RegistrationDecisionTest: default denial reason when null/blank; allow/deny factories.
  - RegistrationContextTest: null source validation and field handling.
  - DSOidcUserServiceTest:
    - Uses mocked LoginHelperService and ApplicationEventPublisher.
    - Asserts authorities present, audit event published after save, and tokens preserved via new constructor path.

### Other Changes
- Gradle: version bumped to 4.2.3-SNAPSHOT (release plugin).
- Merge commit for RegistrationGuard PR integration.

## [4.2.2] - 2026-03-11
### Features
- Opt-in Multi-Factor Authentication (MFA) via simple user.mfa.* properties
  - New configuration properties (MfaConfigProperties) under user.mfa.*:
    - user.mfa.enabled: toggle MFA on/off (default false)
    - user.mfa.factors: comma-separated list of factors, supported values: PASSWORD, WEBAUTHN
    - user.mfa.passwordEntryPointUri: redirect for missing PASSWORD (default /user/login.html)
    - user.mfa.webauthnEntryPointUri: redirect for missing WEBAUTHN (default /user/webauthn/login.html)
  - Enforcement built on Spring Security 7’s MFA:
    - Conditional bean mfaAuthorizationManagerFactory that augments .authenticated() with AllRequiredFactorsAuthorizationManager
    - Each configured factor is translated to its required FactorGrantedAuthority (PASSWORD_AUTHORITY, WEBAUTHN_AUTHORITY)
  - Startup validation (MfaConfiguration):
    - Fails fast on empty/blank/unknown factors
    - Ensures WEBAUTHN factor is only allowed when user.webauthn.enabled=true
    - Warns if PASSWORD factor is required in passkey-only environments
  - New REST endpoint for UI flow control:
    - GET /user/mfa/status (exposed only when MFA is enabled)
    - Accessible to partially-authenticated users; reports:
      - mfaEnabled, requiredFactors, satisfiedFactors, missingFactors, fullyAuthenticated
    - Backed by immutable DTO MfaStatusResponse
  - Security behavior and UX:
    - WebSecurityConfig.setupMfa() configures DelegatingMissingAuthorityAccessDeniedHandler
    - Missing factor → redirected to configured entry-point URIs (via LoginUrlAuthenticationEntryPoint)
    - /user/mfa/status explicitly added to unprotected URIs (tightened from wildcard to avoid exposing future endpoints)
  - Defaults added to dsspringuserconfig.properties to make enabling MFA straightforward

### Fixes
- Portable and size-correct WebAuthn binary columns
  - Replaced @Lob and hardcoded columnDefinition="BLOB" in WebAuthnCredential with plain byte[] and explicit @Column(length=...)
    - Prevents bypassing Hibernate dialect translation that caused DDL failures on PostgreSQL (no blob type)
    - Verified to generate bytea on PostgreSQL; appropriate binary types on MySQL
  - Corrected column lengths to avoid unintended MEDIUMBLOB on MySQL:
    - attestation_object and attestation_client_data_json set to length=65535 (was 65536, 1 byte over BLOB threshold)
    - public_key set to length=2048 (typical COSE sizes, accommodates larger keys)
  - Result: consistent schema generation across PostgreSQL, MySQL, and H2; no functional regressions reported

### Breaking Changes
- No public API or default behavior changes.
- Migration note for existing databases:
  - Schema types for WebAuthn binary columns may differ from previous DDL (e.g., from explicit BLOB to dialect-native types like bytea on PostgreSQL or varbinary/blob on MySQL).
  - If you manage schema via migrations (Liquibase/Flyway), review and align your migration scripts with the new lengths and types:
    - public_key length 2048
    - attestation_object length 65535
    - attestation_client_data_json length 65535

### Refactoring
- MFA implementation refinements for stability and clarity:
  - MfaStatusResponse switched from Lombok @Data to @Value for immutability
  - MfaAPI now uses method-injected Authentication instead of SecurityContextHolder
  - Single source of truth for factor→authority mapping (MfaConfiguration.mapFactorToAuthority is public and reused)
  - WebSecurityConfig.setupMfa() simplified with immutable Map.of(...) for factor-to-URI routing
  - Removed redundant default AccessDeniedHandler config and unused imports
  - Normalized requiredFactors casing to uppercase; eliminated redundant toUpperCase calls
  - Clarified JavaDoc and comments; dropped redundant @PropertySource (already covered elsewhere)

### Documentation
- README version updates:
  - 4.2.0 → 4.2.1
  - Then 4.2.1 → 4.2.2 to reflect latest release instructions

### Testing
- Comprehensive tests for the new MFA feature:
  - MfaConfigurationTest covering property binding, factor resolution, and validation paths
  - MfaFeatureEnabledIntegrationTest and MfaFeatureDisabledIntegrationTest verifying endpoint exposure, partial auth access, and status payload shape
  - Enforcement test confirming DelegatingMissingAuthorityAccessDeniedHandler redirects to password entry-point when PASSWORD factor is missing
  - MfaMultiFactorIntegrationTest exercising PASSWORD+WEBAUTHN scenarios end-to-end (setupMfa, factor resolution, MFA status)
  - Positive-path cases confirming fullyAuthenticated=true when all required FactorGrantedAuthority entries are present

### Other Changes
- Dependency updates
  - thymeleaf-layout-dialect: 3.4.0 → 4.0.0 (compileOnly in this project)
  - webauthn4j-core: 0.31.0.RELEASE → 0.31.1.RELEASE
  - Gradle Wrapper: 9.3.1 → 9.4.0
- Build/versioning
  - gradle.properties bumped to 4.2.2-SNAPSHOT
- Merges of Dependabot PRs for the above updates

Notes for adopters:
- Enabling MFA is opt-in. Minimal config example:
  - user.mfa.enabled=true
  - user.mfa.factors=PASSWORD,WEBAUTHN
  - Optionally override the entry-point URIs to match your UI
- If including WEBAUTHN as a factor, ensure user.webauthn.enabled=true and the WebAuthn flow is configured.

## [4.2.1] - 2026-02-27
### Features
- Passwordless passkey-only accounts
  - New user flows to go fully passwordless when WebAuthn is enabled:
    - GET /user/auth-methods: Returns which auth methods a user has configured and server capabilities. Response fields:
      - hasPassword, hasPasskeys, passkeysCount (now long), webAuthnEnabled, provider
    - POST /user/registration/passwordless: Register a new account without a password (passkey-only). Publishes the same registration events and supports auto-login/redirects if the account is enabled.
      - Note: If your app uses user.security.defaultAction=deny, add /user/registration/passwordless to user.security.unprotectedURIs
      - Guarded to return an error if WebAuthn is not available
    - POST /user/setPassword: Allows a previously passwordless user to set their first password
      - Validates password policy and confirmPassword; rejects if user already has a password
    - DELETE /user/webauthn/password: Removes a user’s password (makes the account passkey-only)
      - Only allowed if the user has at least one registered passkey
      - Publishes an AuditEvent and invalidates all user sessions for security
  - Service and repository enhancements:
    - UserService: hasPassword, removeUserPassword (clears history, invalidates sessions), setInitialPassword (saves history), registerPasswordlessAccount
    - PasswordHistoryRepository: deleteByUser(User) to clear history on password removal
    - WebAuthnCredentialManagementService: used to calculate passkey counts in auth-methods
  - API-level improvements:
    - UserAPI now uses ObjectProvider<WebAuthnCredentialManagementService> to work even when WebAuthn is disabled
    - WebAuthnManagementAPI adds DELETE /user/webauthn/password with audit logging
- Dev Login for local development
  - A built-in controller to quickly “login as” any enabled user locally, so consuming apps don’t need custom dev-login controllers
    - Endpoints (require both the local profile and user.dev.auto-login-enabled=true):
      - GET /dev/login-as/{email}: Passwordless login-as that returns a 302 redirect to the configured URL (user.dev.login-redirect-url, defaults to /)
      - GET /dev/users: Lists enabled user emails to help pick an account
    - Security hardening:
      - Endpoints are only exposed when the local profile is active and the property flag is true
      - WebSecurityConfig automatically adds /dev/** to unprotected and CSRF-ignored URIs only under those conditions
      - Startup emits a prominent WARN banner when active
    - Configuration properties:
      - user.dev.auto-login-enabled (default false)
      - user.dev.login-redirect-url (default /)

### Fixes
- Authentication event publishing for passwordless dev login
  - authWithoutPassword() now publishes InteractiveAuthenticationSuccessEvent after storing the security context, ensuring:
    - Session profile listeners run
    - Brute-force counters get reset
  - Tests added to assert the event is published on success and not published on failure paths
- Passwordless registration and security hardening
  - POST /user/registration/passwordless now returns a clear error when WebAuthn is unavailable
  - Password removal now invalidates all active sessions via SessionInvalidationService, in addition to deleting password history
- Standard registration correctness
  - UserService.registerNewUserAccount now rejects null passwords and enforces password equality checks; use registerPasswordlessAccount for no-password registrations
- API robustness and cleanup
  - Removed unreachable code in registerNewUserAccount
  - Clarified docs about adding /user/registration/passwordless to unprotectedURIs when defaultAction is deny
  - Dev login controller refinements:
    - Returns 302 redirect without using HttpServletResponse directly
    - Lists enabled users using a repository method (filters in DB)
  - WebSecurityConfig only exposes /dev/** when both the property is enabled and the local profile is active (matches the controller’s own guards)

### Breaking Changes
- API DTOs and responses
  - PasswordlessRegistrationDto: removed the role field (clients sending it must remove it)
  - AuthMethodsResponse:
    - passkeysCount type changed from int to long
    - Added webAuthnEnabled flag
- Service behavior
  - UserService.registerNewUserAccount now requires a non-null password; registering without a password must go through POST /user/registration/passwordless
- Security configuration nuance
  - /dev/** is now added to unprotected and CSRF-ignored URIs only when user.dev.auto-login-enabled=true and the local profile is active. If you previously relied on the property alone (not recommended), you must also enable the local profile.

### Refactoring
- Configuration properties registration
  - Migrated @ConfigurationProperties beans to be registered via @EnableConfigurationProperties:
    - New DevLoginConfiguration (profile local + property-gated)
    - New WebAuthnConfiguration (always active; loads defaults from classpath:config/dsspringuserconfig.properties)
  - DevLoginConfigProperties and WebAuthnConfigProperties no longer use @Component/@PropertySource, aligning with Spring Boot conventions
- WebAuthn setup cleanups
  - Extracted the WebAuthn ObjectPostProcessor into a helper method in WebSecurityConfig for readability and consistency
- WebSecurityConfig readability
  - Minor renames and extracted lists (e.g., baseDisableCSRFURIs) to simplify CSRF ignore handling

### Documentation
- Expanded docs for dev login and passwordless flows
  - README: new Dev Login section; added to “Developer-Friendly” features list
  - CONFIG.md: Dev Login settings reference, endpoint table, and usage notes
  - CLAUDE.md: Added dev/ package in structure and user.dev.* properties; documented demo app testing workflow (publishLocal, profiles, Playwright tests)
- Clarified that apps using defaultAction=deny must add /user/registration/passwordless to user.security.unprotectedURIs

### Testing
- Extensive new test coverage
  - Dev login:
    - Unit tests (DevLoginControllerTest) cover success, 404, 403, and redirect behavior
    - Integration tests:
      - DevLoginIntegrationTest validates endpoint availability and redirects under local+enabled
      - DevLoginDisabledTest ensures endpoints are not available when disabled and verifies security behavior
  - Passwordless features:
    - WebAuthnManagementAPITest validates new password removal endpoint
    - UserServiceTest:
      - Verifies session invalidation on password removal
      - Verifies password history is saved on setInitialPassword
      - Verifies InteractiveAuthenticationSuccessEvent is published on authWithoutPassword
- General cleanup of obsolete test code and stronger assertions

### Other Changes
- Dependency updates
  - Spring Boot: 4.0.2 → 4.0.3 (patch update)
  - com.webauthn4j:webauthn4j-core: 0.30.2.RELEASE → 0.31.0.RELEASE (minor)
- Version
  - Bumped to 4.2.1-SNAPSHOT

Notes for adopters
- To enable passwordless account flows, ensure user.webauthn.enabled=true and configure relying party properties. Add /user/registration/passwordless to unprotectedURIs if your default action is deny.
- If you expose the dev login feature, do so only under the local profile and keep user.dev.auto-login-enabled=false in all non-local configurations. A WARN banner is logged when enabled.
- If you parse AuthMethodsResponse, update clients for the new long passkeysCount and webAuthnEnabled field, and remove role from PasswordlessRegistrationDto payloads.

## [4.2.0] - 2026-02-21
### Features
- WebAuthn / Passkey support (opt-in, disabled by default)
  - Passwordless authentication via platform authenticators (Touch ID, Face ID, Windows Hello) and roaming security keys (YubiKey)
  - Synced passkey support (iCloud Keychain, Google Password Manager, etc.)
  - Passkey management REST API under `/user/webauthn/*` (auth required):
    - GET `/user/webauthn/credentials` — List user's registered passkeys
    - GET `/user/webauthn/has-credentials` — Check if user has any passkeys
    - PUT `/user/webauthn/credentials/{id}/label` — Rename a passkey (max 64 chars)
    - DELETE `/user/webauthn/credentials/{id}` — Delete a passkey (with last-credential protection)
  - `WebAuthnAuthenticationToken` — Custom authentication token that distinguishes passkey sessions from password-based sessions, enabling downstream code to check how a user authenticated
  - Automatic cleanup of passkey data when a user account is deleted via `WebAuthnPreDeleteEventListener` (listens for `UserPreDeleteEvent`)
  - Configuration properties under `user.webauthn.*` (enabled, rpId, rpName, allowedOrigins)
  - Database schema additions: `user_entities` and `user_credentials` tables with `ON DELETE CASCADE` for referential integrity

### Fixes
- Safety and input handling
  - Safe-parse `AuthenticatorTransport` enum values to prevent `IllegalArgumentException` on unknown transport types
  - Default passkey label to "Passkey" when no label is provided instead of leaving it blank
  - Trim passkey labels before enforcing the 64-character length limit
  - Fixed TOCTOU race condition in last-credential protection by recounting credentials inside the `@Transactional` boundary
- Data integrity
  - Added `ON DELETE CASCADE` to WebAuthn foreign keys so credential data is cleaned up at the database level when a user is deleted
  - Added `WebAuthnPreDeleteEventListener` to clean up WebAuthn user entities and credentials via JPA before user deletion, complementing the cascade
- API quality
  - `transports` field in credential responses is now `List<String>` instead of a single comma-delimited string
  - Added `@NotBlank` validation on path variable parameters in management API endpoints
  - `WebAuthnManagementAPIAdvice` is now `@ConditionalOnProperty(name = "user.webauthn.enabled")` so it is not loaded when WebAuthn is disabled
- Design improvements
  - `WebAuthnException` now extends `RuntimeException` (was checked `Exception`), simplifying error handling throughout the WebAuthn stack
  - User handle generation uses `SecureRandom` bytes instead of deterministic user ID mapping, improving privacy
  - Credential operations use `@Transactional(propagation = MANDATORY)` to enforce that callers provide a transaction context

### Breaking Changes
- None. WebAuthn is a new opt-in feature disabled by default. Existing APIs and behavior are unchanged.

### Documentation
- Added WebAuthn/Passkey sections to README (setup, features, API endpoints) and CONFIG (settings, examples, important notes)
- Updated CHANGELOG with 4.2.0 entry

### Testing
- New test suites for all WebAuthn components:
  - `WebAuthnManagementAPITest` — REST endpoint behavior, validation, error handling
  - `WebAuthnCredentialManagementServiceTest` — Service-layer logic, TOCTOU protection, transports parsing
  - `WebAuthnAuthenticationSuccessHandlerTest` — Authentication token creation, user resolution
  - `WebAuthnUserEntityBridgeTest` — User entity bridge and handle generation
  - `WebAuthnPreDeleteEventListenerTest` — Cleanup on user deletion

### Other Changes
- Version bumped to 4.2.0-SNAPSHOT in gradle.properties
- Test output noise reduced with context-aware verbosity for expected WebAuthn exceptions

## [4.1.0] - 2026-02-02
### Features
- GDPR compliance (opt‑in, disabled by default)
  - New REST API under /user/gdpr/* (auth required; 404 when disabled):
    - GET /user/gdpr/export – Full JSON export of user data (account, audit history, consents, token metadata, and custom data via contributors)
    - POST /user/gdpr/delete – Orchestrated account deletion (hard delete)
    - POST /user/gdpr/consent – Record consent grant/withdrawal (built‑in types + custom)
    - GET /user/gdpr/consent/status – Current consent state
  - Services and types:
    - GdprExportService – Aggregates export data (Article 15), includes audit events and consent history
    - GdprDeletionService – Executes deletion workflow (Article 17) and publishes lifecycle events
    - ConsentAuditService – Tracks consent changes via audit logging
    - GdprDataContributor – Extension point for apps to contribute domain data to exports and to clean up during deletion
    - DTOs and enums: GdprExportDTO, ConsentRecord, ConsentType, ConsentExtraData, ConsentRequestDto (validated)
  - Audit log query infrastructure:
    - AuditLogQueryService + FileAuditLogQueryService – Streamed, filterable file‑based audit reader for GDPR export
    - Supports filtering by user, timestamp, and action; handles pipe‑delimited format, unescaped pipes, zone‑less timestamps
  - Application events for GDPR lifecycle:
    - UserDataExportedEvent, UserDeletedEvent (post‑transaction), ConsentChangedEvent; plus existing UserPreDeleteEvent usage
  - Configuration (defaults in dsspringuserconfig.properties):
    - user.gdpr.enabled=false, user.gdpr.exportBeforeDeletion=true, user.gdpr.consentTracking=true
    - user.audit.maxQueryResults=10000 (cap for file‑based audit queries)
  - Deletion flow hardens security and consistency:
    - Invalidates all sessions across all devices before deletion
    - Publishes pre/post deletion events, deletes framework artifacts (tokens, password history), logs out current session
  - ObjectMapper is injected (respects app Jackson config) for stable JSON handling across services

### Fixes
- Security and data integrity
  - Replaced manual string JSON handling with Jackson serialization/deserialization to remove injection risks
  - Removed PII (emails) from GDPR logs; log user IDs; sanitized custom consent type names in logs (avoid leaking identifiers)
  - Added strict input validation for custom consent types in ConsentRequestDto:
    - @Size(max = 100), @Pattern allowing only alphanumeric, underscore, hyphen; regex updated to require non‑empty value
  - Invalidate all user sessions (not just current) on GDPR deletion via SessionInvalidationService
  - Preserve user identity in GDPR deletion audit event; pass user object during audit logging
  - Use getSession(false) for GDPR audit logging to avoid creating sessions during logging
- Performance and stability
  - FileAuditLogQueryService now streams file lines (Files.lines) to avoid unbounded memory usage
  - Added configurable query cap user.audit.maxQueryResults (default 10000) and enforced it in stream processing
  - Defensive parsing for unescaped pipes in audit lines; tolerant timestamp parsing:
    - Fallback from ZonedDateTime to LocalDateTime (system default zone) for zone‑less dates
- Correctness
  - When a consent is re‑granted, withdrawnAt is cleared to reflect active consent
  - Javadoc and docs fixes (see Documentation)

### Breaking Changes
- None. GDPR features are disabled by default and are only exposed when explicitly enabled. Existing APIs and behavior remain unchanged.

### Refactoring
- Code quality improvements:
  - Centralized JSON handling via Spring‑configured ObjectMapper in GdprExportService and ConsentAuditService
  - Shared client IP resolution via UserUtils.getClientIP()

### Documentation
- Comprehensive GDPR documentation added to README and CONFIG:
  - Enabling features, configuration examples, endpoint usage, consent management, export/deletion flows, events
  - Extending exports via GdprDataContributor with transaction safety guidance (perform external cleanup after commit using UserDeletedEvent)
  - Rate limiting recommendations for export/delete endpoints
- README improvements:
  - “GDPR Compliance” added to Features
  - Updated dependency coordinates to 4.1.0 in Maven/Gradle snippets for Spring Boot 4.0
  - New anchors: Spring Boot 4.0 Key Changes; Admin Password Reset; table formatting consistency
- Javadoc fix:
  - Corrected ConsentType CUSTOM reference to ConsentRecord#customType

### Testing
- New unit test suites:
  - GdprAPI – Auth flows, GDPR toggle behavior, consent validation, export and deletion endpoints
  - FileAuditLogQueryService – Streaming, filtering, timestamp parsing, cap enforcement
  - ConsentChangedEvent, UserDeletedEvent – Event publication/fields
  - ConsentAuditService – Parsing and aggregation logic
  - GdprDeletionService – Deletion orchestration and edge cases
  - GdprExportService – Export composition, consent re‑grant behavior
- Test dependency update:
  - org.assertj:assertj-core bumped 3.27.6 → 3.27.7

### Other Changes
- Build and tooling
  - Gradle Wrapper updated: 9.1.0 → 9.3.0 → 9.3.1
  - Spring Boot Gradle plugin updated: 4.0.1 → 4.0.2
  - Version bumps:
    - gradle.properties: 4.0.3 → 4.0.4-SNAPSHOT, then 4.1.0-SNAPSHOT
- Repository housekeeping
  - Added context7.json verification file (service verification; no runtime impact)

## [4.0.3] - 2026-01-26
### Features
- Internationalization resilience and defaults
  - User-facing messages now provide sensible default text when a translation is missing. All MessageSource.getMessage(...) calls in UserAPI were updated to use the overload with a default message, e.g., "Password updated successfully", "Invalid old password", "Passwords do not match", etc., ensuring users never see an empty message due to missing bundle entries.
  - GlobalMessageControllerAdvice now falls back to the messageKey itself if no translation is found when resolving messages for views, preventing errors and guaranteeing some feedback is shown.

### Fixes
- Password update and profile update reliability (detached entity bug)
  - In UserAPI.updatePassword and UserAPI.updateUserAccount, the user is re-fetched from the database via userService.findUserByEmail(...) instead of relying on the DSUserDetails’ user instance, which could be detached from the JPA session. This prevents persistence issues when saving changes.
  - If the user cannot be re-fetched (e.g., missing from DB), the API now logs the issue and returns HTTP 400 with a localized "User not found" message.
- More robust token handling and consistent message keys
  - TokenValidationResult message keys are now generated using TokenValidationResult.getValue() rather than name()/toString(). This standardizes keys to camelCase (e.g., invalidToken, expired) and aligns all code paths.
  - Reset password flow now:
    - Builds error messages using the standardized auth.message.<value> form with default fallbacks (e.g., "Invalid or expired token", "Invalid token").
    - Returns clear, localized success and error messages with appropriate HTTP 400 statuses for validation failures (password mismatch, invalid token, invalid old password).
- Improved user-facing feedback across APIs
  - Success responses for profile updates, password updates, and password resets use localized messages with safe defaults to avoid exposing raw keys.
  - Error responses consistently return HTTP 400 for validation issues with localized messaging and defaults.

### Breaking Changes
- Message key values in redirects have changed to camelCase
  - Redirects that include messageKey query parameters (e.g., in UserActionController) now use camelCase values derived from TokenValidationResult.getValue(), such as:
    - auth.message.invalidToken (was sometimes auth.message.invalid_token or auth.message.INVALID_TOKEN)
    - auth.message.expired (was auth.message.EXPIRED)
  - If front-end code or integrations depend on the exact messageKey values, update them to the new camelCase forms.

### Refactoring
- Internal consistency updates around message resolution:
  - Centralized use of MessageSource.getMessage with default messages and consistent message key construction.

### Documentation
- No documentation changes in this set.

### Testing
- UserActionControllerTest updated to expect the new camelCase message keys in redirects and model attributes:
  - invalidToken instead of invalid_token/INVALID_TOKEN
  - expired instead of EXPIRED
- UserAPIUnitTest updates:
  - Mocks updated to use the 4-argument getMessage(...) signature with a default message parameter.
  - Tests now mock userService.findUserByEmail(...) to reflect the new re-fetch pattern in updatePassword and updateUserAccount.
  - Assertions aligned to the new success/error message paths.

### Other Changes
- Build/Version
  - Bumped project version to 4.0.3-SNAPSHOT in gradle.properties.

## [4.0.2] - 2026-01-25
### Features
- Admin-initiated password reset with optional session invalidation
  - Added SessionInvalidationService to expire all active sessions for a user using Spring Security’s SessionRegistry, with a documented race-condition caveat (sessions created during the sweep may survive).
  - Extended UserEmailService with new admin reset entry points:
    - initiateAdminPasswordReset(User user, String appUrl, boolean invalidateSessions)
    - initiateAdminPasswordReset(User user) – uses configured user.admin.appUrl, defaults to invalidating sessions.
  - End-to-end flow:
    - Generates a cryptographically secure, URL-safe Base64 token (256-bit entropy) for reset links.
    - Sends password reset email with validated app URL and reset link path (/user/changePassword?token=).
    - Optionally invalidates all user sessions.
    - Publishes an audit event with action adminInitiatedPasswordReset, correlation ID, admin identity, and session counts.
  - Security hardening baked into the feature:
    - @PreAuthorize now uses hasRole('ADMIN') (Spring auto-prefixes ROLE_) on admin APIs.
    - Admin identity is derived from the SecurityContext (prevents log injection and spoofing).
    - URL validation rejects dangerous schemes (javascript:, data:) for appUrl.
    - Operation order improved to avoid accidental lockout: token creation + email send happen before session invalidation.
  - Configuration support:
    - user.admin.appUrl for default reset link base URL.
    - user.session.invalidation.warn-threshold for performance warnings on principal scans.
  - Extensive tests added covering session invalidation behavior, email content/link generation, authorization metadata, URL validation, audit contents, and token format.

### Fixes
- Security and robustness improvements in the new admin reset capability
  - Reordered initiateAdminPasswordReset steps to prevent a user lockout if token creation/email sending fails.
  - Replaced UUID.randomUUID() tokens with SecureRandom-based 32-byte tokens encoded as URL-safe Base64 (no padding).
  - Switched audit extraData from CSV-like strings to JSON for safe, predictable parsing.
  - Replaced ad-hoc JSON-escaping with Jackson ObjectMapper to safely serialize audit metadata.
  - Truncated session IDs to first 8 characters in debug logs to reduce exposure risk.
- Authorization annotation correctness
  - Changed @PreAuthorize("hasRole('ROLE_ADMIN')") to @PreAuthorize("hasRole('ADMIN')") in all admin APIs to match Spring Security’s ROLE_ auto-prefixing.
- OIDC claim safety
  - DSUserDetails.getClaims() now guards against null OIDC user info, returning an empty map instead of throwing a NullPointerException.

### Breaking Changes
- Audit event extraData format changed from ad-hoc CSV to JSON
  - If any downstream systems parse AuditEvent.extraData, update them to expect JSON (e.g., {"adminIdentifier":"...","sessionsInvalidated":3,"correlationId":"..."}).
- Token and correlation ID formats
  - Password reset and verification tokens are now URL-safe Base64 (43 chars for 32 bytes) instead of UUIDs.
  - The correlationId used in audit extraData was also moved to URL-safe Base64 in later changes. Update any format assumptions in log-processing pipelines.
- API method deprecations (not removals)
  - Admin reset overloads taking an explicit adminIdentifier are now deprecated; admin identity is derived from the SecurityContext. No functional break, but planned for removal later.

### Refactoring
- UserEmailService
  - Extracted helper methods to align with SRP:
    - URL validation (isValidAppUrl), password-reset email sending (sendPasswordResetEmail), session invalidation handling (handleSessionInvalidation), and audit emission (publishAdminPasswordResetAuditEvent).
  - Centralized JSON serialization for audit metadata via ObjectMapper.
- SessionInvalidationService
  - Added performance logging and warn threshold configuration.
  - Documented inherent SessionRegistry race condition and included safer logging for session IDs.

### Documentation
- Admin password reset documentation
  - README: Added to Features list, detailed usage examples (with/without session invalidation, using configured appUrl), security notes (role requirements, URL validation, operation ordering), and configuration snippet.
  - CONFIG.md: New Admin Settings section documenting user.admin.appUrl and user.session.invalidation.warn-threshold.
- Version and compatibility updates
  - README install snippets updated to 4.0.2; added Java 25 to supported Java badge.
- Developer guidance
  - CLAUDE.md substantially rewritten with architecture overview, package map, entry points, core services, extension points, configuration namespaces, and common commands.
- JavaDoc quality pass
  - Added/standardized class-level JavaDoc across 40+ classes; added lombok.config and Javadoc task options to suppress Lombok-generated constructor warnings; restored consistent @RequiredArgsConstructor usage where appropriate.

### Testing
- New and expanded test coverage
  - SessionInvalidationServiceTest:
    - Validates mixed principal types (User and DSUserDetails), correct counting, performance warnings, and resilience on empty/null inputs.
  - UserEmailServiceTest:
    - Verifies admin-initiated flow (email sending, token creation, session invalidation counts).
    - Ensures URL validation rejects null/empty and javascript: schemes.
    - Confirms @PreAuthorize role expressions are correct (hasRole('ADMIN')).
    - Validates audit extraData JSON content and correlation ID format.
    - Updates for token format: assertions now check URL-safe Base64 43-character tokens.
- Test dependency updates
  - Testcontainers upgraded from 2.0.2 to 2.0.3 (core and MariaDB modules).

### Other Changes
- Dependency and build updates
  - Spring Boot bumped from 4.0.0 to 4.0.1.
  - com.vanniktech.maven.publish upgraded 0.35.0 → 0.36.0.
  - Project version set to 4.0.2-SNAPSHOT post-release.
- CI/CD and workflows
  - Updated Claude Code Review and PR Assistant GitHub Actions:
    - Permissions adjusted (read vs write), token input switched to claude_code_oauth_token, documentation links updated, allowed-tools refined.
- Repository hygiene
  - Removed obsolete planning docs and boilerplate (DEMO_APP_CHANGES_REQUIRED.md, IMPLEMENTATION_PLAN_PASSWORD_FIXES.md, HELP.md).

Notes for integrators:
- If you parse audit logs or rely on token/correlation ID formats, update your parsers to expect JSON extraData and URL-safe Base64 tokens/IDs.
- Ensure the admin role mapping aligns with Spring’s ROLE_ prefixing; the correct expression is hasRole('ADMIN').
- Configure user.admin.appUrl if using the convenience admin reset method without passing an explicit app URL.

## [4.0.1] - 2025-12-15
### Features
- No user-facing features in this set of commits.

### Fixes
- No bug fixes in this set of commits.

### Breaking Changes
- No runtime breaking changes for consumers of the library/app.
- Potential test-only breaking changes due to major version upgrades:
  - Testcontainers upgraded to 2.0.2 and the MariaDB module artifact was renamed from org.testcontainers:mariadb to org.testcontainers:testcontainers-mariadb. If you maintain custom build scripts or rely on specific Testcontainers modules in other projects, update coordinates accordingly. Review upstream migration notes for any API/behavior changes that might affect test code.
  - Rest Assured upgraded to 6.0.0. Tests using Rest Assured may require minor adjustments depending on your usage; consult Rest Assured 6 release notes for API changes.
  - Hibernate Validator upgraded to 9.1.0.Final (test scope). If your tests interact directly with HV internals, verify compatibility with Jakarta Validation 3.1.1 (still in use).

### Refactoring
- No refactoring changes.

### Documentation
- No documentation changes.

### Testing
- Updated major test dependencies to current versions:
  - org.hibernate.validator:hibernate-validator: 8.0.2.Final → 9.1.0.Final (testImplementation)
  - org.testcontainers:testcontainers: 1.21.3 → 2.0.2 (testImplementation)
  - org.testcontainers:mariadb → org.testcontainers:testcontainers-mariadb, version 2.0.2 (artifact rename and version bump; testImplementation)
  - io.rest-assured:rest-assured: 5.5.6 → 6.0.0 (testImplementation)
- Scope of changes is limited to test dependencies (build.gradle only). No production code or runtime dependencies were modified.
- Rationale/impact:
  - Brings test stack up-to-date for improved stability and features in containerized integration tests and HTTP testing.
  - The MariaDB container module’s coordinate change ensures compatibility with Testcontainers 2’s artifact layout.

### Other Changes
- Version bumped to 4.0.1-SNAPSHOT (gradle.properties) to begin the next development cycle.
- Merged PR #238 “Update major test dependencies” into main.

## [4.0.0] - 2025-12-14
### Features
- Spring Boot 4.0 and Spring Security 7 enablement
  - Updated security configuration to align with Spring Security 7:
    - Removed deprecated DefaultWebSecurityExpressionHandler and SecurityExpressionHandler<FilterInvocation> bean.
    - MethodSecurityExpressionHandler is now a static bean with RoleHierarchy parameter injection (recommended Spring Security 7 pattern), ensuring method-level security honors role hierarchy.
- Profile update endpoint simplified
  - Added UserProfileUpdateDto with validation:
    - Fields: firstName and lastName only, both @NotBlank and @Size(max = 50).
  - Updated POST /user/updateUser to accept UserProfileUpdateDto (no longer requires email/password/matchingPassword), allowing users to update their names without password validation friction.

### Fixes
- Corrected test expectations for registration validation
  - Updated unit tests to expect 400 Bad Request (not 500) when required registration fields (email/password) are missing, aligning tests with validation behavior.

### Breaking Changes
- Minimum Java version is now 21
  - Gradle toolchain updated from Java 17 to Java 21 to meet Spring Boot 4 requirements. Consumers must build and run with JDK 21+.
- Spring Security 7 behavior changes
  - All security URL patterns must start with a leading slash (/) in configuration and custom security matchers (e.g., user.security.unprotectedURIs, requestMatchers()).
  - Deprecated methods removed in Security 7 (e.g., antMatchers(), authorizeRequests())—use authorizeHttpRequests() with requestMatchers().
- Security bean changes
  - Removed the webExpressionHandler bean (DefaultWebSecurityExpressionHandler). If downstream applications relied on this bean, they should migrate to the new pattern using RoleHierarchy with method security expressions.
- Test package relocations (affects consumers’ test code on Spring Boot 4)
  - Test annotations moved to new modular packages:
    - @AutoConfigureMockMvc → org.springframework.boot.webmvc.test.autoconfigure
    - @WebMvcTest → org.springframework.boot.webmvc.test.autoconfigure
    - @DataJpaTest / @AutoConfigureDataJpa → org.springframework.boot.data.jpa.test.autoconfigure
    - @AutoConfigureTestDatabase → org.springframework.boot.jdbc.test.autoconfigure
    - @EntityScan → org.springframework.boot.persistence.autoconfigure

### Refactoring
- Security configuration cleanup for Spring Security 7
  - Removed deprecated imports and beans, and updated MethodSecurityExpressionHandler bean declaration to static with RoleHierarchy injection, reducing bean wiring fragility and aligning with current best practices.

### Documentation
- Added a comprehensive Migration Guide (MIGRATION.md)
  - Covers Java 21 requirement, Spring Security 7 changes (URL patterns, API removals), test infrastructure modularization, Jackson 3 notes, API changes (profile update DTO), troubleshooting, and a compatibility matrix.
- README refresh for Spring Boot 4.0
  - New installation section for Boot 4.0 with Maven/Gradle snippets.
  - Version compatibility table (Spring Boot, framework version, Java, Spring Security).
  - Key changes section (Java 21, Security 7, Jackson 3, modular test infrastructure).
  - Required test dependencies listed for Boot 4.
  - Quick Start prerequisites updated, and links to Migration Guide added.

### Testing
- Test infrastructure updated for Spring Boot 4
  - Switched imports to new modular test annotation packages.
  - Added Spring Boot 4 modular test starters:
    - spring-boot-starter-data-jpa-test
    - spring-boot-webmvc-test
    - spring-boot-jdbc-test
- Expanded unit test coverage for profile updates
  - Updated UserAPIUnitTest to use UserProfileUpdateDto.
  - Added validation tests for blank/null fields and length constraints; verified acceptance at max valid length.
  - Added org.hibernate.validator:hibernate-validator to test scope to exercise bean validation.
  - Adjusted CSRF test expectations and commentary to reflect standalone MockMvc limitations (actual CSRF should be covered by integration tests).
- Test dependency bump
  - GreenMail test dependency updated to 2.1.8 for SMTP testing.

### Other Changes
- Dependency and build updates
  - Spring Boot upgraded to 4.0.0.
  - org.apache.commons:commons-text bumped from 1.14.0 to 1.15.0.
  - spring-retry pinned to 2.0.12 (compileOnly and test) for compatibility.
  - com.vanniktech.maven.publish plugin upgraded from 0.34.0 to 0.35.0.
  - Clarified that thymeleaf-extras-springsecurity6 is compatible with Spring Security 7; no springsecurity7 artifact exists yet.
  - Project version bumped to 4.0.0-SNAPSHOT.
- CI/Automation
  - GitHub Action for Claude Code Review now uses ANTHROPIC_API_KEY instead of CLAUDE_CODE_OAUTH_TOKEN and has proper write permissions to comment on PRs and issues.

## [3.5.1] - 2025-10-26
### Features
- New password reset endpoint: /user/savePassword
  - Implements the missing step in the password reset flow: validates a reset token and saves a new password.
  - Accepts SavePasswordDto { token, newPassword, confirmPassword } with validation.
  - Enforces full password policy (length, complexity, common password prevention, history, similarity).
  - Returns localized messages and a login redirect path on success.

### Fixes
- Hardened password management and validation
  - Update password now enforced by policy:
    - The /updatePassword endpoint validates the new password against the configured policy (history, similarity, complexity) before saving, preventing weak or reused passwords.
  - Complete password reset flow:
    - Added /user/savePassword endpoint with full validation and token checks.
    - Optimized reset token invalidation:
      - Added PasswordResetTokenRepository.deleteByToken(@Modifying @Query) to delete via a single DELETE statement.
      - UserService.deletePasswordResetToken() now uses the direct delete method and logs the deletion, reducing DB round trips.
    - Clarified password matching:
      - Documented that using String.equals() to compare two user-provided inputs (new vs confirm) is safe; constant-time comparison is needed only when comparing against stored secrets (handled by PasswordEncoder).
  - Reduced risk of race conditions during password history cleanup:
    - Added @Transactional(isolation = SERIALIZABLE) to UserService.cleanUpPasswordHistory to ensure atomic trimming of history entries during concurrent updates.
  - JPA mapping and performance improvements:
    - Adjusted PasswordHistoryEntry/User relationships for LAZY fetching and cascade delete to reduce unnecessary loads and avoid orphaned entries.
  - Internationalized messages:
    - Added message.password.mismatch and message.reset-password.success keys for clearer user feedback.

### Breaking Changes
- None in API surface. However, behavior is intentionally stricter:
  - Password updates that previously succeeded with weak/reused passwords will now be rejected per policy.
  - Applications relying on lax validation may see new 400 responses from /updatePassword and /savePassword until client-side validation and UX are aligned.

### Refactoring
- Repository-level optimization for token deletion:
  - Introduced deleteByToken() JPQL delete in PasswordResetTokenRepository and migrated service logic to use it.
- Minor code comments and documentation improvements in UserAPI for clarity and audit logging.

### Documentation
- README
  - Updated dependency examples from 3.4.1 → 3.5.0 and then to 3.5.1 for both Maven and Gradle snippets.
- DEMO_APP_CHANGES_REQUIRED.md (new)
  - Detailed steps to fix demo app password reset form:
    - Change form action to /user/savePassword.
    - Add name="confirmPassword" to the confirm field to match SavePasswordDto.
  - Notes on reusing the existing registration password strength meter in reset/update flows; reduced estimated effort (1–2 hours).
  - Optional consistency update: rename currentPassword → oldPassword in update-password.js to match backend DTO (non-breaking).
  - Comprehensive testing checklist for reset/update/registration flows.
- IMPLEMENTATION_PLAN_PASSWORD_FIXES.md (new)
  - Full analysis and plan covering:
    - Adding validation to /updatePassword.
    - Implementing /savePassword with DTO, token checks, and policy enforcement.
    - Design decision: history checks apply to existing users; registration passes user=null by design.
    - Transaction isolation choice for history cleanup and concurrent-change considerations.

### Testing
- All existing tests pass (372 tests), confirming no regressions.
- The plan documents recommended additional unit and integration tests for reset/update flows; no new test files were added in the provided diffs.

### Other Changes
- CI/CD and Developer Experience
  - Added GitHub Actions workflows:
    - .github/workflows/claude-code-review.yml: Automated PR code reviews using anthropics/claude-code-action@v1 with limited gh tool permissions and review prompts.
    - .github/workflows/claude.yml: On-demand “@claude” assistant for issues and PRs with permissions to read CI results and repository metadata.
- Release and versioning
  - Bumped project version to 3.5.1-SNAPSHOT in gradle.properties to begin the next development iteration.

Notes for integrators
- Update any client UI that performs password reset:
  - Post to /user/savePassword with fields: token, newPassword, confirmPassword.
  - Expect localized error messages and strict validation failures for policy violations.
- Consider surfacing the same password strength and requirements UX used in registration on reset/update screens to align with backend enforcement.

## [3.5.0] - 2025-10-26
### Features
- Password policy enforcement integrated into registration and password updates
  - New PasswordPolicyService enforces configurable rules:
    - Length limits (min/max), required character classes (uppercase, lowercase, digit, special)
    - Allowed special characters are fully configurable via user.security.password.special-chars
    - Common password prevention using a Passay dictionary built from bundled common_passwords.txt
    - Username/email similarity check using Levenshtein distance with a configurable similarity threshold
    - Password history reuse prevention using stored password hashes and a configurable history-count
  - UserAPI now validates passwords on registration and returns HTTP 400 with aggregated error messages if policy fails
  - Key implementation details:
    - Passay-based validation with a MessageSource-backed PasswordValidator for localized error messages
    - Dictionary initialization uses WordListDictionary and ArrayWordList; optimized sorting via ArraysSort for faster startup
    - Similarity computed with Apache Commons Text LevenshteinDistance; threshold is percentage-based
    - Password history checks query the latest N hashes via PasswordHistoryRepository.findRecentPasswordHashes(Pageable)
    - History is recorded automatically on changeUserPassword and during registration where applicable

- Password history persistence and automatic cleanup
  - New JPA entity PasswordHistoryEntry stores per-user password hashes with timestamps
  - New repository PasswordHistoryRepository offers:
    - findRecentPasswordHashes(user, pageable) for efficient reuse checks
    - findByUserOrderByEntryDateDesc(user) for cleanup
  - UserService now:
    - Saves hashed passwords to history on password changes
    - Cleans up old entries after saves to limit stored history per configured history-count

- Database-level integrity and performance for password history
  - PasswordHistoryEntry now enforces:
    - passwordHash length capped at 255 and not null (safe for bcrypt, etc.)
    - entryDate not null and mapped as entry_date
  - Indexes added:
    - idx_user_id on user_id
    - idx_entry_date on entry_date
  - Improves performance for queries like findByUserOrderByEntryDateDesc and general cleanup operations

- Build and tooling enhancements
  - Gradle wrapper updated to 9.1.0
  - Apache Commons Text upgraded to 1.14.0

### Fixes
- Correct password history cleanup off-by-one error
  - Previously kept only historyCount entries; now keeps historyCount + 1 (current + N previous) to actually prevent reuse of the Nth previous password
  - Implementation: compute maxEntries = historyCount + 1 and delete entries beyond that index

- Robust password policy configuration parsing
  - Fixed escaping for special characters in dsspringuserconfig.properties
  - Removed surrounding quotes from user.security.password.special-chars so all characters (including backslash and quotes) parse correctly

- Faster and more predictable common password dictionary initialization
  - Updated Passay WordLists.createFromReader to use new ArraysSort() for sorting, improving startup performance and consistency

- Stabilized unit tests by properly stubbing PasswordPolicyService in UserAPI tests
  - Prevented NPE by returning Collections.emptyList() from validate()

### Breaking Changes
- New required configuration properties for password policy
  - PasswordPolicyService uses @Value without defaults for multiple properties (e.g., user.security.password.enabled, min-length, max-length, require-* flags, special-chars, prevent-common-passwords, history-count, similarity-threshold).
  - If you use UserAPI (now depends on PasswordPolicyService), you must supply these properties or import a property source that defines them. Otherwise, application startup may fail.
  - Behavior change: registration and password updates are now rejected (HTTP 400) when password policy is not met.

- Database schema changes
  - New table password_history_entry with not-null constraints and indexes
  - If you manage schema outside of Hibernate auto-DDL, you must add this table, columns, and indexes in your migrations before deploying.

Migration guidance:
- Add the new properties to your application configuration (example):
  - user.security.password.enabled=true
  - user.security.password.min-length=8
  - user.security.password.max-length=128
  - user.security.password.require-uppercase=true
  - user.security.password.require-lowercase=true
  - user.security.password.require-digit=true
  - user.security.password.require-special=true
  - user.security.password.special-chars=~`!@#$%^&*()_-+={}[]|\\:;"'<>,.?/
  - user.security.password.prevent-common-passwords=true
  - user.security.password.history-count=3
  - user.security.password.similarity-threshold=80

- Apply DB migration to create password_history_entry with:
  - Columns: id (PK), user_id (FK), password_hash VARCHAR(255) NOT NULL, entry_date TIMESTAMP NOT NULL
  - Indexes: idx_user_id(user_id), idx_entry_date(entry_date)

### Refactoring
- PasswordPolicyService structure and error handling improved
  - Extracted validation into cohesive private methods:
    - buildPassayRules(), createSpecialCharacterRule()
    - checkPasswordHistory(), checkPasswordSimilarity()
    - validateWithPassay()
  - Early returns for failed history/similarity checks to avoid unnecessary work
  - More detailed debug logging and clearer severe-error logging for dictionary load failures
  - Optional used for null-safe error signaling from pre-checks

### Documentation
- Enhanced Spring configuration metadata
  - additional-spring-configuration-metadata.json updated with meaningful descriptions for the new password policy properties, improving IDE assistance and documentation

### Testing
- New and updated test coverage
  - PasswordPolicyServiceIntegrationTest ensures:
    - Properties load correctly from config file
    - Allowed special characters are correctly parsed and enforced
    - Validation behaves as expected in a real Spring context
  - PasswordPolicyServiceTest fixes
    - Corrected similarity test to pass username/email to validate(), ensuring the check is truly exercised
  - UserAPIUnitTest updates
    - Added a mock PasswordPolicyService and default stubbing to prevent NPEs
  - Broader test additions from the password policy feature:
    - New tests for PasswordPolicyService and expanded UserService tests to cover history and policy integration

### Other Changes
- Versioning and editor configuration
  - Project version bumped to 3.5.0-SNAPSHOT
  - Added VS Code Java settings to .vscode/settings.json

- Dependency updates
  - Runtime:
    - com.google.guava:guava 33.4.8-jre → 33.5.0-jre
    - org.apache.commons:commons-text 1.13.1 → 1.14.0
    - org.springframework.boot 3.5.5 → 3.5.6
    - org.projectlombok:lombok 1.18.38 → 1.18.42
  - Test:
    - com.h2database:h2 2.3.232 → 2.4.240
    - com.icegreen:greenmail 2.1.5 → 2.1.7
    - org.assertj:assertj-core 3.27.4 → 3.27.6
  - Build:
    - com.github.ben-manes.versions plugin 0.52.0 → 0.53.0
    - Removed unused dependencyUpdates config and related helper from build.gradle (cleanup)

What this means for you:
- If you consume this library’s UserAPI endpoints, define the new password policy properties and run DB migrations for password history before upgrading.
- Expect stricter password handling during registration and updates, with clear, localized error messages reported to clients when policy checks fail.
- Performance during startup when loading the common password dictionary should improve due to the new ArraysSort usage.

## [3.4.1] - 2025-09-04
### Features
- No new feature functionality introduced in these commits.

### Fixes
- Hardened audit logging to prevent NullPointerException on first-time OAuth registration when the user ID is null (Fixes #210).
  - FileAuditLogWriter:
    - Null-safe extraction of user fields. New subject resolution order for the 4th pipe-delimited field: user ID (if present) → email (if ID is null) → "unknown".
    - Catches and logs IOException and any other Exception to ensure audit failures never impact application flow.
    - Uses log.error for audit system failures.
  - AuditEventListener:
    - Wraps event handling in try/catch to suppress and log unexpected errors from configuration checks or writer failures.
  - Impact:
    - Prevents application crashes during first-time OAuth registration or other scenarios where user.getId() is null.
    - Compatibility note for log consumers: the user identifier field may now contain an email address or the literal "unknown" when no numeric ID is available. If your log processing expects a numeric ID, update parsers accordingly.

### Breaking Changes
- None.

### Refactoring
- None.

### Documentation
- Updated README dependency coordinates to version 3.4.1 for both Maven and Gradle.

### Testing
- Substantial test coverage added around audit logging for null-safety and robustness:
  - AuditEventListenerTest:
    - Ensures events with a user that has a null ID are handled and logged.
    - Verifies exceptions thrown by the writer are suppressed and do not propagate.
    - Verifies exceptions during audit configuration checks are suppressed and the writer is not called.
  - New FileAuditLogWriterTest (403 lines):
    - Null-safety cases: null user, null ID, null ID + null email, normal user with ID.
    - Error handling: IOException on write, uninitialized writer, unexpected exceptions during event access.
    - Setup and configuration: disabled logging, null config object, empty log file path.
    - Writer lifecycle: flush and cleanup behaviors.
- Overall increases resilience and confidence in the audit subsystem through 15+ targeted test cases.

### Other Changes
- Bumped project version to 3.4.1-SNAPSHOT in gradle.properties via Gradle Release Plugin (development iteration; no runtime behavior change).

## [3.4.0] - 2025-09-03
### Features
- Proxy-aware URL and IP detection
  - UserUtils.getAppUrl now builds correct external URLs when behind proxies/load balancers by honoring X-Forwarded-Proto, X-Forwarded-Host, and X-Forwarded-Port; the generated URL always includes a port for backward compatibility
  - UserUtils.getClientIP now checks multiple standard headers in priority order (X-Forwarded-For, X-Real-IP, CF-Connecting-IP, True-Client-IP) with clean fallbacks
- Remember‑me is now opt‑in and explicitly configurable
  - Disabled by default; enable only when you set both properties:
    - user.security.rememberMe.enabled=true
    - user.security.rememberMe.key=<your-static-secret-key>
- Role hierarchy applied to method security
  - Method security expressions now honor the configured hierarchy (e.g., ROLE_ADMIN > ROLE_USER) via a MethodSecurityExpressionHandler wired with the RoleHierarchy
- Stronger password validation for registration
  - New @PasswordMatches class‑level constraint and validator; registration now enforces password and matchingPassword equality, with clear validation errors
- Safer OAuth2/OIDC account creation
  - Email is validated and normalized (lowercased) for OAuth2 and OIDC providers; authentication fails early with a clear, user‑friendly message if the provider didn’t supply an email (e.g., missing scope/permission)
- Audit logging hardening and defaults
  - FileAuditLogWriter concurrency is now protected with synchronized methods
  - Default audit log location changed to ./logs with automatic creation; graceful fallback to system temp directory if not writable
  - Periodic flush scheduling only active when audit logging is enabled and flushOnWrite is false
- Password reset API refinement
  - New PasswordResetRequestDto introduced; endpoint continues to send reset emails but now cleanly models the request as { "email": "..." }

### Fixes
- Security and privacy hardening
  - Removed session IDs from debug logs to prevent sensitive data exposure
  - CustomOAuth2AuthenticationEntryPoint now returns generic user‑friendly messages and logs detailed errors internally
  - Enforced lowercase normalization for emails throughout registration and OAuth2/OIDC paths, preventing duplicate users by case variance
- Robust null/edge‑case handling
  - Fixed potential NPE in UserService.getUserByPasswordResetToken when token or token record is null
  - UserService.registerNewUserAccount now validates password matching before proceeding
- Correct URL generation in emails
  - Registration verification emails now use UserUtils.getAppUrl(request), fixing previously broken links that used only the context path
- JPA entity equality fixes
  - Role and Privilege equals/hashCode now based on id only; bidirectional relationships excluded to avoid recursion/stack overflows and to improve Set behavior in persistence contexts
- Build/packaging correctness for consumers
  - Fixed published artifact name to ds-spring-user-framework
  - Removed surprise transitive runtime dependencies from the library (devtools, database drivers) by moving them to test runtime scope
- Configuration correctness and resilience
  - Fixed CSRF property typo: user.security.disableCSRFdURIs → user.security.disableCSRFURIs
  - Hardened parsing of comma‑delimited URI properties to ignore empty/whitespace entries
- Logging and code quality
  - Replaced string concatenation in logs with parameterized logging throughout
  - Fixed JavaDoc syntax issues in JSONResponse

### Breaking Changes
- Password reset endpoint request body
  - /user/resetPassword now expects PasswordResetRequestDto instead of UserDto
  - Migration: change the request body to { "email": "user@example.com" }
- Configuration property rename
  - user.security.disableCSRFdURIs → user.security.disableCSRFURIs
  - Migration: update your application properties/yaml accordingly
- Remember‑me behavior
  - Previously could be active with an ephemeral key; now disabled by default and only enabled when both user.security.rememberMe.enabled=true and user.security.rememberMe.key are set
- MailService bean construction
  - MailService now uses constructor injection for both JavaMailSender and MailContentBuilder
  - Migration: if you construct MailService manually, pass both dependencies; Spring auto‑config will wire it automatically in typical setups
- OAuth2/OIDC email requirement
  - Authentication now fails if the provider does not return an email address; ensure the email scope/permission is granted

### Refactoring
- WebSecurityConfig
  - Simplified remember‑me configuration; created DaoAuthenticationProvider via constructor; used RoleHierarchyImpl.fromHierarchy; reduced boilerplate and improved readability
- UserUtils
  - Streamlined IP header checks and forward‑aware app URL construction; clarified JavaDoc
- General logging cleanup
  - Consistent use of parameterized logging; removed System.out and noisy concatenation

### Documentation
- Major README overhaul
  - Step‑by‑step Quick Start with prerequisites, dependencies (Thymeleaf, Mail, JPA, Security, Spring Retry), database examples (MariaDB/PostgreSQL/H2), email setup, and complete example configuration
  - Clear explanation of registration modes: auto‑enable vs email verification, with expected behavior and configuration
  - Guidance on customizing views and next steps
- Configuration metadata fixes
  - property names corrected (camelCase), types fixed (Boolean/Integer), missing properties added for better IDE assistance

### Testing
- Substantial test coverage added across critical paths
  - OAuth2/OIDC services
    - DSOAuth2UserServiceTest (≈15 tests): Google/Facebook flows, new vs existing users, provider conflicts, error handling
    - DSOidcUserServiceTest (≈14 tests): Keycloak flows, claims extraction, DSUserDetails integration, conflict scenarios
  - Security utilities and flows
    - UserUtilsTest (≈29 tests): IP extraction header priority and URL building
    - CustomOAuth2AuthenticationEntryPointTest (≈21 tests): exception handling, redirects, failure handler delegation
    - LoginHelperServiceTest (≈15 tests): last activity tracking, automatic unlock, authorities handling, edge cases
    - LogoutSuccessServiceTest (≈17 tests): audit event creation, IP extraction, URL resolution, exception scenarios
    - RolePrivilegeSetupServiceTest (≈15 tests): initialization, reuse of privileges, transactional handling, mixed existing/new entities
  - Mail
    - MailServiceTest (≈24 tests): simple/template sends, async behavior, retry/recovery, edge cases
  - Validation
    - PasswordMatchesValidatorTest: positive/negative cases for password confirmation
- Test infrastructure improvements
  - Added fixture builders for OAuth2/OIDC users (Google, Facebook, Keycloak) for realistic claims and attributes
  - Dependency updates for test stack (AssertJ, ArchUnit, Awaitility, Testcontainers, Rest‑Assured, GreenMail)

### Other Changes
- Dependency updates
  - Spring Boot 3.5.5
  - Test libraries: AssertJ 3.27.4, ArchUnit 1.4.1, Awaitility 4.3.0, Testcontainers 1.21.3, Rest‑Assured 5.5.6, GreenMail 2.1.5
  - MariaDB JDBC driver 3.5.5
- Build improvements
  - Published artifact renamed correctly to ds-spring-user-framework
  - Group/publishing coordinates aligned; dependency management standardized via Spring Boot BOM
  - Added Gradle Versions Plugin configuration to prefer stable releases
- Internal tools
  - Updated changelog generator to use a newer model (gpt‑5)
  
Migration checklist
- Update /user/resetPassword client requests to use PasswordResetRequestDto { "email": "..." }
- Rename user.security.disableCSRFdURIs to user.security.disableCSRFURIs
- If you rely on remember‑me, add:
  - user.security.rememberMe.enabled=true
  - user.security.rememberMe.key=<stable-secret>
- Ensure OAuth2/OIDC providers grant email scope; otherwise login will fail by design
- If constructing MailService manually, pass both JavaMailSender and MailContentBuilder
- Be aware that emails are now normalized to lowercase; verify database uniqueness constraints if case sensitivity was previously assumed

## [3.3.0] - 2025-07-22

## Features

### Comprehensive Test Infrastructure and Service Tests
- Established a comprehensive testing foundation including modular test configurations, custom annotations, test data builders, and a mock email service. This setup is crucial for facilitating both unit and integration tests within the library.
- Implemented test data builders for User, Role, and Token entities to streamline the creation of test data.
- Added testing support for OAuth2/OIDC with configured mock providers.
- Authored detailed test plans and phase-specific task lists targeting a test coverage increase from 27% to 80%+.

### Support for Parallel Test Execution
- Enabled JUnit 5's parallel execution capabilities to significantly improve test performance by leveraging multiple CPU cores.
- Expected test execution time reduced by 30-50%.

### End-to-End Testing Infrastructure
- Established a framework for end-to-end (E2E) testing which includes database setup using Testcontainers and email testing using GreenMail.
- Initiated examples of user registration and password reset journey tests which validate integration across system boundaries.

### Dependency and Version Updates
- Updated `org.mariadb.jdbc:mariadb-java-client` to version 3.5.4 to ensure compatibility with the latest database features and security patches.
- Updated the Gradle wrapper to version 8.14.3 for enhanced build performance and new functionalities.

## Fixes

### Improved Handling of Authentication Types
- Enhanced `AuthenticationEventListener` to correctly handle various authentication types, including OAuth2User and DSUserDetails, solving issues related to improper principal extraction and null user scenarios in OAuth2 authentication flows.
- Fixed deprecated API usage in `WebSecurityConfig` by replacing `RoleHierarchyImpl.fromHierarchy()` with the new constructor and `setHierarchy()` method.

### Hibernate Entity Management
- Addressed a critical issue related to Hibernate's immutable collection proxy by refactoring `User` entity's role storage from `List` to `Set`. This change prevents `UnsupportedOperationException` during entity saves in specific integration scenarios.

### Patch Vulnerabilities and Improve Compatibility
- Resolved the compilation error by aligning with the latest vanniktech maven publish plugin (0.34.0), ensuring smooth publishing to Maven Central.

## Refactoring

### Improved Readability and Consistency in Test Code
- Refactored test data builders for improved readability and consistent code style, enhancing maintainability and developer understanding.
- Refactored `UserServiceTest` to leverage centralized TestFixtures for cleaner setup and more organized test logic.

## Testing

### Extensive Test Coverage
- Added a comprehensive suite of unit and integration tests for DSUserDetailsService and AuthorityService, covering user role loading, OAuth2 flows, and role hierarchy management.
- Refined test classes to ensure appropriate usage of mocking and context initialization, leading to robust validation of expected behaviors across various scenarios.

### Test Documentation
- Authored detailed documentation outlining testing conventions, best practices, and guidelines for leveraging custom test annotations.
- Documented the new test infrastructure setup extensively to guide future test development and optimization.

## Other Changes

### File Renaming and Cleanup
- Streamlined test and source files by fixing naming discrepancies and correcting file paths where necessary for improved project organization.
- Deleted outdated and redundant documentation files such as `TESTPLAN.md`, `TESTNEXTTASKS.md`, and `FAILING_TESTS_ANALYSIS.md`, integrating relevant content into a unified test improvement document.

Overall, these changes enhance the library's testability, reliability, and developer experience, setting a robust foundation for future development and maintenance.

## [3.2.3] - 2025-06-23
### Features
- **[Gradle Release Plugin] New Version:** Updated `gradle.properties` to set the project version to `3.2.3-SNAPSHOT` from `3.2.2`. This change prepares the project for future development by marking the start of a new snapshot version.

### Other Changes
- **Dependency Updates:**
  - **Spring Boot Update to 3.5.3:** 
    - **Merged Changes and Details:**
      - Updated `springBootVersion` in `build.gradle` from `3.5.0` to `3.5.3`. This update includes improvements and bug fixes from Spring Boot's latest patch release.
      - Affected modules include `spring-boot-starter-web`, `spring-boot-configuration-processor`, and `spring-boot-starter-test`. Each of these was bumped from version `3.5.0` to `3.5.3`.
      - These updates ensure incorporation of resolved issues and performance improvements provided by the Spring Boot team. [Release notes and commits](https://github.com/spring-projects/spring-boot/releases). 
  - **Maven Publish Plugin Update to 0.33.0:**
    - **Merged Changes and Details:**
      - Updated `com.vanniktech.maven.publish` plugin in `build.gradle` from `0.32.0` to `0.33.0`. This minor version update may include new features, enhancements, and potentially minor API changes that improve the publication process.
      - This update ensures the usage of the latest features and improvements, detailed in [release notes and changelog](https://github.com/vanniktech/gradle-maven-publish-plugin/releases). 

- **Version Increment for Spring Boot to 3.5.0 from 3.4.5:**
  - Previous increment from `3.4.5` to `3.5.0` had merged code changes which similarly ensured improved stability and support by aligning with the latest minor release prior to patch updates.

These updates help make sure the project dependencies are current, which is important for taking advantage of recent bug fixes and performance improvements, as well as maintaining security standards within the project.

**Note:** All dependency updates above relate to enhancement and security, and do not introduce breaking changes as they are minor or patch updates to dependencies already in use.

## [3.2.2] - 2025-05-07
### Changelog

#### Features
- **Bump ds-spring-user-framework to 3.2.2**  
  Updated the ds-spring-user-framework version in the `README.md` to 3.2.2. This ensures that users who follow documentation instructions use the latest features and enhancements of the framework.

- **Dependency Updates: Guava**
  - Updated the Google Guava library from version `33.4.6-jre` to `33.4.8-jre` in `build.gradle`, reflecting two incremental updates. These semver-patch updates likely contain bug fixes or performance improvements without introducing new features or breaking changes.

#### Fixes
- **Conditional Logging Fix in FileAuditLogFlushScheduler**  
  Resolved an issue where the `FileAuditLogFlushScheduler` component continued to log events despite logEvents being disabled. The previous configuration used `@ConditionalOnProperty`, which was adjusted to `@ConditionalOnExpression` for better control. This change ensures that logging adheres to the intended configuration settings.

#### Breaking Changes
- None identified in this update cycle.

#### Refactoring
- **Improved Conditional Annotation Flexibility**  
  The `FileAuditLogFlushScheduler` was refactored to use `@ConditionalOnExpression` instead of `@ConditionalOnProperty`. This change provides more flexibility in how conditions for the component's activation are defined, allowing more dynamic configuration based on properties.

#### Documentation
- **Updated Version References in README**  
  Made explicit updates to version numbers in `README.md` to reflect the latest versions of the libraries, guiding users toward using the most up-to-date and secure versions.

#### Testing
- No specific changes related to testing documented.

#### Other Changes
- **Spring Boot Version Bump**  
  Updated multiple Spring Boot-related dependencies from `3.4.4` to `3.4.5` in `build.gradle` as a part of regular maintenance. These updates include `spring-boot-starter-web`, `spring-boot-configuration-processor`, and `spring-boot-starter-test` among others. This reflects minor version changes which may contain minor improvements or bug fixes without disrupting existing functionalities.

- **Version Management and Version Updates**  
  Made necessary changes to version management files like `gradle.properties` to transition from `3.2.1` to `3.2.2-SNAPSHOT`, indicating ongoing development work post the latest release. This snapshot designation is typically used for builds that are still under development.
  
This changelog captures nuanced improvements and ensures that developers and users of the project are aware of the recent enhancements and bugfixes, to maintain alignment with the latest codebase optimizations.

## [3.2.1] - 2025-04-13

## Features
- **User Account Deletion Improvements (80f7c474, 1c42d603):** Added comprehensive handling for user account deletions. A new event, `UserPreDeleteEvent`, is published before a user is deleted, allowing applications to clean up related data. This supports both logical disablement (setting `enabled=false`) and actual deletion from the database, controlled by the `user.actuallyDeleteAccount` configuration.

## Fixes
- **User Deletion Cascading Fix (80f7c474, 1c42d603):** Addressed the issue where deleting a user did not cascade to `BaseUserProfile` subclasses. The fix ensures that all related data can be cleaned upon user deletion, preventing orphaned data.
- **Google SSO Login Error (9a891b2a, 094a5341, b294d43d):** Resolved an error when logging in with Google SSO by updating dependencies and enhancing the logging within the authentication process for better tracking and debugging.
  
## Breaking Changes
- **Authentication Process Refactor (b294d43d):** The `DSUserDetails` class no longer implements the `OAuth2User` interface. Applications relying on `OAuth2User` from `DSUserDetails` need to update their logic accordingly.

## Refactoring
- **Improved Test Setup in `UserServiceTest` (7285da93):** Refactored imports and utilized a mock for `ApplicationEventPublisher`, improving the modularity and maintainability of tests.

## Documentation
- **Version Updates (634eb247):** Documentation in `README.md` updated to reflect latest version `3.2.1` for Maven and Gradle installations.
- **Complete Overhaul of Contribution Guides (6aaa0c72, 2a9951ec, e5d4aec0, fab0b80e):** Comprehensive updates to `CONTRIBUTING.md` and introduction of `CODE_OF_CONDUCT.md` emphasizing user management, contribution workflows, and code of conduct within the project.
- **Updated Contribution Instructions (c05ba9ff, f5421631):** Clear guidelines established for contributing to the project, including links between the main library and demo app.

## Other Changes
- **Dependency Updates:**
  - Upgraded `org.mariadb.jdbc` to version `3.5.3` for improved stability and security (f3470115, 1e771634).
  - Updated `com.google.guava` to `33.4.6-jre` (b3cf7985, fab0b80e).
  - Updated Lombok to `1.18.38` and upgraded Gradle wrapper to `8.13` (b294d43d).

The changelog is designed to provide meaningful insights into improvements, bug fixes, and potential impacts due to updates, ensuring users can easily understand the project's evolution and necessary updates on their end.

## [3.2.0] - 2025-03-23
## Changelog

### Features

- **Keycloak Authentication Support**
  - Added support for Keycloak as an SSO provider. Updated the framework to include Keycloak as a recognized authentication provider alongside existing ones like Google and Facebook. This involved modifying the database schema to support Keycloak as an authentication provider and adding configurations to enable Keycloak support in `WebSecurityConfig` and `UserPageController`. ([Commit: 3d90765f](#), [Commit: 96033640](#))

- **Spring Boot and Guava Versions Update**
  - Upgraded Spring Boot to version 3.4.4 and Guava to version 33.4.5-jre. This ensures compatibility with the latest features and improvements in these libraries. ([Commit: f29295b1](#), [Commit: b8bd58b5](#))

- **Enhanced Logging in Testing**
  - Included full exception formats and enabled the display of standard output streams during test execution for better debuggability and visibility of testing operations. ([Commit: 136457d6](#))

### Fixes

- **OAuth2 Dependency Issues**
  - Temporarily disabled several OAuth2-related tests due to unresolved dependency issues, preventing them from interfering with the build process. This included disabling entire test classes and specific test methods. ([Commit: 2908c614](#), [Commit: a5a25da4](#), [Commit: 711288c1](#))

- **Javadoc Improvements**
  - Corrected and enhanced Javadoc documentation for methods in `UserService` and `UserActionController`. Fixed inaccuracies in descriptions and added detailed commentary to key methods to clarify their function and usage. ([Commit: 1fbdaa0c](#), [Commit: 542f323d](#))

### Documentation

- **README Updates**
  - Refreshed the version in `README.md` to align with the latest release and updated the documentation to reflect the addition of Keycloak support, including setup instructions. ([Commit: 3787ee4d](#), [Commit: acf0481f](#))

- **CLAUDE.md Addition**
  - Added `CLAUDE.md`, which outlines build commands, code style guidelines, and development practices for maintaining consistency across project contributions. ([Commit: efe05a12](#))

### Other Changes

- **Merge and Version Handling**
  - Managed several merge operations to integrate changes related to Keycloak support, Spring Boot upgrades, and test stability improvements. This included handling conflicts and ensuring smooth integration of features and fixes into the main codebase. ([Commit: 2782eef9](#), [Commit: 8b51908f](#), [Commit: f29295b1](#))

- **Dependency Update**
  - Updated the Maven Publish plugin from version 0.30.0 to 0.31.0, ensuring that the build process uses the latest enhancements available in the plugin. ([Commit: a87be702](#), [Commit: 2424b728](#))

This changelog covers significant feature enhancements, critical fixes, and updates to the documentation that improve the overall robustness and usability of the software framework.

## [3.1.1] - 2025-02-24
### Features
- **Version Update to Develop Branch**: The project version has been incremented to `3.1.2-SNAPSHOT`. This is a preparatory step for future developments, ensuring that ongoing changes do not interfere with the stable release version. This change was made in the `gradle.properties` file. ([commit d24ae77c](#))

### Fixes
- **Dependency Updates**: The dependencies have been updated to ensure compatibility and incorporate the latest security and performance enhancements:
  - Spring Boot has been upgraded from version `3.4.1` to `3.4.3`.
  - The plugin `com.github.ben-manes.versions` has been updated from `0.51.0` to `0.52.0`.
  These updates were applied within the `build.gradle` file, reflecting changes in both the plugins and extension configurations. ([commit a498695e](#), [commit fb7aeb6](#))

### Other Changes
- **Merged Dependency Update**: As part of maintaining the project's core dependencies, the PR that updated Spring Boot and related plugins was successfully merged, finalizing these changes into the mainline development branch. This ensures all team members and CI/CD pipelines use the latest verified configurations. ([commit a498695e](#))

There were no breaking changes, refactorings, documentation updates, or test-related changes in this update cycle. The focus was on maintaining a secure, compatible, and up-to-date codebase.

## [3.1.0] - 2025-02-24

## Features
- **User Profile Management**: Added new classes for user profile management, including `BaseUserProfile`, `UserProfileService`, `BaseAuthenticationListener`, and `BaseSessionProfile`. This allows for enhanced management of user-specific data within the session context of a Spring Boot application. [commit 363013cd]
- **AuthorityService Integration in Tests**: Integrated a mock of `AuthorityService` in `UserServiceTest` to facilitate improved unit testing of service interactions. [commit 8f4ca291]
- **Role and Authority Enhancement**: Introduced `AuthorityService` and `LoginHelperService` for better management of user roles and authorities, especially for OAuth2-based users. This helps streamline authentication and authority management across the system. [commit 1e08c5c1]

## Fixes
- **Changelog Generation Enhancements**: Enhanced the changelog generation script to include commit diffs and automatic categorization of changes, which should improve the clarity and utility of generated changelogs. [commit 86999343]
- **OAuth2 User Handling**: Addressed multiple issues related to role and authority handling for OAuth2 users, ensuring proper authority assignment and role retrieval during user authentication and login processes. [commit 1e08c5c1]
- **Build and Configuration Updates**: Updated Python interpreter path in VSCode settings and added method security configuration to improve project setup and security management. [commit e50a5f22]

## Breaking Changes
- There are no outright breaking changes in this release, but the introduction of new role and authority management features requires validation against existing security configurations to ensure compatibility.

## Refactoring
- **User Configuration Improvements**: Refactored user configuration for tighter integration with Spring Boot, including the addition of an auto-configuration registrar to streamline component discovery and setup. [commit 1fce50d6]

## Documentation
- **Framework Documentation Update**: Updated README and created a new PROFILE.md document detailing the user profile extension framework, offering guidance on implementation and integration within applications. [commit 6e482fa4]

## Testing
- No explicit testing updates beyond integration of service mocks.

## Other Changes
- **Dependency Updates**: Several dependency updates managed by dependabot, including updates to the MariaDB Java client, Jakarta validation API, and Thymeleaf layout dialect, ensuring the use of latest stable libraries. [commits 6364b568, 2ef01f1e, 606e02f6]
- **Script Migration**: Migrated the user schema SQL script to a dedicated MariaDB script directory for better organization and separation from other resources. [commit 00cd0b74]
- **Gradle Release Versioning**: Updated the project version to `3.0.2-SNAPSHOT` and subsequently to `3.1.0-SNAPSHOT` as part of the release process, ensuring versioning reflects ongoing developments. [commits eb07d886, 363013cd] 

This changelog is intended to provide a comprehensive overview of recent changes with an emphasis on adding context and detail useful to developers reviewing updates and integrating them into ongoing projects.

## [3.0.1] - 2025-02-01
### Features
- The controller path mappings are now configurable.

### Fixes
- Fixed the bug where the schema.sql file was in a location that caused it to be automatically executed, it has now been migrated from the resources to the db-scripts directory.



## [3.0.0] - 2025-01-12
### Features
- Converted project from a simple framework to a Maven library with a separate demo app (#136).
- Updated dependencies to use compileOnly scope and upgraded versions.
- Massive refactoring to be a Maven Library
- Updated project version to 3.0.0-SNAPSHOT and Gradle distribution to 8.12
- Updated the README.md file.

### Fixes
- Bumped com.codeborne:selenide from 7.5.1 to 7.6.0, then from 7.6.0 to 7.6.1, and finally from 7.6.1 to 7.7.0 (#127, #128, #129, and #133).
- Bumped io.spring.dependency-management from 1.1.6 to 1.1.7 (#131).
- Bumped com.google.guava:guava from 33.3.1-jre to 33.4.0-jre (#130).
- Bumped org.thymeleaf.extras:thymeleaf-extras-springsecurity6 (#129).
- Bumped org.mariadb.jdbc:mariadb-java-client from 3.5.0 to 3.5.1 (#125).
- Updated Gradle wrapper to version 8.12.

### Breaking Changes
- Major update in the project's structure as it was converted to a Maven library.

