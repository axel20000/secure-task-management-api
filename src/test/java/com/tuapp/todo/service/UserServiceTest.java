package com.tuapp.todo.service;


import com.tuapp.todo.dto.AdminUserResponseDTO;
import com.tuapp.todo.dto.RegisterRequestDTO;
import com.tuapp.todo.dto.UserResponseDTO;
import com.tuapp.todo.exception.EmailAlreadyExistsException;
import com.tuapp.todo.model.Role;
import com.tuapp.todo.model.User;
import com.tuapp.todo.repository.UserRepository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;


import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;


/**
 * Pure unit test: no Spring, no database. UserService is built with "new"
 * and its two collaborators are Mockito mocks, so only UserService's own logic is under test.
 */
@ExtendWith (MockitoExtension.class)
class UserServiceTest {

	@Mock
	private UserRepository userRepository;

	@Mock
	private PasswordEncoder passwordEncoder;

	private UserService userService;

	@BeforeEach
	void setUp() {
		userService = new UserService(userRepository, passwordEncoder);
	}

	private static RegisterRequestDTO registerRequest(String email, String name, String password) {
		RegisterRequestDTO dto = new RegisterRequestDTO();
		dto.setEmail(email);
		dto.setName(name);
		dto.setPassword(password);
		return dto;
	}

	private static User userWithId(long id, String email, Role role) {
		User user = new User();
		user.setId(id);
		user.setEmail(email);
		user.setRole(role);
		return user;
	}

	@Test
	void register_normalizesEmail_trimsName_andStoresOnlyTheHash() {
		when(passwordEncoder.encode("password123")).thenReturn("HASHED");
		when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
			User saved = invocation.getArgument(0);
			saved.setId(1L);
			return saved;
		});

		UserResponseDTO response = userService.register(
				registerRequest("  USER@Example.COM ", "  Ana ", "password123"));

		ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
		verify(userRepository).save(captor.capture());
		User saved = captor.getValue();
		assertThat(saved.getEmail()).isEqualTo("user@example.com");
		assertThat(saved.getName()).isEqualTo("Ana");
		assertThat(saved.getPassword()).isEqualTo("HASHED");
		assertThat(saved.getRole()).isEqualTo(Role.USER);

		assertThat(response.getEmail()).isEqualTo("user@example.com");
	}

	@Test
	void register_withExistingEmail_throwsAndNeverSavesNorHashes() {
		// The check runs on the normalized email,
		// so a differently-cased duplicate is detected too.
		when(userRepository.existsByEmail("user@example.com")).thenReturn(true);

		assertThatThrownBy(() -> userService.register(registerRequest("USER@example.com", "Ana", "password123")))
				.isInstanceOf(EmailAlreadyExistsException.class)
				.hasMessage("Email already registered");

		verify(userRepository, never()).save(any());
		verifyNoInteractions(passwordEncoder);
	}

	@Test
	void findByEmail_normalizesBeforeQuerying() {
		User user = userWithId(1L, "user@example.com", Role.USER);

		when(userRepository.findByEmail("user@example.com"))
				.thenReturn(Optional.of(user));

		Optional<User> found = userService.findByEmail("  USER@example.com");

		assertThat(found).containsSame(user);
	}

	@Test
	void findAll_mapsEveryUserKeepingItsRole() {
		when(userRepository.findAll())
				.thenReturn(List.of(
						userWithId(1L, "admin@example.com", Role.ADMIN),
						userWithId(2L, "user@example.com", Role.USER)
				));
		List<AdminUserResponseDTO> result = userService.findAll();

		assertThat(result).extracting(AdminUserResponseDTO::getRole)
				.containsExactly(Role.ADMIN, Role.USER);
	}

}
