package com.tuapp.todo.repository;


import com.tuapp.todo.model.Role;
import com.tuapp.todo.model.User;

import jakarta.persistence.PersistenceException;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;


/**
 * Slice test: only JPA + Flyway + the database are started (no web layer, no security)
 * Flyway really runs migrations and Hibernate validates the entities against them (ddl-auto=validate)
 * Each test runs inside a transaction that is rolled back at the end, so tests don't leak data.
 * replace = NONE: use the application's own H2 datasource instead of letting Spring swap in another one
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class UserRepositoryTest {

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private TestEntityManager testEntityManager;

	private User newUser(String email, Role role) {
		User user = new User();
		user.setName("Test user");
		user.setEmail(email);
		user.setPassword("not-a-real-hash");
		user.setRole(role);
		return user;
	}

	private String uniqueEmail() {
		return UUID.randomUUID() + "@test.example";
	}

	@Test
	void findByEmail_isCaseInsensitive() {
		// Behavior comes from migration h2/V3 (varchar_ignorecase), not from Java code
		String email = uniqueEmail();
		testEntityManager.persistAndFlush(newUser(email, Role.USER));

		assertThat(userRepository.findByEmail(email.toUpperCase())).isPresent();
	}

	@Test
	void existsByEmail_reflectsWhatIsStored() {
		String email = uniqueEmail();
		testEntityManager.persistAndFlush(newUser(email, Role.USER));

		assertThat(userRepository.existsByEmail(email)).isTrue();
		assertThat(userRepository.existsByEmail(uniqueEmail())).isFalse();
	}

	@Test
	void save_emailThatDiffersOnlyInCase_violatesUniqueConstraint() {
		String email = uniqueEmail();
		userRepository.saveAndFlush(newUser(email, Role.USER));

		assertThatThrownBy( () ->
				userRepository.saveAndFlush(newUser(email.toUpperCase(), Role.USER)))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void role_isStoredAndReadBackFromDatabase() {
		User saved = testEntityManager.persistFlushFind(
				newUser(uniqueEmail(), Role.ADMIN));

		testEntityManager.clear(); // forget the in-memory instance so the next find really reads the row

		assertThat(userRepository.findById(saved.getId()).orElseThrow().getRole())
				.isEqualTo(Role.ADMIN);
	}

	@Test
	void database_rejectsARoleOutsideTheCheckConstraint() {
		// Native SQL bypasses Hibernate, proving the constraint
		// ck_users_role exists in the DB itself
		User user = testEntityManager.persistAndFlush( newUser(uniqueEmail(), Role.USER) );

		assertThatThrownBy( () -> testEntityManager.getEntityManager()
				.createNativeQuery("update users set role = 'FAKE-ROLE' where id = :id")
				.setParameter("id", user.getId())
				.executeUpdate() ).isInstanceOf(PersistenceException.class);
	}


}
