package com.tuapp.todo.repository;


import com.tuapp.todo.model.Role;
import com.tuapp.todo.model.User;
import com.tuapp.todo.model.RefreshToken;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;

import java.util.UUID;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;


/**
 * Slice test: only JPA + Flyway + the database are started (no web layer, no security)
 * Flyway really runs migrations and Hibernate validates the entities against them (ddl-auto=validate)
 * Each test runs inside a transaction that is rolled back at the end, so tests don't leak data.
 * replace = NONE: use the application's own H2 datasource instead of letting Spring swap in another one
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class RefreshTokenRepositoryTest {

	@Autowired
	private RefreshTokenRepository refreshTokenRepository;

	@Autowired
	private TestEntityManager testEntityManager;

	private User persistUser() {
		User user = new User();
		user.setName("Test user");
		user.setEmail(UUID.randomUUID() + "@test.example");
		user.setPassword("not-a-real-hash");
		user.setRole(Role.USER);
		return testEntityManager.persistAndFlush(user);
	}

	private RefreshToken persistToken(User user, String hash, LocalDateTime revokedAt) {
		RefreshToken token = new RefreshToken();
		token.setUser(user);
		token.setTokenHash(hash);
		// TODO: In the future this time can be added with a variable from properties/environment
		token.setExpiresAt(LocalDateTime.now().plusDays(7));
		token.setRevokedAt(revokedAt);
		return testEntityManager.persistAndFlush(token);
	}

	private String hash() {
		return UUID.randomUUID().toString().replace("-","");
	}

	@Test
	void findByTokenHash_findsOnlyTheMatchingToken() {
		User user = persistUser();
		String hash = hash();
		persistToken(user, hash, null);

		assertThat(refreshTokenRepository.findByTokenHash(hash)).isPresent();
		assertThat(refreshTokenRepository.findByTokenHash(hash())).isEmpty();
	}

	@Test
	void revokeAllByUserId_revokesOnlyActiveTokensOfThatUser() {
		User owner = persistUser();
		User other = persistUser();
		LocalDateTime longAgo = LocalDateTime.now().minusDays(1).withNano(0);
		LocalDateTime now = LocalDateTime.now().withNano(0);

		RefreshToken active1 = persistToken(owner, hash(), null);
		RefreshToken active2 = persistToken(owner, hash(), null);
		RefreshToken alreadyRevoked = persistToken(owner, hash(), longAgo);
		RefreshToken otherUsers = persistToken(other, hash(), null);

		int updated = refreshTokenRepository.revokeAllByUserId(owner.getId(), now);

		assertThat(updated).isEqualTo(2);

		// A bulk JPQL update goes straight to the database and does NOT touch
		// the entities already loaded in the persistence context.
		// We do flush + clear so the reads below hit the database
		testEntityManager.flush();
		testEntityManager.clear();

		assertThat( reload(active1).getRevokedAt() ).isEqualTo(now);
		assertThat( reload(active2).getRevokedAt() ).isEqualTo(now);
		assertThat( reload(alreadyRevoked).getRevokedAt() ).isEqualTo(longAgo); // not overwritten
		assertThat( reload(otherUsers).getRevokedAt() ).isNull(); // untouched
	}

	private RefreshToken reload(RefreshToken token) {
		return testEntityManager.find(RefreshToken.class, token.getId());
	}


}
