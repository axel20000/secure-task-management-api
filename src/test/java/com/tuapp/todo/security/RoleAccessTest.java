package com.tuapp.todo.security;


import com.tuapp.todo.model.Role;
import com.tuapp.todo.repository.UserRepository;
import com.tuapp.todo.support.AuthTestSupport;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;


import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Integration test: full application context + MockMvc (no real HTTP server,
 * but the whole Spring Security filter chain runs). Tokens come from the real /auth/login,
 * so the "roles" claim, the JwtAuthenticationConverter and @PreAuthorize are all exercised together.
 */
@SpringBootTest
@AutoConfigureMockMvc
class RoleAccessTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private PasswordEncoder passwordEncoder;


	private AuthTestSupport auth;

	@BeforeEach
	void setUp() {
		auth = new AuthTestSupport(mockMvc, userRepository, passwordEncoder);
	}



	@Test
	void adminEndpoint_withoutToken_returns401() throws Exception {
		mockMvc.perform(get("/admin/users"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void adminEndpoint_asUser_returns403() throws Exception {
		String token = auth.loginAs(Role.USER).accessToken();

		mockMvc.perform(get("/admin/users")
						.header("Authorization", "Bearer " + token))
				.andExpect(status().isForbidden());
	}

	@Test
	void adminEndpoint_asAdmin_returns200() throws Exception {
		String token = auth.loginAs(Role.ADMIN).accessToken();

		mockMvc.perform(get("/admin/users")
						.header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].role").exists());
	}

	@Test
	void tasksEndpoint_asUser_returns200() throws Exception {
		String token = auth.loginAs(Role.USER).accessToken();

		mockMvc.perform(get("/tasks")
						.header("Authorization", "Bearer " + token))
				.andExpect(status().isOk());
	}

}
