package currencyConversion;

import java.math.BigDecimal;
import java.util.HashMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import api.dtos.BankAccountDto;
import api.dtos.CurrencyConversionDto;
import api.dtos.CurrencyConversionResultDto;
import api.dtos.CurrencyExchangeDto;
import api.feignProxies.BankAccountProxy;
import api.feignProxies.CurrencyExchangeProxy;
import api.feignProxies.UsersProxy;
import api.services.CurrencyConversionService;
import feign.FeignException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryRegistry;

import util.exceptions.BadRequestException;
import util.exceptions.NoDataFoundException;
import util.exceptions.ServiceUnavailableException;
import util.exceptions.UnauthorizedException;
import util.exceptions.ConflictException;
import util.exceptions.ForbiddenException;

@RestController
public class CurrencyConversionServiceImpl implements CurrencyConversionService {
	
	@Autowired
	private CurrencyExchangeProxy exchangeProxy;
	
	@Autowired
	private BankAccountProxy bankAccountProxy;
	
	@Autowired
	private UsersProxy usersProxy;
	
	
	@Override
	@CircuitBreaker(name = "cb", fallbackMethod = "fallback")
	public ResponseEntity<CurrencyConversionResultDto> getConversion( String from, String to, BigDecimal quantity, String authorizationHeader) {
		
		if(from == null || from.isBlank() || to == null || to.isBlank() || quantity == null) {
			throw new BadRequestException("Parameters 'from', 'to' and 'quantity' are required.");
		}
		
		from = from.trim().toUpperCase();
		to = to.trim().toUpperCase();
		
		if(from.length() != 3 || to.length() != 3) {
			throw new BadRequestException("Currency codes must contain exactly 3 letters.");
		}
		
		if(quantity.compareTo(BigDecimal.ZERO) <= 0) {
			throw new BadRequestException("Quantity must be greater than 0.");
		}
		
		try {
			String role = usersProxy.getCurrentUserRole(authorizationHeader);
			
			if(role == null || role.isBlank()) {
				throw new UnauthorizedException("Unauthorized user.");
			}
			
			if(!"USER".equals(role)) {
				throw new ForbiddenException("Only users with role USER can use currency conversion");
			}
			
			String userEmail = usersProxy.getCurrentUserEmail(authorizationHeader);
			
			if(userEmail == null || userEmail.isBlank()) {
				throw new UnauthorizedException("Unable to identify current user.");
			}
			
			BankAccountDto bankAccount = bankAccountProxy.getBankAccountByEmail(userEmail);
			if(bankAccount == null) {
				throw new NoDataFoundException("Bank account not found for user.");
			}
			
			BigDecimal accountCurrencyAmount = bankAccountProxy.getUserCurrencyAmount(userEmail, from);
			if(accountCurrencyAmount == null) {
				throw new NoDataFoundException("Currency amount not found for requested fiat currency");
			}
			
			if(accountCurrencyAmount.compareTo(quantity) < 0) {
				throw new ConflictException("User doesn't have enough amount in the bank account for exchanging.");
			}
			
			ResponseEntity<CurrencyExchangeDto> exchangeResponse = exchangeProxy.getExchange(from, to);
			CurrencyExchangeDto exchange = exchangeResponse.getBody();
			
			if(exchange == null || exchange.getExchangeValue() == null) {
				throw new ServiceUnavailableException("Currency exchange service returned an invalid response.");
			}
			
			BigDecimal totalExchanged = exchange.getExchangeValue().multiply(quantity);
			
			ResponseEntity<BankAccountDto> updatedBalancesResponse = bankAccountProxy.updateBalances(userEmail, from, to, quantity, totalExchanged);
			
			if(updatedBalancesResponse == null || !updatedBalancesResponse.getStatusCode().is2xxSuccessful()) {
				throw new ServiceUnavailableException("Failed to update bank account balances.");
			}
			
			BankAccountDto updatedBankAccount = updatedBalancesResponse.getBody();
			
			if(updatedBankAccount == null) {
				throw new ServiceUnavailableException("Bank account service returned an invalid response.");
			}
			
			String message = "Successfully exchanged " + from + ": " + quantity + " for " + to + ": " + totalExchanged + ".";
			
			CurrencyConversionResultDto result = new CurrencyConversionResultDto(updatedBankAccount, message);
			
			return ResponseEntity.ok(result);
			
		} catch(FeignException e) {
			throw mapFeignException(e);
		}
	}
	
	public ResponseEntity<CurrencyConversionResultDto> fallback(String from,
																String to,
																BigDecimal quantity,
																String authorizationHeader,
																Throwable ex) {
		if (ex instanceof BadRequestException) {
            throw (BadRequestException) ex;
        }

        if (ex instanceof UnauthorizedException) {
            throw (UnauthorizedException) ex;
        }

        if (ex instanceof ForbiddenException) {
            throw (ForbiddenException) ex;
        }

        if (ex instanceof NoDataFoundException) {
            throw (NoDataFoundException) ex;
        }

        if (ex instanceof ConflictException) {
            throw (ConflictException) ex;
        }
        
		throw new ServiceUnavailableException("Currency conversion service is currently unavailable.");
	}
	
	
	
	private RuntimeException mapFeignException(FeignException e) {
		switch (e.status()) {
		case 400:
			return new BadRequestException("Invalid request sent to dependent service.");
		case 401:
			return new UnauthorizedException("Unauthorized user.");
		case 403:
			return new ForbiddenException("You do not have access to this service.");
		case 404:
			return new NoDataFoundException("Requested resource was not found.");
		case 409:
			return new ConflictException("Request could not be completed because of a business rule conflict.");
		default:
			return new ServiceUnavailableException("Required service is currently unavailable.");
		}
	}
	
}
