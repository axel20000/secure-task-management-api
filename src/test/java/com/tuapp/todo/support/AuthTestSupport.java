package com.tuapp.todo.support;

import com.jayway.jsonpath.JsonPath;

import com.tuapp.todo.model.Role;
import com.tuapp.todo.model.User;
import com.tuapp.todo.repository.UserRepository;

import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;


/**
 * Shared helper for integration tests: creates users and talks to the real /auth endpoints.
 * Plain class (not a Spring bean); each test builds it with the beans it already has injected.
 */
public class AuthTestSupport {

	private static final String PASSWORD = "test-password-123";

	public record Tokens(String accessToken, String refreshToken) {}

	private final MockMvc mockMvc;

	private final UserRepository userRepository;

	private final PasswordEncoder passwordEncoder;

	public AuthTestSupport(MockMvc mockMvc, UserRepository userRepository, PasswordEncoder passwordEncoder) {
		this.mockMvc = mockMvc;
		this.userRepository = userRepository;
		this.passwordEncoder = passwordEncoder;
	}

	/**
	 * Creates a user with the given role and logs in through /auth/login.
	 * The email is random: the application context (and its in-memory H2) is shared
	 * between test classes, so every test creates its own data instead of
	 * depending on, or clashing with others.
	 * @param role
	 * @return Real access token
	 * @throws Exception
	 */
	public Tokens loginAs(Role role) throws Exception {
		String email = UUID.randomUUID() + "@test.example";

		User user = new User();
		user.setName("Test " + role);
		user.setEmail(email);
		user.setPassword(passwordEncoder.encode(PASSWORD));
		user.setRole(role);
		userRepository.save(user);

		String body = login(email, PASSWORD)
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();

		return tokensFrom(body);
	}

	private Tokens tokensFrom(String body) {
		return new Tokens(JsonPath.read(body, "$.token"), JsonPath.read(body, "$.refreshToken"));
	}

	/** Raw call, for tests that assert on the status (401, 400 ...). */
	public ResultActions refresh(String refreshToken) throws Exception {
		return mockMvc.perform(post("/auth/refresh")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"refreshToken\": \""+refreshToken+"\" }"));
	}

	/** Refresh expected to succeed: asserts 200 and returns the new pair. **/
	public Tokens refreshOk(String refreshToken) throws Exception {
		String body = refresh(refreshToken)
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();

		return tokensFrom(body);
	}

	public ResultActions logout(String refreshToken) throws Exception {
		return mockMvc.perform(post("/auth/logout")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"refreshToken\": \""+refreshToken+"\" }"));
	}

	public ResultActions register(String email, String name, String password) throws Exception {
		return registerRaw("{\"email\": \"%s\", \"name\": \"%s\", \"password\": \"%s\"}"
				.formatted(email, name, password));
	}

	/** For bodies the typed helper cannot express (extra fields, malformed json...) */
	public ResultActions registerRaw(String json) throws Exception {
		return mockMvc.perform(post("/auth/register")
						.contentType(MediaType.APPLICATION_JSON)
						.content(json));
	}

	public ResultActions login(String email, String password) throws Exception {
		return mockMvc.perform(post("/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"email\": \"%s\", \"password\": \"%s\"}".formatted(email, password)));
	}

}
