package com.tuapp.todo.security;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.web.SecurityFilterChain;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.util.Base64;

import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;


@Configuration
@EnableWebSecurity
// Enables @PreAuthorize / @PostAuthorize. Without it, those annotations are silently ignored
@EnableMethodSecurity
public class SecurityConfig {

    /**
     * This key isn't stored in code, it's in application.properties
     * It's value was defined with the output from: openssl rand -base64 32
     */
    @Value("${app.jwt.secret}")
    private String secret;

    /**
     * PasswordEncoder (BCrypt): compares the password from login against the hash in database.
     * @return
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /**
     * csrf deactivated: CSRF protects apps that use session cookies. Our API is stateless and uses a token in header, so it's not needed.
     * STATELESS: server doesn't create or stores sessions. Each request must have its token.
     * POST /auth/login, /auth/register, /auth/refresh, /auth/logout, /error and /h2-console/** are public. Everything else must be authenticated.
     * oauth2ResourceServer(jwt): tells Spring to read Authorization: Bearer <token> and validate it in every request.
     * frameOptions(sameOrigin): H2 console uses frames, without this the browser blocks it.
     * UPDATE: Added problemHandler parameter.
     * @param http
     * @param problemHandler Added with update to handle responses 401/403. @ProblemDetailSecurityHandler is a @Component and Spring injects it
     * @return
     * @throws Exception
     */
    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, ProblemDetailSecurityHandler problemHandler) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .headers(h -> h.frameOptions(f -> f.sameOrigin()))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.POST, "/auth/login").permitAll()
                        .requestMatchers(HttpMethod.POST, "/auth/register").permitAll()
                        // Public on purpose: the access token may already be expired when these 2 are called, so the credential is the refresh token itself.
                        .requestMatchers(HttpMethod.POST, "/auth/refresh").permitAll()
                        .requestMatchers(HttpMethod.POST, "/auth/logout").permitAll()

                        .requestMatchers("/error").permitAll()
                        .requestMatchers("/h2-console/**").permitAll()
                        .anyRequest().authenticated())
                // Method after adding 401/403 response handling. Explicit converter (roles claim -> ROLE_ authorities).
                // With the Boot properties described in jwtAuthenticationConverter method, this could be just jwt(Customizer.withDefaults()).
                .oauth2ResourceServer(oauth -> oauth.jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter()))
                        .authenticationEntryPoint(problemHandler).accessDeniedHandler(problemHandler) );
                // Method after adding Role handling:
                //.oauth2ResourceServer(oauth -> oauth.jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter())));
                // Default method before adding Role handling:
                //.oauth2ResourceServer(oauth -> oauth.jwt(Customizer.withDefaults()));
        return http.build();
    }

    /**
     * We use HS256, asymetric signature: the same secret key will sign and verify.
     * For HS256 the key must have at least 256 bits (32 bytes).
     * @return
     */
    private SecretKey secretKey() {
        //Decode base64 text to bytes, which is the format returned by openssl rand -base64 32
        return new SecretKeySpec(Base64.getDecoder().decode(secret), "HmacSHA256");
    }

    /**
     * JwtDecoder: Verifies token's signature. If anybody modifies the token, the signature will not match and responds 401.
     * @return
     */
    @Bean
    public JwtDecoder jwtDecoder() {
        return NimbusJwtDecoder.withSecretKey(secretKey()).macAlgorithm(MacAlgorithm.HS256).build();
    }

    /**
     * JwtEncoder: signs tokens. Used on login.
     * @return
     */
    @Bean public JwtEncoder jwtEncoder() {
        return new NimbusJwtEncoder(new ImmutableSecret<>(secretKey()));
    }

    /**
     * Maps JWT claims to Spring authorities. By default Spring only
     * reads the "scope"/"scp" claim (prefix SCOPE_); our tokens carry
     * the role in a custom "roles" claim, so we configure it
     * Prefix ROLE_ is the Spring Security convention
     * behind hasRole("ADMIN") == hasAuthority("ROLE_ADMIN")
     *
     * ALTERNATIVE (kept as a note, not used here): Spring Boot can do
     * the same mapping with properties, so this bean could be deleted:
     * spring.security.oauth2.resourceserver.jwt.authorities-claim-name=roles
     * spring.security.oauth2.resourceserver.jwt.authority-prefix=ROLE_
     * Together with .oauth2ResourceServer(oauth -> oauth.jwt(Customizer.withDefaults()))
     * in filterChain method.
     * Use one approach or the other, not both. I keep the explicit bean because it
     * shows what Spring does under the hood and keeps mapping visible in Java.
     * @return
     */
    @Bean
    public JwtAuthenticationConverter jwtAuthenticationConverter() {
       JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
       authorities.setAuthoritiesClaimName("roles");
       authorities.setAuthorityPrefix("ROLE_");

       JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
       converter.setJwtGrantedAuthoritiesConverter(authorities);
       return converter;
    }



}