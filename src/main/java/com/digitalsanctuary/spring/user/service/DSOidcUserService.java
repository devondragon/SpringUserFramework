package com.digitalsanctuary.spring.user.service;

import java.util.Arrays;
import java.util.Locale;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.digitalsanctuary.spring.user.audit.AuditEvent;
import com.digitalsanctuary.spring.user.event.OnRegistrationCompleteEvent;
import com.digitalsanctuary.spring.user.persistence.model.User;
import com.digitalsanctuary.spring.user.persistence.repository.RoleRepository;
import com.digitalsanctuary.spring.user.persistence.repository.UserRepository;
import com.digitalsanctuary.spring.user.registration.RegistrationDeniedException;
import com.digitalsanctuary.spring.user.registration.RegistrationSource;
import com.digitalsanctuary.spring.user.util.EmailUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * OIDC user service implementation for handling OpenID Connect authentication (Keycloak).
 *
 * <p>Handles the OIDC login flow by processing user information from OIDC providers,
 * registering new users or updating existing ones, and creating the authentication principal
 * with OIDC-specific tokens and claims.</p>
 *
 * <p>Supported providers: Keycloak. For standard OAuth2 providers like Google and Facebook,
 * see {@link DSOAuth2UserService}.</p>
 *
 * @see OAuth2UserService
 * @see DSOAuth2UserService
 * @see DSUserDetails
 */
