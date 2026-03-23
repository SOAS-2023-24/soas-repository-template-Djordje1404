package bankAccount.implementation;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import api.dtos.BankAccountDto;
import api.dtos.FiatBalanceDto;
import api.dtos.UpdateEmailDto;
import api.feignProxies.UsersProxy;
import api.services.BankAccountService;
import bankAccount.model.BankAccountModel;
import bankAccount.model.FiatBalanceModel;
import bankAccount.repository.BankAccountRepository;

import util.exceptions.ConflictException;
import util.exceptions.NoDataFoundException;
import util.exceptions.ForbiddenException;
import util.exceptions.UnauthorizedException;
import util.exceptions.BadRequestException;

@RestController
public class BankAccountServiceImpl implements BankAccountService{

	private final BankAccountRepository repository;
	private final UsersProxy usersProxy;
	
	private static final List<String> ALLOWED_CURRENCIES = List.of("EUR", "USD", "GBP", "CHF", "RSD");
	
	@Autowired
	public BankAccountServiceImpl(BankAccountRepository repository, UsersProxy usersProxy) {
		this.repository = repository;
		this.usersProxy = usersProxy;
	}
	
	@Override
	public ResponseEntity<List<BankAccountDto>> getAllAccounts(@RequestHeader("Authorization") String authorizationHeader) {
		
		String role = validateUserAndGetRole(authorizationHeader);
				
		if("OWNER".equals(role)) {
			throw new ForbiddenException("OWNER is not allowed to access BankAccount service.");
		}
		
		if(!"ADMIN".equals(role)) {
			throw new ForbiddenException("Only ADMIN can access all bank accounts.");
		}
		
		List<BankAccountModel> models = repository.findAll();
		
		if(models.isEmpty()) {
			throw new NoDataFoundException("No bank accounts found.");
		}
		
        List<BankAccountDto> dtos = models.stream().map(this::convertToDto).collect(Collectors.toList());
        
        return ResponseEntity.ok(dtos);
	}
	
	@Override
	public BankAccountDto getBankAccountByEmail(String email) {
		BankAccountModel bankAccount = repository.findByEmail(email);
        if (bankAccount == null) {
            throw new NoDataFoundException("Bank account for email " + email + " was not found.");
        }
        return convertToDto(bankAccount);
	}
	
	@Override
	public BankAccountDto getBankAccountForUser(@RequestHeader("Authorization") String authorizationHeader){
				
		String role = validateUserAndGetRole(authorizationHeader);
		String currentUserEmail = usersProxy.getCurrentUserEmail(authorizationHeader);
		
		if("OWNER".equals(role)) {
			throw new ForbiddenException("OWNER is not allowed to access BankAccount service.");
		}
		
		if(!"USER".equals(role)) {
			throw new ForbiddenException("Only USER can access their own bank account through this endpoint.");
		}
		
		BankAccountModel bankAccount = repository.findByEmail(currentUserEmail);
		if(bankAccount == null) {
			throw new NoDataFoundException("Bank account for email " + currentUserEmail + " was not found.");
		}
		
		return convertToDto(bankAccount);
	}	
	
	@Override
	public ResponseEntity<?> createBankAccount(@RequestBody BankAccountDto dto, @RequestHeader("Authorization") String authorizationHeader) {
				
		String role = validateUserAndGetRole(authorizationHeader);
		
		if("OWNER".equals(role)) {
			throw new ForbiddenException("OWNER is not allowed to access BankAccount service.");
		}
		
		if(!"ADMIN".equals(role)) {
			throw new ForbiddenException("Only ADMIN can create bank accounts.");
		}
		
		if(dto.getEmail() == null || dto.getEmail().isBlank()) {
			throw new BadRequestException("Email must not be empty.");
		}
		
		Boolean userExists = usersProxy.getUser(dto.getEmail());
		if(userExists == null || !userExists) {
			throw new BadRequestException("A user with email " + dto.getEmail() + " does not exist.");
		}
		
		String userRole = usersProxy.getUsersRole(dto.getEmail());
		if(userRole == null || !"USER".equals(userRole)) {
			throw new BadRequestException("Bank account can only be created for users with role USER.");
		}
		
		BankAccountModel existingAccount = repository.findByEmail(dto.getEmail());
		if(existingAccount != null) {
			throw new ConflictException("A bank account for the user with email " + dto.getEmail() + " already exists.");
		}
		
		BankAccountModel bankAccount = new BankAccountModel(dto.getEmail());
		List<FiatBalanceModel> initialBalances = createInitialBalances(bankAccount);
		bankAccount.setFiatBalances(initialBalances);
		
		repository.save(bankAccount);
		
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(Collections.singletonMap("message", 
						"A bank account was created successfully for the user: " + dto.getEmail()));
		
	}	
	
