package trade_service.implementation;

import java.math.BigDecimal;
import java.util.Set;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import api.dtos.BankAccountDto;
import api.dtos.CryptoWalletDto;
import api.dtos.CurrencyExchangeDto;
import api.dtos.TradeResultDto;
import api.feignProxies.BankAccountProxy;
import api.feignProxies.CryptoWalletProxy;
import api.feignProxies.CurrencyExchangeProxy;
import api.feignProxies.UsersProxy;
import api.services.TradeService;
import feign.FeignException;
import trade_service.model.TradeModel;
import trade_service.repository.TradeServiceRepository;
import util.exceptions.BadRequestException;
import util.exceptions.ConflictException;
import util.exceptions.ForbiddenException;
import util.exceptions.NoDataFoundException;
import util.exceptions.ServiceUnavailableException;
import util.exceptions.UnauthorizedException;

@RestController
public class TradeServiceImpl implements TradeService{

	@Autowired
	private TradeServiceRepository repository;
	
	@Autowired
	private UsersProxy usersProxy;
	
	@Autowired
	private BankAccountProxy bankAccountProxy;
	
	@Autowired
	private CryptoWalletProxy cryptoWalletProxy;
	
	@Autowired
	private CurrencyExchangeProxy currencyExchangeProxy;
	
	private static final Set<String> ALLOWED_FIAT = Set.of("EUR", "USD", "GBP", "CHF", "RSD");
	private static final Set<String> ALLOWED_CRYPTO = Set.of("BTC", "ETH", "LTC");
	
	@Override
	public ResponseEntity<TradeResultDto> tradeCurrencies(String from, 
			String to, 
			BigDecimal quantity,
			String authorizationHeader) {
		
		if(from == null || from.isBlank() || to == null || to.isBlank() || quantity == null) {
			throw new BadRequestException("Parameters 'from', 'to' and 'quantity' are required.");
		}
		
		if(authorizationHeader == null || authorizationHeader.isBlank()) {
			throw new UnauthorizedException("Authorization header is required.");
		}
		
		from = from.trim().toUpperCase();
		to = to.trim().toUpperCase();
		
		if(from.length() != 3 || to.length() != 3) {
			throw new BadRequestException("Currency codes must contain exactly 3 letters.");
		}
		
		if(quantity.compareTo(BigDecimal.ZERO) <= 0) {
			throw new BadRequestException("Quantity must be greater than 0.");
		}
		
		if(!ALLOWED_FIAT.contains(from) && !ALLOWED_CRYPTO.contains(from)) {
			throw new BadRequestException("Unsupported 'from' currency: " + from + ".");
		}
		
		if(!ALLOWED_FIAT.contains(to) && !ALLOWED_CRYPTO.contains(to)) {
			throw new BadRequestException("Unsupported 'to' currency: " + to + ".");
		}
		
		boolean fromIsFiat = isFiat(from);
		boolean toIsFiat = isFiat(to);
		boolean fromIsCrypto = isCrypto(from);
		boolean toIsCrypto = isCrypto(to);
		
		if((fromIsFiat && toIsFiat) || (fromIsCrypto && toIsCrypto)) {
			throw new BadRequestException("One currency must be fiat and the other must be crypto.");
		}
		
		try {
			String role = usersProxy.getCurrentUserRole(authorizationHeader);
			
			if(role == null || role.isBlank()) {
				throw new UnauthorizedException("Unauthorized user.");
			}
			
			if(!"USER".equals(role)) {
				throw new ForbiddenException("Only users with role USER can use trade service.");
			}
			
			String userEmail = usersProxy.getCurrentUserEmail(authorizationHeader);
			
			if(userEmail == null || userEmail.isBlank()) {
				throw new UnauthorizedException("Unable to identify current user.");
			}
			
			if(fromIsFiat && toIsCrypto) {
				return handleFiatToCrypto(userEmail, from, to, quantity);
			}
			
			if(fromIsCrypto && toIsFiat) {
				return handleCryptoToFiat(userEmail, from, to, quantity);
			}
			
			throw new BadRequestException("Invalid trade request.");
			
		}catch(FeignException e) {
			throw mapFeignException(e);
		}
	}
	
	private ResponseEntity<TradeResultDto> handleFiatToCrypto(String userEmail, String from, String to,
			BigDecimal quantity) {
		
		BigDecimal accountAmount = bankAccountProxy.getUserCurrencyAmount(userEmail, from);
		
		if(accountAmount == null) {
			throw new NoDataFoundException("Fiat balance not found for currency " + from + ".");
		}
		
		if(accountAmount.compareTo(quantity) < 0) {
			throw new ConflictException("User doesn't have enough amount in the bank account for exchanging.");
		}
		
		BigDecimal cryptoQuantity;
		
		if(isBaseFiat(from)) {
			BigDecimal directRate = getTradeRate(from, to);
			cryptoQuantity = directRate.multiply(quantity);
		} else {
			String baseFiat = resolveBaseFiatForFiatToCrypto(to);
			
			BigDecimal fiatToBaseRate = getFiatExchangeValue(from, baseFiat);
			BigDecimal baseAmount = fiatToBaseRate.multiply(quantity);
			
			BigDecimal baseToCryptoRate = getTradeRate(baseFiat, to);
			cryptoQuantity = baseToCryptoRate.multiply(baseAmount);
		}
		
		ResponseEntity<BankAccountDto> debitAccountResponse = bankAccountProxy.updateBalances(userEmail, from, null, quantity, null);
		
		if(debitAccountResponse == null || !debitAccountResponse.getStatusCode().is2xxSuccessful()) {
			throw new ServiceUnavailableException("Failed to update bank account.");
		}
		
		ResponseEntity<CryptoWalletDto> creditWalletResponse = cryptoWalletProxy.updateWalletCurrency(userEmail, null, to, null, cryptoQuantity);
		
		if(creditWalletResponse == null || !creditWalletResponse.getStatusCode().is2xxSuccessful()) {
			throw new ServiceUnavailableException("Failed to update crypto wallet.");
		}
		
		CryptoWalletDto updatedWallet = creditWalletResponse.getBody();
		
		if(updatedWallet == null) {
			throw new ServiceUnavailableException("Crypto wallet service returned an invalid response.");
		}
		
		String message = "Successfully exchanged " 
				+ from + ": " + formatDecimal(quantity) 
				+ " for " + to + ": " + formatDecimal(cryptoQuantity) + ".";
		
		TradeResultDto result = new TradeResultDto(null, updatedWallet, message);
		
		return ResponseEntity.ok(result);
	}
	
