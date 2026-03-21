package apiGateway.authentication;

import java.util.ArrayList;
import java.util.List;
//import util.exceptions.ExceptionModel;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.core.userdetails.MapReactiveUserDetailsService;
import org.springframework.security.core.userdetails.ReactiveUserDetailsService;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ServerWebExchange;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import api.dtos.UserDto;
import reactor.core.publisher.Mono;

@Configuration
@EnableWebFluxSecurity //za custom autentikaciju
public class ApiGatewayAuthentication {

	@Bean
	SecurityWebFilterChain filterChain(ServerHttpSecurity http) {
		http.
		csrf(csrf -> csrf.disable())
		.authorizeExchange(exchange -> exchange
				.pathMatchers("/currency-exchange").hasAnyRole("OWNER", "ADMIN", "USER")
				.pathMatchers("/crypto-exchange").hasAnyRole("OWNER", "ADMIN", "USER")
				.pathMatchers("/currency-conversion").hasRole("USER")
				.pathMatchers("/crypto-conversion").hasRole("USER")
				.pathMatchers(HttpMethod.DELETE, "/users/**").hasRole("OWNER")
				.pathMatchers("/users/**").hasAnyRole("ADMIN", "OWNER")
				.pathMatchers("/bank-accounts/**").hasAnyRole("ADMIN")
	            .pathMatchers("/bank-account/user").hasRole("USER")
	            .pathMatchers("/bank-account/{email}/{from}").hasAnyRole("ADMIN")
	            .pathMatchers("/bank-account/account/**").hasAnyRole("ADMIN")
	            .pathMatchers("/crypto-wallet/**").hasAnyRole("ADMIN")
				.pathMatchers("/wallet/user").hasRole("USER")
				.pathMatchers(HttpMethod.POST).hasRole("ADMIN")
				.pathMatchers("/trade-service").hasRole("USER")
				.anyExchange().authenticated())
			.httpBasic(httpBasic -> httpBasic
			    .authenticationEntryPoint((exchange, ex) ->
			        writeErrorResponse(exchange, HttpStatus.UNAUTHORIZED, "Unauthorized user."))
			)
			.exceptionHandling(exceptionHandling -> exceptionHandling
			    .accessDeniedHandler((exchange, ex) ->
			        writeErrorResponse(exchange, HttpStatus.FORBIDDEN, "You do not have access to this service."))
			);
		
		return http.build();
	}
	
//	@Bean
//	MapReactiveUserDetailsService userDetailsService(BCryptPasswordEncoder encoder){
//		
//		//Obratiti paznju na URL prilikom dokerizacije (nije validan za Docker)
//		//van dokera vrednost je localhost:8770/users
//		//u dokeru vrednost mora biti users-service:8770/users
//		
//		
//		//izmenjeno - koristi se /internal/users endpoint, obratiti paznju kada se bude kreirao doker.
//		ResponseEntity<List<UserDto>> response = new RestTemplate()
//				.exchange("http://localhost:8770/internal/users", HttpMethod.GET, null,
//						new ParameterizedTypeReference<List<UserDto>> () {});
//		
////		ResponseEntity<List<UserDto>> response = new RestTemplate()
////				.exchange("http://localhost:8770/users", HttpMethod.GET, null,
////						new ParameterizedTypeReference<List<UserDto>> () {});
//
//		//		ResponseEntity<List<UserDto>> response = new RestTemplate()
////				.exchange("http:users-service:8770/users", HttpMethod.GET, null,
////						new ParameterizedTypeReference<List<UserDto>> () {});
//		
//		List<UserDetails> users = new ArrayList<UserDetails>();
//		for(UserDto dto: response.getBody()) {
//			users.add(
//					User.withUsername(dto.getEmail())
//					.password(encoder.encode(dto.getPassword())) //.password(dto.getPassword())
//					.roles(dto.getRole())
//					.build()
//					);
//		}
//		return new MapReactiveUserDetailsService(users);
//	}
	
	@Bean
	public ReactiveUserDetailsService userDetailsService(BCryptPasswordEncoder encoder) {
	    return username -> {
	        try {
	            ResponseEntity<UserDto> response = new RestTemplate().exchange(
	                    "http://localhost:8770/internal/users/by-email/{email}",
	                    HttpMethod.GET,
	                    null,
	                    UserDto.class,
	                    username
	            );

	            UserDto dto = response.getBody();

	            if (dto == null) {
	                return Mono.empty();
	            }

	            UserDetails user = User.withUsername(dto.getEmail())
	                    .password(encoder.encode(dto.getPassword()))
	                    .roles(dto.getRole())
	                    .build();

	            return Mono.just(user);

	        } catch (Exception e) {
	            return Mono.empty();
	        }
	    };
	}
	
	@Bean
	BCryptPasswordEncoder getEncoder() {
		return new BCryptPasswordEncoder();
	}
	
	private Mono<Void> writeErrorResponse(ServerWebExchange exchange, HttpStatus status, String message) {
	    exchange.getResponse().setStatusCode(status);
	    exchange.getResponse().getHeaders().setContentType(MediaType.APPLICATION_JSON);

	    String json = "{\"status\":\"" + status + "\",\"message\":\"" + message + "\"}";
	    DataBuffer buffer = exchange.getResponse().bufferFactory().wrap(json.getBytes());

	    return exchange.getResponse().writeWith(Mono.just(buffer));
	}
}
