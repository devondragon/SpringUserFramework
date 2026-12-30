package com.digitalsanctuary.spring.user.persistence.repository;

import static org.assertj.core.api.Assertions.assertThat;
import com.digitalsanctuary.spring.user.persistence.model.User;
import com.digitalsanctuary.spring.user.test.annotations.DatabaseTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.web.webauthn.api.Bytes;
import org.springframework.security.web.webauthn.api.ImmutablePublicKeyCredentialUserEntity;

@DatabaseTest
@DisplayName("WebAuthnUserEntityBridge Database Tests")
class WebAuthnUserEntityBridgeDatabaseTest {

    @Autowired
    private WebAuthnUserEntityRepository webAuthnUserEntityRepository;

    @Autowired
    private UserRepository userRepository;

    private WebAuthnUserEntityBridge bridge;

    @BeforeEach
    void setUp() {
        bridge = new WebAuthnUserEntityBridge(webAuthnUserEntityRepository, userRepository);
    }

    @Test
    @DisplayName("should keep one entity per account when its name is saved and looked up in different case")
    void shouldReuseSavedEntityWhenNameCaseVaries() {
        User user = new User();
        user.setEmail("bridge-case@test.com");
        user.setFirstName("Bridge");
        user.setLastName("Case");
        userRepository.saveAndFlush(user);
        Bytes id = new Bytes(new byte[] {1, 2, 3, 4});

        bridge.save(ImmutablePublicKeyCredentialUserEntity.builder().name("Bridge-Case@Test.com").id(id).displayName("Bridge Case").build());
        webAuthnUserEntityRepository.flush();

        assertThat(bridge.findByUsername("bridge-case@test.com").getId()).isEqualTo(id);
        assertThat(bridge.findByUsername("BRIDGE-CASE@test.com").getId()).isEqualTo(id);
        assertThat(webAuthnUserEntityRepository.findByUserId(user.getId())).get()
                .satisfies(entity -> assertThat(entity.getName()).isEqualTo("bridge-case@test.com"));
    }
}