@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class DSOidcUserService implements OAuth2UserService<OidcUserRequest, OidcUser> {

    /** The user repository. */
    private final UserRepository userRepository;

    /** The role repository. */
    private final RoleRepository roleRepository;

    /** The login helper service. */
    private final LoginHelperService loginHelperService;

    /** The user service, used to enforce the centralized RegistrationGuard on first-time registration. */
    private final UserService userService;

    /** The Event Publisher. */
    private final ApplicationEventPublisher eventPublisher;

    /** The user role name. */
    private static final String USER_ROLE_NAME = "ROLE_USER";

    OidcUserService defaultOidcUserService = new OidcUserService();

    /**
     *
     * Handles a successful Oidc login. If the user is already registered, updates their account with any new information from the Oidc provider.
     * If the user is not already registered, creates a new user account with the information from the Oidc provider and saves it to the database.
     *
     * @param registrationId The registration ID for the Oidc provider.
     * @param oidcUser The OidcUser object containing information about the authenticated user.
     * @return A User object representing the authenticated user.
     */
    public User handleOidcLoginSuccess(String registrationId, OidcUser oidcUser) {
        User user = null;
        if (registrationId.equalsIgnoreCase("keycloak")) {
            user = getUserFromKeycloakOidc2User(oidcUser);
        } else {
            log.error("Sorry! Login with {} is not supported yet.", registrationId);
            throw new OAuth2AuthenticationException(new OAuth2Error("Login Exception"),
                    "Sorry! Login with " + registrationId + " is not supported yet.");
        }
        if (user == null) {
            log.error("handleOidcLoginSuccess: user is null");
            throw new OAuth2AuthenticationException(new OAuth2Error("Login Exception"),
                    "Sorry! An error occurred while processing your login request.");
        }
        // Validate that we have an email address from the OIDC provider
        if (user.getEmail() == null || user.getEmail().trim().isEmpty()) {
            log.error("handleOidcLoginSuccess: OIDC provider did not provide an email address");
            throw new OAuth2AuthenticationException(new OAuth2Error("Missing Email"),
                    "Unable to retrieve email address from " + registrationId + ". Please ensure you have granted email permissions.");
        }
        // Normalize email for consistent lookup — getUserFromKeycloakOidc2User already lowercases,
        // but we normalize again here defensively in case additional sources are added.
        String normalizedEmail = EmailUtils.normalize(user.getEmail());
        log.debug("handleOidcLoginSuccess: looking up user with email: {}", normalizedEmail);
        User existingUser = userRepository.findWithRolesByEmail(normalizedEmail);
        log.debug("handleOidcLoginSuccess: existingUser: {}", existingUser);
        if (existingUser != null && registrationId != null) {
            log.debug("handleOidcLoginSuccess: existingUser.getProvider(): {}", existingUser.getProvider());
            // If the user is already registered with a different auth provider (OAuth2 or Local), throw an exception.
            if (!existingUser.getProvider().toString().equals(registrationId.toUpperCase())) {
                log.debug("handleOidcLoginSuccess: ERROR! existingUser.getProvider(): {}", existingUser.getProvider());
                throw new OAuth2AuthenticationException(new OAuth2Error("User Registered With Alternate Provider"),
                        "Looks like you're signed up with your " + existingUser.getProvider() + " account. Please use your "
                                + existingUser.getProvider() + " account to log in.");
            }
            existingUser = updateExistingUser(existingUser, user);
            return userRepository.save(existingUser);
        } else {
            log.debug("handleOidcLoginSuccess: registering new user with email: {}", normalizedEmail);
            // Enforce the centralized RegistrationGuard (in UserService) on first-time registration only.
            // A denial surfaces as RegistrationDeniedException, which we translate into the same
            // registration_denied OAuth2AuthenticationException this path returned previously.
            try {
                userService.enforceRegistrationGuard(normalizedEmail, RegistrationSource.OIDC, registrationId);
            } catch (RegistrationDeniedException ex) {
                log.info("Registration denied for source: OIDC provider: {} reason: {}", registrationId, ex.getReason());
                throw new OAuth2AuthenticationException(
                        new OAuth2Error("registration_denied", ex.getReason(), null), ex.getReason());
            }
            user = registerNewOidcUser(registrationId, user);
            return user;
        }
    }

    /**
     *
     * Registers a new user with an Oidc account. Creates a new user account with the information from the Oidc provider and saves it to the
     * database.
     *
     * @param registrationId The registration ID for the Oidc provider.
     * @param user The User object representing the authenticated user.
     * @return A User object representing the newly registered user.
     */
    private User registerNewOidcUser(String registrationId, User user) {
        User.Provider provider = User.Provider.valueOf(registrationId.toUpperCase());
        user.setProvider(provider);
        user.setRoles(Arrays.asList(roleRepository.findByName(USER_ROLE_NAME)));
        // We will trust OIDC providers to provide us with a verified email address.
        user.setEnabled(true);
        User savedUser = userRepository.save(user);
        AuditEvent registrationAuditEvent = AuditEvent.builder().source(this).user(savedUser).action("OIDC Registration Success").actionStatus("Success")
                .message("Registration Confirmed. User logged in.").build();
        eventPublisher.publishEvent(registrationAuditEvent);
        // Publish a registration event for this first-time social registration so consumers can hook it the
        // same way they hook form registrations. This method is only reached for brand-new users (existing
        // users take the update branch in handleOidcLoginSuccess). OIDC users are created ENABLED, so the
        // RegistrationListener intentionally skips sending them a verification email; the event still fires.
        // No HttpServletRequest is available here, so locale defaults and appUrl is null (only the verification
        // email, which is skipped for enabled users, would have used appUrl).
        eventPublisher.publishEvent(OnRegistrationCompleteEvent.builder().userId(savedUser.getId()).userEmail(savedUser.getEmail())
                .userEnabled(savedUser.isEnabled()).locale(Locale.getDefault()).appUrl(null).build());
        return savedUser;
    }

    /**
     *
     * Updates an existing user's account with any new information from the Oidc provider.
     *
     * @param existingUser The existing User object representing the user to be updated.
     * @param user The User object representing the authenticated user.
     * @return The updated User object.
     */
    private User updateExistingUser(User existingUser, User user) {
        existingUser.setFirstName(user.getFirstName());
        existingUser.setLastName(user.getLastName());
        return existingUser;
    }

    /**
     *
     * Retrieves user information from a Keycloak OidcUser object.
     *
     * @param principal The OidcUser object containing information about the authenticated user.
     * @return A User object representing the authenticated user.
     */
    public User getUserFromKeycloakOidc2User(OidcUser principal) {
        log.debug("Getting user info from Keycloak Oidc provider with principal: {}", principal != null ? principal.getName() : null);
        if (principal == null) {
            return null;
        }
        log.debug("Principal attribute keys: {}", principal.getAttributes().keySet());
        // Reject the login if the OIDC provider explicitly reports the email as NOT verified.
        // The standard OIDC email_verified claim is a Boolean. Providers that do not expose it are trusted;
        // only an explicit false is rejected (an absent/null claim is trusted).
        if (Boolean.FALSE.equals(principal.getEmailVerified())) {
            log.warn("getUserFromKeycloakOidc2User: rejecting login because OIDC provider reports email_verified=false");
            throw new OAuth2AuthenticationException(new OAuth2Error("email_not_verified"),
                    "Your email address is not verified with your login provider.");
        }
        User user = new User();
        String email = principal.getEmail();
        user.setEmail(EmailUtils.normalize(email));
        user.setFirstName(principal.getGivenName());
        user.setLastName(principal.getFamilyName());
        user.setProvider(User.Provider.KEYCLOAK);
        return user;
    }


    /**
     *
     * Loads user information from an Oidc provider and creates a UserDetails object representing the authenticated user.
     *
     * @param userRequest The OidcUserRequest object containing information about the user request.
     * @return A UserDetails object representing the authenticated user.
     * @throws OAuth2AuthenticationException If there is an error authenticating the user with the OAuth2 provider.
     */
    @Override
    public OidcUser loadUser(OidcUserRequest userRequest) throws OAuth2AuthenticationException {
        log.debug("Loading user from OIDC provider with userRequest: {}", userRequest);
        OidcUser user = defaultOidcUserService.loadUser(userRequest);
        String registrationId = userRequest.getClientRegistration().getRegistrationId();
        log.debug("registrationId: {}", registrationId);
        User dbUser = handleOidcLoginSuccess(registrationId, user);
        return loginHelperService.userLoginHelper(dbUser, user.getUserInfo(), user.getIdToken(), user.getAttributes());
    }
}
