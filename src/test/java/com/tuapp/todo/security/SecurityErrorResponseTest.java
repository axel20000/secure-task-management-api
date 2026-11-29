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
import org.springframework.http.MediaType;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.startsWith;


/**
 * 401/403 are produced by the security filter chain, before the controller advice can see them.
 * These tests check that they still use the same body format as the rest of the API (RFC 9457).
 *
 * Integration test: full application context + MockMvc (no real HTTP server,
 * but the whole Spring Security filter chain runs). Tokens come from the real /auth/login,
 * so the "roles" claim, the JwtAuthenticationConverter and @PreAuthorize are all exercised together.
 */
@SpringBootTest
@AutoConfigureMockMvc
class SecurityErrorResponseTest {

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
	void withoutToken_returns401AsProblemDetail() throws Exception {
		mockMvc.perform( get("/admin/users") )
				.andExpect( status().isUnauthorized() )
				.andExpect( content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON) )
				.andExpect( jsonPath("$.status").value(401) )
				.andExpect( jsonPath("$.title").value("Unauthorized") )
				.andExpect( jsonPath("$.instance").value("/admin/users") )
				// RFC 6750 section 3: a 401 must still tell the client which scheme to use
				.andExpect( header().string("WWW-Authenticate", startsWith("Bearer")) );
	}

	@Test
	void withInvalidToken_returns401AsProblemDetail_withoutLeakingTheReason() throws Exception {
		mockMvc.perform( get("/admin/users").header("Authorization", "Bearer not-a-real-jwt") )
				.andExpect( status().isUnauthorized() )
				.andExpect( content().contentTypeCompatibleWith(
						MediaType.APPLICATION_PROBLEM_JSON) )
				.andExpect( jsonPath("$.status").value(401) )
				// the standard place for the reason is the header (RFC 6750 section 3.1)...
				.andExpect( header().string("WWW-Authenticate", containsString("invalid_token")) )
				// ...the body stays generic
				.andExpect( jsonPath("$.detail").value("Authentication is required to access this resource") );
	}

	@Test
	void asUser_onAdminEndpoint_returns403AsProblemDetail() throws Exception {
		String token = auth.loginAs(Role.USER).accessToken();

		mockMvc.perform( get("/admin/users").header("Authorization", "Bearer " + token) )
				.andExpect( status().isForbidden() )
				.andExpect( content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON) )
				.andExpect( jsonPath("$.status").value(403) )
				.andExpect( jsonPath("$.title").value("Forbidden") )
				.andExpect( jsonPath("$.instance").value("/admin/users") );
	}

}
