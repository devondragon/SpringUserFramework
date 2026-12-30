package com.digitalsanctuary.spring.user.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;

import com.digitalsanctuary.spring.user.persistence.model.User;
import com.digitalsanctuary.spring.user.persistence.repository.UserRepository;
import com.digitalsanctuary.spring.user.service.DSUserDetailsService;
import com.digitalsanctuary.spring.user.test.app.TestApplication;
import com.digitalsanctuary.spring.user.test.config.BaseTestConfiguration;
import java.util.Locale;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Integration test proving that account lockout (brute-force protection) is enforced through the
 * <strong>real</strong> {@code formLogin} authentication path — not just at the unit level.
 *
 * <h2>What this exercises end-to-end</h2>
 *
 * <p>
 * A real {@code POST} to the form-login processing URL drives Spring Security, which fires
 * {@code AuthenticationFailureBadCredentialsEvent} / {@code AuthenticationSuccessEvent}. The library's
 * {@code AuthenticationEventListener} reacts and calls {@code LoginAttemptService.loginFailed(...)},
 * which atomically increments the persisted {@code failedLoginAttempts} counter and, at the threshold,
 * sets {@code User.locked = true} in the database. On the next authentication attempt the DB-backed
 * {@code DSUserDetailsService.loadUserByUsername} loads the now-locked user and
 * {@code LoginHelperService.assertAccountUsable} throws {@code LockedException} — so the login is
 * rejected <em>even with the correct password</em>. That correct-password-still-rejected assertion is
 * the heart of this test: it proves lockout genuinely blocks authentication.
 * </p>
 *
 * <h2>Why this test does NOT use {@code @SecurityTest}</h2>
 *
 * <p>
 * The real lockout path requires authenticating against the library's DB-backed
 * {@link DSUserDetailsService}, so that a lockout committed to the database actually blocks the next login.
 * {@code @SecurityTest} imports {@code SecurityTestConfiguration}, which registers a
 * {@code @Primary InMemoryUserDetailsManager} and a {@code @Primary TestingAuthenticationProvider} (which
 * cannot authenticate username/password tokens) — both intended for mock-security tests, not the real
 * DB-backed form login this test needs. This class therefore uses a plain {@code @SpringBootTest} that imports
 * only {@link BaseTestConfiguration}, leaving the library's auto-configured DB-backed
 * {@link DSUserDetailsService} + {@code DaoAuthenticationProvider} as the sole authentication path. Spring
 * Security builds a single authentication manager from that real provider, and form login authenticates
 * against the database — so the persisted lock state gates login exactly as in production.
 * {@code @AutoConfigureMockMvc(addFilters = true)} keeps the security filter chain active;
 * {@link BaseTestConfiguration} supplies the fast BCrypt(4) {@link PasswordEncoder} and an in-memory
 * {@code SessionRegistry}.
 * </p>
 *
 * <p>
 * Note: {@code SecurityTestConfiguration} no longer leaks into this non-{@code @SecurityTest} context via the
 * library's component scan, because {@code UserConfiguration} now installs the Spring Boot
 * {@code TypeExcludeFilter} / {@code AutoConfigurationExcludeFilter} in its {@code @ComponentScan}, which
 * excludes {@code @TestConfiguration} classes from the scan.
 * </p>
 *
 * <h2>Why this class uses an isolated in-memory database</h2>
 *
 * <p>
 * The {@code AuthenticationEventListener} delegates to {@code LoginAttemptService}, whose methods are
 * {@code @Transactional} and therefore <strong>commit</strong> the failed-attempt / locked mutations to the
 * user row in their own transactions. The standard {@code test} profile points every test at the shared
 * {@code jdbc:h2:mem:testdb}; JUnit runs classes in parallel, and other integration tests call
 * {@code userRepository.deleteAll()}. Those deletes would race this class's committed lock-state rows,
 * producing intermittent failures. {@link TestPropertySource} therefore overrides {@code spring.datasource.url}
 * to a dedicated database ({@code jdbc:h2:mem:lockouttest}). The URL options are copied verbatim from the
 * shared {@code application-test.properties} URL ({@code DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE}); only the
 * database name differs. The distinct datasource also gives this class its own Spring context, so its committed
 * rows live in a database no other test's {@code deleteAll()} can see. The schema is created automatically
 * because the {@code test} profile sets {@code ddl-auto=create-drop}.
 * </p>
 *
 * <p>
 * The methods of this class share that database and the same user row, so {@link ExecutionMode#SAME_THREAD} keeps them
 * from running concurrently with each other.
 * </p>
 */
@SpringBootTest(classes = TestApplication.class)
@AutoConfigureMockMvc(addFilters = true)
@ActiveProfiles("test")
@Execution(ExecutionMode.SAME_THREAD)
@Import(BaseTestConfiguration.class)
@TestPropertySource(properties = {
        // Isolated in-memory DB so this class's COMMITTED lock-state rows are invisible to the shared-DB
        // integration tests' deleteAll(). Options copied verbatim from the shared testdb URL
        // (application-test.properties) — only the database name (lockouttest) differs.
        "spring.datasource.url=jdbc:h2:mem:lockouttest;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
        // Small, known lockout threshold so N failed attempts deterministically locks the account.
        "user.security.failedLoginAttempts=3",
        // Admin-only unlock (negative duration) so the account never auto-unlocks during the test window,
        // making the correct-password-still-rejected assertion deterministic.
        "user.security.accountLockoutDuration=-1"
})
@DisplayName("Account Lockout Integration Tests (real formLogin path)")
class AccountLockoutIntegrationTest {

    /** Must match user.security.failedLoginAttempts above. */
    private static final int MAX_FAILED_ATTEMPTS = 3;

    private static final String LOGIN_URL = "/user/login";
    private static final String FAILURE_URL = "/user/login.html?error";

    private static final String TEST_EMAIL = "lockout-victim@test.com";
    /** The same address as TEST_EMAIL, capitalized the way a user might type it. */
    private static final String TEST_EMAIL_MIXED_CASE = "Lockout-Victim@Test.com";
    /** An address stored with capitals, as an application writing user_account rows itself might have done. */
    private static final String STORED_MIXED_CASE_EMAIL = "Legacy-User@Test.com";
    private static final String CORRECT_PASSWORD = "CorrectPass1!";
    private static final String WRONG_PASSWORD = "WrongPass9!";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void seedFreshUnlockedUser() {
        // A dedicated user with a clean lock state guarantees repeated runs start from zero, regardless
        // of any rows left committed by a previous run in this isolated database.
        seedUser(TEST_EMAIL);
    }

    private void seedUser(String email) {
        deleteUser(email);

        User user = new User();
        user.setEmail(email);
        user.setFirstName("Lockout");
        user.setLastName("Victim");
        user.setPassword(passwordEncoder.encode(CORRECT_PASSWORD));
        user.setEnabled(true);
        user.setLocked(false);
        user.setFailedLoginAttempts(0);
        userRepository.save(user);
    }

    @AfterEach
    void cleanup() {
        deleteUser(TEST_EMAIL);
        deleteUser(STORED_MIXED_CASE_EMAIL);
    }

    private void deleteUser(String email) {
        User user = userRepository.findByEmail(email);
        if (user != null) {
            userRepository.delete(user);
        }
    }

    @Test
    @DisplayName("should reject a correct-password login once the account is locked by failed attempts")
    void shouldRejectCorrectPasswordWhenAccountLockedByFailedAttempts() throws Exception {
        // Sanity check: the correct password authenticates before any lockout, confirming the wiring.
        mockMvc.perform(formLogin(LOGIN_URL).user("username", TEST_EMAIL).password(CORRECT_PASSWORD))
                .andExpect(authenticated());
        // Reset the counter so the sanity-check success does not consume an attempt for the rest of the test.
        seedFreshUnlockedUser();

        // Perform N failed attempts with the WRONG password to trip the lockout threshold.
        for (int attempt = 1; attempt <= MAX_FAILED_ATTEMPTS; attempt++) {
            mockMvc.perform(formLogin(LOGIN_URL).user("username", TEST_EMAIL).password(WRONG_PASSWORD))
                    .andExpect(unauthenticated())
                    .andExpect(redirectedUrl(FAILURE_URL));
        }

        // The account must now be locked in the database (the listener committed the change).
        User locked = userRepository.findByEmail(TEST_EMAIL);
        assertThat(locked).isNotNull();
        assertThat(locked.isLocked()).as("account should be locked after %d failed attempts", MAX_FAILED_ATTEMPTS).isTrue();
        assertThat(locked.getFailedLoginAttempts()).isGreaterThanOrEqualTo(MAX_FAILED_ATTEMPTS);

        // KEY ASSERTION: the (N+1)th attempt with the CORRECT password is still rejected, because the
        // account is locked — the real DSUserDetailsService load path throws LockedException.
        mockMvc.perform(formLogin(LOGIN_URL).user("username", TEST_EMAIL).password(CORRECT_PASSWORD))
                .andExpect(unauthenticated())
                .andExpect(redirectedUrl(FAILURE_URL));
    }

    @Test
    @DisplayName("should authenticate normally before the lockout threshold is reached")
    void shouldAuthenticateWhenBelowLockoutThreshold() throws Exception {
        // One short of the threshold still allows the correct password to succeed.
        for (int attempt = 1; attempt < MAX_FAILED_ATTEMPTS; attempt++) {
            mockMvc.perform(formLogin(LOGIN_URL).user("username", TEST_EMAIL).password(WRONG_PASSWORD))
                    .andExpect(unauthenticated());
        }

        User user = userRepository.findByEmail(TEST_EMAIL);
        assertThat(user).isNotNull();
        assertThat(user.isLocked()).as("account should not be locked below the threshold").isFalse();

        mockMvc.perform(formLogin(LOGIN_URL).user("username", TEST_EMAIL).password(CORRECT_PASSWORD))
                .andExpect(authenticated());
    }

    @Test
    @DisplayName("should authenticate when the email is typed with different capitalization from the stored address")
    void shouldAuthenticateWhenEmailTypedInMixedCase() throws Exception {
        mockMvc.perform(formLogin(LOGIN_URL).user("username", TEST_EMAIL_MIXED_CASE).password(CORRECT_PASSWORD))
                .andExpect(authenticated().withUsername(TEST_EMAIL));
    }

    @Test
    @DisplayName("should count failed attempts against one account and lock it when the capitalization varies")
    void shouldLockAccountWhenFailedAttemptsVaryEmailCase() throws Exception {
        String[] spellings = {TEST_EMAIL_MIXED_CASE, TEST_EMAIL, TEST_EMAIL.toUpperCase(Locale.ROOT)};
        assertThat(spellings).hasSize(MAX_FAILED_ATTEMPTS);
        for (int attempt = 1; attempt <= MAX_FAILED_ATTEMPTS; attempt++) {
            mockMvc.perform(formLogin(LOGIN_URL).user("username", spellings[attempt - 1]).password(WRONG_PASSWORD))
                    .andExpect(unauthenticated());
            assertThat(userRepository.findByEmail(TEST_EMAIL).getFailedLoginAttempts()).isEqualTo(attempt);
        }

        assertThat(userRepository.findByEmail(TEST_EMAIL).isLocked()).isTrue();
        mockMvc.perform(formLogin(LOGIN_URL).user("username", TEST_EMAIL_MIXED_CASE).password(CORRECT_PASSWORD))
                .andExpect(unauthenticated())
                .andExpect(redirectedUrl(FAILURE_URL));
    }

    @Test
    @DisplayName("should reset the failed attempt counter when a mixed-case login succeeds")
    void shouldResetFailedAttemptsWhenMixedCaseLoginSucceeds() throws Exception {
        mockMvc.perform(formLogin(LOGIN_URL).user("username", TEST_EMAIL).password(WRONG_PASSWORD))
                .andExpect(unauthenticated());
        assertThat(userRepository.findByEmail(TEST_EMAIL).getFailedLoginAttempts()).isEqualTo(1);

        mockMvc.perform(formLogin(LOGIN_URL).user("username", TEST_EMAIL_MIXED_CASE).password(CORRECT_PASSWORD))
                .andExpect(authenticated());

        assertThat(userRepository.findByEmail(TEST_EMAIL).getFailedLoginAttempts()).isZero();
    }

    @Test
    @DisplayName("should authenticate and enforce lockout when the stored email itself has capitals")
    void shouldAuthenticateAndLockWhenStoredEmailIsMixedCase() throws Exception {
        seedUser(STORED_MIXED_CASE_EMAIL);
        // A second account at the lowercase spelling must not absorb the first account's attempts.
        String lowercaseTwin = STORED_MIXED_CASE_EMAIL.toLowerCase(Locale.ROOT);
        seedUser(lowercaseTwin);
        try {
            mockMvc.perform(formLogin(LOGIN_URL).user("username", STORED_MIXED_CASE_EMAIL).password(CORRECT_PASSWORD))
                    .andExpect(authenticated().withUsername(STORED_MIXED_CASE_EMAIL));

            for (int attempt = 1; attempt <= MAX_FAILED_ATTEMPTS; attempt++) {
                mockMvc.perform(formLogin(LOGIN_URL).user("username", STORED_MIXED_CASE_EMAIL).password(WRONG_PASSWORD))
                        .andExpect(unauthenticated());
            }

            assertThat(userRepository.findByEmail(STORED_MIXED_CASE_EMAIL).isLocked()).isTrue();
            assertThat(userRepository.findByEmail(lowercaseTwin).getFailedLoginAttempts()).isZero();
        } finally {
            deleteUser(lowercaseTwin);
        }
    }
}
