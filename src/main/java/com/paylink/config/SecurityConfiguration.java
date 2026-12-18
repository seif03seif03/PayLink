package com.paylink.config;

import java.nio.charset.StandardCharsets;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfiguration {

	@Bean
	SecurityFilterChain applicationSecurity(HttpSecurity http, JwtDecoder jwtDecoder) throws Exception {
		JwtGrantedAuthoritiesConverter authoritiesConverter = new JwtGrantedAuthoritiesConverter();
		authoritiesConverter.setAuthoritiesClaimName("roles");
		authoritiesConverter.setAuthorityPrefix("ROLE_");
		JwtAuthenticationConverter authenticationConverter = new JwtAuthenticationConverter();
		authenticationConverter.setJwtGrantedAuthoritiesConverter(authoritiesConverter);
		return http
				.csrf(csrf -> csrf.disable())
				.authorizeHttpRequests(authorize -> authorize
						.requestMatchers("/api/admin/**").hasRole("ADMIN")
						.requestMatchers("/api/support/**").hasRole("SUPPORT")
						.requestMatchers("/api/accounts/me/**").hasAnyRole("CUSTOMER", "AGENT")
						.requestMatchers("/api/payments/wallet/agent-cash").hasRole("AGENT")
						.requestMatchers("/api/payments/**").hasAnyRole("CUSTOMER", "AGENT")
						.anyRequest().permitAll())
				.sessionManagement(session -> session
						.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.oauth2ResourceServer(resourceServer -> resourceServer.jwt(jwt -> jwt
						.decoder(jwtDecoder)
						.jwtAuthenticationConverter(authenticationConverter)))
				.build();
	}

	@Bean
	@ConditionalOnMissingBean(JwtDecoder.class)
	JwtDecoder applicationJwtDecoder(@Value("${paylink.security.jwt-secret:}") String secret) {
		if (secret.getBytes(StandardCharsets.UTF_8).length < 32) {
			return token -> {
				throw new JwtException("JWT verification secret is not configured");
			};
		}
		SecretKeySpec signingKey = new SecretKeySpec(
				secret.getBytes(StandardCharsets.UTF_8),
				"HmacSHA256");
		return NimbusJwtDecoder.withSecretKey(signingKey)
				.macAlgorithm(MacAlgorithm.HS256)
				.build();
	}
}