	@Override
	public ResponseEntity<Void> createBankAccountInternal(@RequestBody BankAccountDto dto) {
		
		if(dto.getEmail() == null || dto.getEmail().isBlank()) {
			throw new BadRequestException("Email must not be empty.");
		}
		
		Boolean userExists = usersProxy.getUser(dto.getEmail());
		if(userExists == null || !userExists) {
			return ResponseEntity.badRequest().build();
		}
		
		String userRole = usersProxy.getUsersRole(dto.getEmail());
		if(userRole == null || !"USER".equals(userRole)) {
			return ResponseEntity.badRequest().build();
		}
		
		BankAccountModel existingAccount = repository.findByEmail(dto.getEmail());
		if(existingAccount != null) {
			return ResponseEntity.badRequest().build();
		}
		
		BankAccountModel bankAccount = new BankAccountModel(dto.getEmail());
		List<FiatBalanceModel> initialBalances = createInitialBalances(bankAccount);
		bankAccount.setFiatBalances(initialBalances);
		repository.save(bankAccount);
		
		return ResponseEntity.status(HttpStatus.CREATED).build();
	}
	
	@Override 
	public ResponseEntity<?> updateBankAccount(@PathVariable String email,
												@RequestBody BankAccountDto dto,
												@RequestHeader("Authorization") String authorizationHeader) {
		
		String role = validateUserAndGetRole(authorizationHeader);
		
		if("OWNER".equals(role)) {
			throw new ForbiddenException("OWNER is not allowed to access BankAccount service.");
		}
		
		if(!"ADMIN".equals(role)) {
			throw new ForbiddenException("Only ADMIN can update bank accounts.");
		}
		
		BankAccountModel bankAccount = repository.findByEmail(email);
		if(bankAccount == null) {
			throw new NoDataFoundException("Bank account for email " + email + " was not found.");
		}
		
		validateFiatBalancesForUpdate(dto.getFiatBalances());
		
		bankAccount.getFiatBalances().clear();
		
		for(FiatBalanceDto fiatBalanceDto : dto.getFiatBalances()) {
			FiatBalanceModel fiatBalanceModel = new FiatBalanceModel(fiatBalanceDto.getCurrency(), fiatBalanceDto.getBalance());
			fiatBalanceModel.setBankAccount(bankAccount);
			bankAccount.getFiatBalances().add(fiatBalanceModel);
		}
		
		repository.save(bankAccount);
		
		return ResponseEntity.ok("The bank account has been updated successfully.");
	}	
	
	@Override
	public ResponseEntity<Void> updateBankAccountEmail(UpdateEmailDto dto) {
	    BankAccountModel account = repository.findByEmail(dto.getOldEmail());

	    if (account == null) {
	        throw new NoDataFoundException("Bank account for email " + dto.getOldEmail() + " was not found.");
	    }

	    if (!dto.getOldEmail().equals(dto.getNewEmail())
	            && repository.findByEmail(dto.getNewEmail()) != null) {
	        throw new ConflictException("Bank account with email " + dto.getNewEmail() + " already exists.");
	    }

	    account.setEmail(dto.getNewEmail());
	    repository.save(account);

	    return ResponseEntity.ok().build();
	}
	
