package com.tuapp.todo.repository;


import com.tuapp.todo.model.Role;
import com.tuapp.todo.model.User;
import com.tuapp.todo.model.Task;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;

import java.util.UUID;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;


/**
 * Slice test: only JPA + Flyway + the database are started (no web layer, no security)
 * Flyway really runs migrations and Hibernate validates the entities against them (ddl-auto=validate)
 * Each test runs inside a transaction that is rolled back at the end, so tests don't leak data.
 * replace = NONE: use the application's own H2 datasource instead of letting Spring swap in another one
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class TaskRepositoryTest {

	@Autowired
	private TaskRepository taskRepository;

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

	private Task persistTask(User owner, String title) {
		Task task = new Task();
		task.setUser(owner);
		task.setTitle(title);
		task.setDescription("description");

		return testEntityManager.persistAndFlush(task);
	}

	@Test
	void findByUserId_returnsOnlyThatUsersTasks() {
		User ana = persistUser();
		User luis = persistUser();
		persistTask(ana, "ana 1");
		persistTask(ana, "ana 2");
		persistTask(luis, "luis 1");

		List<Task> result = taskRepository.findByUserId(ana.getId());

		assertThat(result).extracting(Task::getTitle)
				.containsExactlyInAnyOrder("ana 1", "ana 2");
	}

	@Test
	void findByIdAndUserId_doesNotReturnAnotherUsersTask() {
		User ana = persistUser();
		User luis = persistUser();
		Task anasTask = persistTask(ana, "ana 1");

		assertThat( taskRepository.findByIdAndUserId(anasTask.getId(), ana.getId()) )
				.isPresent();
		assertThat( taskRepository.findByIdAndUserId(anasTask.getId(), luis.getId()) )
				.isEmpty();
	}


}
