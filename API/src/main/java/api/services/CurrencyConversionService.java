package api.services;

import java.math.BigDecimal;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;

import api.dtos.CurrencyConversionResultDto;

public interface CurrencyConversionService {
	
	@GetMapping("/currency-conversion")
	ResponseEntity<CurrencyConversionResultDto> getConversion(
			@RequestParam String from,
			@RequestParam String to,
			@RequestParam BigDecimal quantity,
			@RequestHeader("AUthorization") String authorizationHeader);
}