	@Override
	public ResponseEntity<?> deleteAccount(@PathVariable String email,
							@RequestHeader("Authorization") String authorizationHeader) {
				
		String role = validateUserAndGetRole(authorizationHeader);
		
		if("OWNER".equals(role)) {
			throw new ForbiddenException("OWNER is not allowed to access BankAccount service.");
		}
		
		if(!"ADMIN".equals(role)) {
			throw new ForbiddenException("Only ADMIN can delete bank accounts.");
		}
		
		BankAccountModel bankAccount = repository.findByEmail(email);
		if(bankAccount == null) {
			throw new NoDataFoundException("Bank account for email " + email + " was not found.");
		}
		
		repository.delete(bankAccount);
		
		return ResponseEntity.ok("The bank account for user " + email + " has been successfully deleted.");
	}
	
	@Override
	public ResponseEntity<Void> deleteAccountInternal(@PathVariable String email) {
		
		BankAccountModel bankAccount = repository.findByEmail(email);
		
		if(bankAccount == null) {
			throw new NoDataFoundException("Bank account for email " + email + " was not found.");
		}
		
		repository.delete(bankAccount);
		
		return ResponseEntity.ok().build();
	}	
	
	@Override
	public BigDecimal getUserCurrencyAmount(String email, String currencyFrom) {
		BankAccountModel userAccount = repository.findByEmail(email);
		
		if(userAccount == null) {
			throw new NoDataFoundException("Bank account for email " + email + " was not found.");
		}
		
		List<FiatBalanceModel> balances = userAccount.getFiatBalances();
		for (FiatBalanceModel accountCurrency : balances) {
			if (accountCurrency.getCurrency().equals(currencyFrom)) {
				return accountCurrency.getBalance();
			}
		}
		throw new NoDataFoundException("Currency '" + currencyFrom + "' was not found in the bank account for email " + email + ".");
	}
	
	@Override
	public ResponseEntity<BankAccountDto> updateBalances(@RequestParam("email") String email,
								            @RequestParam(value = "from", required = false) String from,
								            @RequestParam(value = "to", required = false) String to,
								            @RequestParam(value = "quantity", required = false) BigDecimal quantity,
								            @RequestParam(value = "totalAmount", required = false) BigDecimal totalAmount) {
		
		BankAccountModel bankAccount = repository.findByEmail(email);
		
		if (bankAccount == null) {
			throw new NoDataFoundException("Bank account for email " + email + " was not found.");
		}
		
		List<FiatBalanceModel> balances = bankAccount.getFiatBalances();
		
		if(from != null) {
			
			if(quantity == null) {
				throw new BadRequestException("Quantity must not be null when 'from' currency is provided.");
			}
			
			if(quantity.compareTo(BigDecimal.ZERO) <= 0) {
				throw new BadRequestException("Quantity must be greater than 0.");
			}
			
			// Smanji "from" valutu
			FiatBalanceModel fromBalance = findFiatBalance(balances, from);
			if (fromBalance == null) {
				throw new BadRequestException("Currency '" + from + "' was not found in the user's account.");
			}
			BigDecimal newFromBalance = fromBalance.getBalance().subtract(quantity);
			if (newFromBalance.compareTo(BigDecimal.ZERO) < 0) {
				throw new BadRequestException("Insufficient funds in '" + from + "' balance.");
			}
			fromBalance.setBalance(newFromBalance);
		}
		
		if (to != null && totalAmount != null) {
			
			if(totalAmount.compareTo(BigDecimal.ZERO) <= 0) {
				throw new BadRequestException("Total amount must be greater than 0.");
			}
			
	        // Povećaj "to" valutu
	        FiatBalanceModel toBalance = findFiatBalance(balances, to);
	        if (toBalance == null) {
	        	throw new BadRequestException("Currency '" + to + "' was not found in the user's account.");
	        }
	        BigDecimal newToBalance = toBalance.getBalance().add(totalAmount);
	        toBalance.setBalance(newToBalance);
	    }

	    BankAccountModel updatedAccount = repository.save(bankAccount);
	    BankAccountDto updatedDto = convertToDto(updatedAccount);

	    return ResponseEntity.ok(updatedDto);
	}
	
