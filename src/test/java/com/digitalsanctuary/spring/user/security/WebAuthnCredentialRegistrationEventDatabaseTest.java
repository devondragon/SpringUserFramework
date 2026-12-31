package com.digitalsanctuary.spring.user.security;

import static org.assertj.core.api.Assertions.assertThat;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.security.web.webauthn.api.Bytes;
import org.springframework.security.web.webauthn.api.ImmutableCredentialRecord;
import org.springframework.security.web.webauthn.api.ImmutablePublicKeyCose;
import org.springframework.security.web.webauthn.api.PublicKeyCredentialType;
import com.digitalsanctuary.spring.user.event.WebAuthnCredentialRegisteredEvent;
import com.digitalsanctuary.spring.user.persistence.model.User;
import com.digitalsanctuary.spring.user.persistence.model.WebAuthnUserEntity;
import com.digitalsanctuary.spring.user.persistence.repository.WebAuthnCredentialRepository;
import com.digitalsanctuary.spring.user.persistence.repository.WebAuthnUserEntityRepository;
import com.digitalsanctuary.spring.user.test.annotations.DatabaseTest;

@DatabaseTest
@DisplayName("WebAuthn Credential Registration Event Database Tests")
class WebAuthnCredentialRegistrationEventDatabaseTest {

    @Autowired
    private WebAuthnCredentialRepository credentialRepository;

    @Autowired
    private WebAuthnUserEntityRepository userEntityRepository;

    @Autowired
    private TestEntityManager entityManager;

    @Test
    @DisplayName("should publish a user that is readable without the Hibernate session")
    void shouldPublishLoadedUserWhenUserEntityHoldsLazyReference() {
        User user = new User();
        user.setEmail("event-user@test.com");
        user.setFirstName("Event");
        user.setLastName("User");
        entityManager.persist(user);
        WebAuthnUserEntity userEntity = new WebAuthnUserEntity();
        userEntity.setId("dXNlcg");
        userEntity.setName(user.getEmail());
        userEntity.setDisplayName("Event User");
        userEntity.setUser(user);
        entityManager.persist(userEntity);
        // Enrollment runs in its own request, so the user is not in the session yet and the reference to it is lazy.
        entityManager.flush();
        entityManager.clear();

        List<Object> events = new ArrayList<>();
        new WebAuthnRepositoryConfig.JpaUserCredentialRepository(credentialRepository, userEntityRepository, events::add)
                .save(ImmutableCredentialRecord.builder().credentialType(PublicKeyCredentialType.PUBLIC_KEY)
                        .credentialId(new Bytes(new byte[] {1, 2, 3, 4})).userEntityUserId(new Bytes("user".getBytes()))
                        .publicKey(new ImmutablePublicKeyCose(new byte[] {9, 9})).signatureCount(0).uvInitialized(true)
                        .backupEligible(false).backupState(false).created(Instant.now()).lastUsed(Instant.now())
                        .label("Work Laptop").build());
        entityManager.flush();
        // Detaching the user makes any read that still needs the session fail, as it can on the async audit thread.
        entityManager.clear();

        assertThat(events).singleElement().isInstanceOfSatisfying(WebAuthnCredentialRegisteredEvent.class, event -> {
            assertThat(event.getUser().getId()).isEqualTo(user.getId());
            assertThat(event.getUser().getEmail()).isEqualTo("event-user@test.com");
        });
    }
}