	private ResponseEntity<TradeResultDto> handleCryptoToFiat(String userEmail, String from, String to,
			BigDecimal quantity) {
		
		BigDecimal walletAmount = cryptoWalletProxy.getUserCryptoAmount(userEmail, from);
		
		if(walletAmount == null) {
			throw new NoDataFoundException("Crypto balance not found for currency " + from + ".");
		}
		
		if(walletAmount.compareTo(quantity) < 0) {
			throw new ConflictException("User doesn't have enough amount in the wallet for exchanging.");
		}
		
		BigDecimal fiatAmount;
		
		if(isBaseFiat(to)) {
			BigDecimal directRate = getTradeRate(from, to);
			fiatAmount = directRate.multiply(quantity);
		} else {
			String baseFiat = resolveBaseFiatForCryptoToFiat(from);
			
			BigDecimal cryptoToBaseRate = getTradeRate(from, baseFiat);
			BigDecimal baseAmount = cryptoToBaseRate.multiply(quantity);
			
			BigDecimal baseToTargetRate = getFiatExchangeValue(baseFiat, to);
			fiatAmount = baseToTargetRate.multiply(baseAmount);
		}
		
		ResponseEntity<CryptoWalletDto> debitWalletResponse = cryptoWalletProxy.updateWalletCurrency(userEmail, from, null, quantity, null);
		
		if(debitWalletResponse == null || !debitWalletResponse.getStatusCode().is2xxSuccessful()) {
			throw new ServiceUnavailableException("Failed to update crypto wallet.");
		}
		
		ResponseEntity<BankAccountDto> creditAccountResponse = bankAccountProxy.updateBalances(userEmail, null, to, null, fiatAmount);
		
		if(creditAccountResponse == null || !creditAccountResponse.getStatusCode().is2xxSuccessful()) {
			throw new ServiceUnavailableException("Failed to update bank account.");
		}
		
		BankAccountDto updatedBankAccount = creditAccountResponse.getBody();
		
		if(updatedBankAccount == null) {
			throw new ServiceUnavailableException("Bank account service returned an invalid response.");
		}
		
		String message = "Successfully exchanged " 
				+ from + ": " + formatDecimal(quantity) 
				+ " for " + to + ": " + formatDecimal(fiatAmount) + ".";
		
		TradeResultDto result = new TradeResultDto(updatedBankAccount, null, message);
		
		return ResponseEntity.ok(result);
	}

	private BigDecimal getFiatExchangeValue(String from, String to) {
		ResponseEntity<CurrencyExchangeDto> exchangeResponse = currencyExchangeProxy.getExchange(from, to);
		CurrencyExchangeDto exchange = exchangeResponse.getBody();
		
		if(exchange == null || exchange.getExchangeValue() == null) {
			throw new ServiceUnavailableException("Currency exchange service returned an invalid response.");
		}
		
		return exchange.getExchangeValue();
	}

	private String resolveBaseFiatForFiatToCrypto(String cryptoTo) {
		
		if(repository.findByFromAndToIgnoreCase("EUR", cryptoTo) != null) {
			return "EUR";
		}
		
		if(repository.findByFromAndToIgnoreCase("USD", cryptoTo) != null) {
			return "USD";
		}
		
		throw new NoDataFoundException("No supported base fiat currency found for buying " + cryptoTo + ".");
	}

	private String resolveBaseFiatForCryptoToFiat(String cryptoFrom) {
		if(repository.findByFromAndToIgnoreCase(cryptoFrom, "EUR") != null) {
			return "EUR";
		}
		
		if(repository.findByFromAndToIgnoreCase(cryptoFrom, "USD") != null) {
			return "USD";
		}
		
		throw new NoDataFoundException("No supported base fiat currency found for selling " + cryptoFrom + ".");
	}

	private BigDecimal getTradeRate(String from, String to) {
		TradeModel trade = repository.findByFromAndToIgnoreCase(from, to);
		
		if(trade == null || trade.getConversion() == null) {
			throw new NoDataFoundException("Trade rate was not found for " + from + " -> " + to + ".");
		}
		
		return trade.getConversion();
	}

	
	
	private boolean isFiat(String currency) {
		return ALLOWED_FIAT.contains(currency);
	}
	
	private boolean isCrypto(String currency) {
		return ALLOWED_CRYPTO.contains(currency);
	}
	
	private boolean isBaseFiat(String currency) {
		return "EUR".equals(currency) || "USD".equals(currency);
	}
	
	private String formatDecimal(BigDecimal value) {
	    return value.stripTrailingZeros().toPlainString();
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
