package com.tuapp.todo.auth;


import com.jayway.jsonpath.JsonPath;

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

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.hamcrest.Matchers.containsInAnyOrder;

/**
 * Not @Transactional and uses random emails. Same reasons as RefreshTokenFlowTest.
 */
@SpringBootTest
@AutoConfigureMockMvc
class RegistrationTest {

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



	private static String randomEmail() {
		return UUID.randomUUID() + "@test.example";
	}

	@Test
	void register_withValidData_returns201WithoutPasswordNorRole() throws Exception {
		String email = randomEmail();
		String userName = "New User";

		auth.register(email, userName, "password123")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").exists())
				.andExpect(jsonPath("$.email").value(email))
				.andExpect(jsonPath("$.name").value(userName))
				// The public response must never leak the hash or internal fields
				.andExpect(jsonPath("$.password").doesNotExist())
				.andExpect(jsonPath("$.role").doesNotExist());
	}

	@Test
	void register_normalizesEmailToLowerCase() throws Exception {
		String lower = randomEmail();

		auth.register(lower.toUpperCase(), "Mixed Case", "password123")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.email").value(lower));
	}

	@Test
	void register_thenLogin_works() throws Exception {
		String email = randomEmail();

		auth.register(email, "Login After", "password123")
				.andExpect(status().isCreated());

		auth.login(email, "password123")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.token").isNotEmpty());
	}

	@Test
	void register_duplicateEmail_returns409() throws Exception {
		String email = randomEmail();

		auth.register(email, "First User", "password123")
				.andExpect(status().isCreated());

		auth.register(email, "Duplicate User", "password")
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.detail").value("Email already registered"));
	}

	@Test
	void register_duplicateEmailWithDifferentCase_returns409() throws Exception {
		String email = randomEmail();

		auth.register(email.toLowerCase(), "First User", "password123")
				.andExpect(status().isCreated());

		auth.register(email.toUpperCase(), "Duplicate User with different Case", "password")
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.detail").value("Email already registered"));
	}

	@Test
	void register_withInvalidData_returns400ListingEveryFieldError() throws Exception {
		auth.register("not-an-email", "", "short")
				.andExpect(status().isBadRequest())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.detail").value("Validation failed"))
				.andExpect(jsonPath("$.errors[*].field").value(containsInAnyOrder("email", "name", "password")));
	}

	/**@Test
	void register_withPasswordLongerThan72_returns400() throws Exception {
		// BCrypt cannot handle more than 72 bytes (Spring Security's encoder throws),
		// so the limit has to be rejected up front as 400 instead of surfacing as a 500
		auth.register(randomEmail(), "Long password", "a".repeat(73))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors[0].field").value("password"));
	}*/
	@Test
	void register_withPasswordOfExactly36Characters_returns201() throws Exception {
		auth.register(randomEmail(), "Max length", "ñ".repeat(36))
				.andExpect(status().isCreated());
	}

	@Test
	void register_withPasswordOver36Characters_returns400WithMessage() throws Exception {
		auth.register(randomEmail(), "Too long", "a".repeat(37))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors[0].field").value("password"))
				.andExpect(jsonPath("$.errors[0].message").value("Password can't be longer than 36 characters"));
	}

	@Test
	void register_ignoresRoleSentByClient() throws Exception {
		String email = randomEmail();

		auth.registerRaw("""
				{"email": "%s", "name": "Sneaky", "password": "password123", "role": "ADMIN"}
				""".formatted(email))
				.andExpect(status().isCreated());

		String body = auth.login(email, "password123")
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		String token = JsonPath.read(body, "$.token");

		mockMvc.perform(get("/admin/users").header("Authorization", "Bearer " + token))
				.andExpect(status().isForbidden());
	}

}
