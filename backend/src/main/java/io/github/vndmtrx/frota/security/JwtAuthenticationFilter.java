package io.github.vndmtrx.frota.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

	public static final String AUTH_EXCEPTION_ATTR = "frota.auth.exception";

	private final JwtTokenService jwtTokenService;
	private final AuthenticationEntryPoint authenticationEntryPoint;

	public JwtAuthenticationFilter(
			JwtTokenService jwtTokenService,
			AuthenticationEntryPoint authenticationEntryPoint
	) {
		this.jwtTokenService = jwtTokenService;
		this.authenticationEntryPoint = authenticationEntryPoint;
	}

	@Override
	protected void doFilterInternal(
			HttpServletRequest request,
			HttpServletResponse response,
			FilterChain filterChain
	) throws ServletException, IOException {
		String header = request.getHeader(HttpHeaders.AUTHORIZATION);
		if (header == null || !header.startsWith("Bearer ")) {
			filterChain.doFilter(request, response);
			return;
		}

		String token = header.substring(7).trim();
		try {
			AuthenticatedUser user = jwtTokenService.parseAndValidate(token);
			var authorities = user.papeis().stream()
					.map(SimpleGrantedAuthority::new)
					.toList();
			var auth = new UsernamePasswordAuthenticationToken(user, null, authorities);
			SecurityContextHolder.getContext().setAuthentication(auth);
			filterChain.doFilter(request, response);
		} catch (AuthException ex) {
			SecurityContextHolder.clearContext();
			request.setAttribute(AUTH_EXCEPTION_ATTR, ex);
			authenticationEntryPoint.commence(
					request,
					response,
					new org.springframework.security.authentication.InsufficientAuthenticationException(ex.getMessage(), ex)
			);
		}
	}
}
