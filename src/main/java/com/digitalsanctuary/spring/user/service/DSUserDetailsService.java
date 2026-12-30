package com.digitalsanctuary.spring.user.service;

import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.digitalsanctuary.spring.user.persistence.model.User;
import com.digitalsanctuary.spring.user.persistence.repository.UserRepository;
import com.digitalsanctuary.spring.user.util.EmailUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Spring Security {@link UserDetailsService} implementation for loading user authentication data.
 *
 * <p>This service retrieves user information from the database by email address and constructs
 * the {@link DSUserDetails} object used by Spring Security during authentication.</p>
 *
 * @see UserDetailsService
 * @see DSUserDetails
 */
@Slf4j
@RequiredArgsConstructor
@Service("dsUserDetailsService")
@Transactional
public class DSUserDetailsService implements UserDetailsService {

	/** The user repository. */
	private final UserRepository userRepository;

	private final LoginHelperService loginHelperService;

	/** The request. */
	// private final HttpServletRequest request;

	/**
	 * Load user details by email address. The email is looked up as given and then, if no account matches, in the
	 * normalized form the framework stores, so capitalization does not prevent a login.
	 *
	 * @param email the email address
	 * @return the user details object
	 * @throws UsernameNotFoundException if no user is found with the provided email address
	 */
	@Override
	public DSUserDetails loadUserByUsername(final String email) throws UsernameNotFoundException {
		log.debug("DSUserDetailsService.loadUserByUsername: called with username: {}", email);
		// Use the entity-graph finder so roles and privileges are initialized in a single query before the
		// principal is detached, allowing AuthorityService to build authorities without a LazyInitializationException.
		User dbUser = EmailUtils.findExactThenNormalized(email, userRepository::findWithRolesByEmail);
		if (dbUser == null) {
			throw new UsernameNotFoundException("No user found with email/username: " + email);
		}
		return loginHelperService.userLoginHelper(dbUser);
	}

}