	private BankAccountDto convertToDto(BankAccountModel model) {
	    BankAccountDto dto = new BankAccountDto();
	    dto.setEmail(model.getEmail());

	    if (model.getFiatBalances() != null) {
	        List<FiatBalanceDto> fiatBalanceDtos = model.getFiatBalances().stream()
	                .map(fiatBalanceModel -> {
	                    FiatBalanceDto fiatBalanceDto = new FiatBalanceDto();
	                    fiatBalanceDto.setCurrency(fiatBalanceModel.getCurrency());
	                    fiatBalanceDto.setBalance(fiatBalanceModel.getBalance());
	                    return fiatBalanceDto;
	                })
	                .collect(Collectors.toList());
	        dto.setFiatBalances(fiatBalanceDtos);
	    }

	    return dto;
	}
	
	private List<FiatBalanceModel> createInitialBalances(BankAccountModel bankAccount) {
		List<FiatBalanceModel> balances = new ArrayList<>();
		balances.add(new FiatBalanceModel("EUR", BigDecimal.ZERO));
		balances.add(new FiatBalanceModel("USD", BigDecimal.ZERO));
		balances.add(new FiatBalanceModel("GBP", BigDecimal.ZERO));
		balances.add(new FiatBalanceModel("CHF", BigDecimal.ZERO));
		balances.add(new FiatBalanceModel("RSD", BigDecimal.ZERO));
		for (FiatBalanceModel balance : balances) {
			balance.setBankAccount(bankAccount);
		}
		return balances;
	}
	
	private FiatBalanceModel findFiatBalance(List<FiatBalanceModel> balances, String currency) {
		return balances.stream()
				.filter(balance -> balance.getCurrency().equalsIgnoreCase(currency))
				.findFirst()
				.orElse(null);
	}
	
	private String validateUserAndGetRole(String authorizationHeader) {
		
		String currentUserEmail = usersProxy.getCurrentUserEmail(authorizationHeader);
		
		if(currentUserEmail == null || currentUserEmail.isBlank()) {
			throw new UnauthorizedException("Unauthorized user.");
		}
		
		Boolean userExists = usersProxy.getUser(currentUserEmail);
		if(userExists == null || !userExists) {
			throw new UnauthorizedException("User with email " + currentUserEmail + " does not exist.");
		}
		
		String role = usersProxy.getCurrentUserRole(authorizationHeader);
		if(role == null) {
			throw new UnauthorizedException("Unauthorized role.");
		}
		
		return role;
	}
	
	private void validateFiatBalancesForUpdate(List<FiatBalanceDto> fiatBalances) {
		
		if(fiatBalances == null || fiatBalances.isEmpty()) {
			throw new BadRequestException("Fiat balances must not be empty.");
		}
		
		if (fiatBalances.size() != ALLOWED_CURRENCIES.size()) {
			throw new BadRequestException("All allowed currencies must be present exactly once.");
		}
		
		List<String> receivedCurrencies = fiatBalances.stream()
				.map(FiatBalanceDto::getCurrency)
				.collect(Collectors.toList());
		
		for(String currency : receivedCurrencies) {
			if(currency == null || currency.isBlank()) {
				throw new BadRequestException("Currency must not be empty.");
			}
			
			if(!ALLOWED_CURRENCIES.contains(currency)) {
				throw new BadRequestException("Currency '" + currency + "' is not allowed.");
			}
		}
		
		long distinctCount = receivedCurrencies.stream().distinct().count();
		if(distinctCount != ALLOWED_CURRENCIES.size()) {
			throw new BadRequestException("Currencies must not be duplicated.");
		}
		
		for (String allowedCurrency : ALLOWED_CURRENCIES) {
	        if (!receivedCurrencies.contains(allowedCurrency)) {
	            throw new BadRequestException("Currency '" + allowedCurrency + "' is missing.");
	        }
	    }

	    for (FiatBalanceDto fiatBalanceDto : fiatBalances) {
	        if (fiatBalanceDto.getBalance() == null) {
	            throw new BadRequestException("Balance must not be null for currency '" + fiatBalanceDto.getCurrency() + "'.");
	        }
	    }
		
		
	}
	
	
	
	
}
