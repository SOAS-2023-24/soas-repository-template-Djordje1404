package soas.crypto_conversion;

import java.math.BigDecimal;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import api.dtos.CryptoExchangeDto;
import api.dtos.CryptoWalletDto;
import api.dtos.CurrencyExchangeDto;
import api.dtos.CryptoConversionResultDto;
import api.feignProxies.CryptoExchangeProxy;
import api.feignProxies.CryptoWalletProxy;
import api.feignProxies.UsersProxy;
import api.services.CryptoConversionService;
import feign.FeignException;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryRegistry;

import util.exceptions.BadRequestException;
import util.exceptions.ForbiddenException;
import util.exceptions.UnauthorizedException;
import util.exceptions.NoDataFoundException;
import util.exceptions.ServiceUnavailableException;
import util.exceptions.ConflictException;

@RestController
public class CryptoConversionServiceImpl implements CryptoConversionService{

	@Autowired
	private CryptoExchangeProxy exchangeProxy;
	
	@Autowired
	private CryptoWalletProxy walletProxy;
	
	@Autowired
	private UsersProxy usersProxy;
	
	@Override
	public ResponseEntity<CryptoConversionResultDto> getConversion(String from,
																String to,
																BigDecimal quantity,
																String authorizationHeader) {
		
		if(from == null || from.isBlank() || to == null || to.isBlank() || quantity == null) {
			throw new BadRequestException("Parameters 'from', 'to' and 'quantity' are required.");
		}
		
		from = from.trim().toUpperCase();
		to = to.trim().toUpperCase();
		
		if(from.length() != 3 || to.length() != 3) {
			throw new BadRequestException("Crypto codes must contain exactly 3 letters.");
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
				throw new ForbiddenException("Only users with role USER can use crypto conversion.");
			}
			
			String userEmail = usersProxy.getCurrentUserEmail(authorizationHeader);
			
			if(userEmail == null || userEmail.isEmpty()) {
				throw new UnauthorizedException("Unable to identify current user.");
			}
			
			CryptoWalletDto wallet = walletProxy.getWalletByEmail(userEmail);
			if(wallet == null) {
				throw new NoDataFoundException("Crypto wallet not found for user.");
			}
			
			BigDecimal walletCryptoAmount = walletProxy.getUserCryptoAmount(userEmail, from);
	        if (walletCryptoAmount == null) {
	            throw new NoDataFoundException("Crypto amount not found for requested crypto currency.");
	        }
	        
	        if (walletCryptoAmount.compareTo(quantity) < 0) {
	            throw new ConflictException("User doesn't have enough amount in the wallet for exchanging.");
	        }
	        
	        ResponseEntity<CryptoExchangeDto> exchangeResponse = exchangeProxy.getExchange(from, to);
	        CryptoExchangeDto exchange = exchangeResponse.getBody();
	        
	        if(exchange == null || exchange.getExchangeValue() == null) {
	        	throw new ServiceUnavailableException("Crypto exchange service returned an invalid response.");
	        }
	        
	        BigDecimal totalExchanged = exchange.getExchangeValue().multiply(quantity);
	        
	        ResponseEntity<CryptoWalletDto> updatedWalletResponse =
	                walletProxy.updateWalletCurrency(userEmail, from, to, quantity, totalExchanged);

	        if (updatedWalletResponse == null || !updatedWalletResponse.getStatusCode().is2xxSuccessful()) {
	            throw new ServiceUnavailableException("Failed to update crypto wallet.");
	        }
	        
	        CryptoWalletDto updatedWallet = updatedWalletResponse.getBody();

	        if (updatedWallet == null) {
	            throw new ServiceUnavailableException("Crypto wallet service returned an invalid response.");
	        }
	        
	        String message = "Successfully exchanged " + from + ": " + quantity
	                + " for " + to + ": " + totalExchanged + ".";

	        CryptoConversionResultDto result = new CryptoConversionResultDto(updatedWallet, message);

	        return ResponseEntity.ok(result);
	        
		}catch(FeignException e) {
			throw mapFeignException(e);
		}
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
