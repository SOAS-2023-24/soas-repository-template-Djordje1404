package soas.crypto_wallet.implementation;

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
import api.dtos.CryptoValuesDto;
import api.dtos.CryptoWalletDto;
import api.dtos.UpdateEmailDto;
import api.feignProxies.UsersProxy;
import api.services.CryptoWalletService;
import soas.crypto_wallet.model.CryptoValuesModel;
import soas.crypto_wallet.model.CryptoWalletModel;
import soas.crypto_wallet.repository.CryptoWalletRepository;
import util.exceptions.BadRequestException;
import util.exceptions.ConflictException;
import util.exceptions.NoDataFoundException;
import util.exceptions.UnauthorizedException;
import util.exceptions.ForbiddenException;

@RestController
public class CryptoWalletServiceImpl implements CryptoWalletService {
	
	@Autowired
	private CryptoWalletRepository repo;
	
	@Autowired
	private UsersProxy userProxy;
	
	private static final List<String> ALLOWED_VALUES = List.of("BTC", "ETH", "LTC");

	@Override
	public ResponseEntity<List<CryptoWalletDto>> getAllWallets(@RequestHeader("Authorization") String authorizationHeader) {
		
		String role = validateUserAndGetRole(authorizationHeader);
		
		if("OWNER".equals(role)) {
			throw new ForbiddenException("OWNER is not allowed to access CryptoWallet service.");			
		}
		
		if(!"ADMIN".equals(role)) {
			throw new ForbiddenException("Only ADMIN can access all crypto wallets.");
		}
		
		List<CryptoWalletModel> models = repo.findAll();
		
		if(models.isEmpty()) {
			throw new NoDataFoundException("No crypto wallets found.");
		}
		
		List<CryptoWalletDto> dtos = models.stream().map(this::convertToDto).collect(Collectors.toList());
		
		return ResponseEntity.ok(dtos);
	}
	
	@Override
	public CryptoWalletDto getWalletByEmail(String email) {
		CryptoWalletModel wallet = repo.findByEmail(email);
		if(wallet == null) {
			throw new NoDataFoundException("Crypto wallet for email " + email + " was not found.");
		}
		return convertToDto(wallet);
	}

	@Override
	public CryptoWalletDto getWalletForUser(String authorizationHeader) {

		String role = validateUserAndGetRole(authorizationHeader);
		String currentUserEmail = userProxy.getCurrentUserEmail(authorizationHeader);
		
		if("OWNER".equals(role)) {
			throw new ForbiddenException("OWNER is not allowed to access CryptoWallet service.");
		}
		
		if(!"USER".equals(role)) {
			throw new ForbiddenException("Only User can access their own crypto wallet through this endpoint.");
		}
		
		CryptoWalletModel cryptoWallet = repo.findByEmail(currentUserEmail);
		if(cryptoWallet == null) {
			throw new NoDataFoundException("Crypto wallet for email " + currentUserEmail + " was not found.");
		}
		
		return convertToDto(cryptoWallet);
	}
	
	@Override
	public BigDecimal getUserCryptoAmount(String email, String cryptoFrom) {
		CryptoWalletModel wallet = repo.findByEmail(email);
		
		if(wallet == null) {
			throw new NoDataFoundException("Crypto wallet for email " + email + " was not found.");
		}
		
		List<CryptoValuesModel> values = wallet.getValues();
		for(CryptoValuesModel accountCrypto : values) {
			if(accountCrypto.getCrypto().equals(cryptoFrom)) {
				return accountCrypto.getAmount();
			}
		}
		throw new NoDataFoundException("Crypto '" + cryptoFrom + "' was not found in the crypto wallet for email " + email + ".");
	}

	@Override
	public ResponseEntity<?> createWallet(@RequestBody CryptoWalletDto dto, @RequestHeader("Authorization") String authorizationHeader) {
		
		String role = validateUserAndGetRole(authorizationHeader);
		
		if("OWNER".equals(role)) {
			throw new ForbiddenException("OWNER is not allowed to access CryptoWallet service.");
		}
		
		if(!"ADMIN".equals(role)) {
			throw new ForbiddenException("Only ADMIN can create crypto wallets.");
		}
		
		if(dto.getEmail() == null || dto.getEmail().isBlank()) {
			throw new BadRequestException("Email must not be empty.");
		}
		
		Boolean userExists = userProxy.getUser(dto.getEmail());
		if(userExists == null || !userExists) {
			throw new BadRequestException("A user with email " + dto.getEmail() + " does not exist.");
		}
		
		String userRole = userProxy.getUsersRole(dto.getEmail());
		if(userRole == null || !"USER".equals(userRole)) {
			throw new BadRequestException("Crypto wallet can only be created for users with role USER.");
		}
		
		CryptoWalletModel existingWallet = repo.findByEmail(dto.getEmail());
		if(existingWallet != null) {
			throw new ConflictException("A crypto wallet for the user with email " + dto.getEmail() + " already exists.");
		}
		
		CryptoWalletModel wallet = new CryptoWalletModel(dto.getEmail());
		List<CryptoValuesModel> initialValues = createInitialValues(wallet);
		wallet.setValues(initialValues);
		
		repo.save(wallet);
		
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(Collections.singletonMap("message", 
						"A crypto wallet was created successfully for the user: " + dto.getEmail()));
	}	

	@Override
	public ResponseEntity<Void> createWalletInternal(@RequestBody CryptoWalletDto dto) {
		
		if(dto.getEmail() == null || dto.getEmail().isBlank()) {
			throw new BadRequestException("Email must not be empty.");
		}
		
		Boolean userExists = userProxy.getUser(dto.getEmail());
		if(userExists == null || !userExists) {
			return ResponseEntity.badRequest().build();
		}
		
		String userRole = userProxy.getUsersRole(dto.getEmail());
		if(userRole == null || !"USER".equals(userRole)) {
			return ResponseEntity.badRequest().build();
		}
		
		CryptoWalletModel existingWallet = repo.findByEmail(dto.getEmail());
		if(existingWallet != null) {
			return ResponseEntity.badRequest().build();
		}
		
		CryptoWalletModel cryptoWallet = new CryptoWalletModel(dto.getEmail());
		List<CryptoValuesModel> initialValues = createInitialValues(cryptoWallet);
		cryptoWallet.setValues(initialValues);
		repo.save(cryptoWallet);
		
		return ResponseEntity.status(HttpStatus.CREATED).build();
		}
	
	@Override
	public ResponseEntity<?> updateWallet(@PathVariable String email,
											@RequestBody CryptoWalletDto dto,
											@RequestHeader("Authorization") String authorizationHeader) {
			
		String role = validateUserAndGetRole(authorizationHeader);
		
		if("OWNER".equals(role)) {
			throw new ForbiddenException("OWNER is not allowed to access CryptoWallet service.");
		}
		
		if(!"ADMIN".equals(role)) {
			throw new ForbiddenException("Only ADMIN can update crypto wallets.");
		}
		
		CryptoWalletModel wallet = repo.findByEmail(email);
		if(wallet == null) {
			throw new NoDataFoundException("Crypto wallet for email " + email + " was not found.");
		}
		
		validateCryptoValuesForUpdate(dto.getValues());
		
		wallet.getValues().clear();
		
		for(CryptoValuesDto cryptoValuesDto: dto.getValues()) {
			CryptoValuesModel cryptoValuesModel = new CryptoValuesModel(cryptoValuesDto.getCrypto(), cryptoValuesDto.getAmount());
			cryptoValuesModel.setCryptoWallet(wallet);
			wallet.getValues().add(cryptoValuesModel);
		}
		
		repo.save(wallet);
		
		return ResponseEntity.ok("The crypto wallet has been updated successfully.");
	}	
	
	@Override
	public ResponseEntity<Void> updateWalletEmail(UpdateEmailDto dto) {
	    CryptoWalletModel wallet = repo.findByEmail(dto.getOldEmail());

	    if (wallet == null) {
	        throw new NoDataFoundException("Crypto wallet for email " + dto.getOldEmail() + " was not found.");
	    }

	    if (!dto.getOldEmail().equals(dto.getNewEmail())
	            && repo.findByEmail(dto.getNewEmail()) != null) {
	        throw new ConflictException("Crypto wallet with email " + dto.getNewEmail() + " already exists.");
	    }

	    wallet.setEmail(dto.getNewEmail());
	    repo.save(wallet);

	    return ResponseEntity.ok().build();
	}

	@Override
	public ResponseEntity<CryptoWalletDto> updateWalletCurrency(@RequestParam(value = "email") String email,
												@RequestParam(value = "from", required = false) String from,
												@RequestParam(value = "to", required = false) String to,
												@RequestParam(value = "quantity", required = false) BigDecimal quantity,
												@RequestParam(value = "totalAmount", required = false) BigDecimal totalAmount) {
		
		CryptoWalletModel wallet = repo.findByEmail(email);
		
		if(wallet == null) {
			throw new NoDataFoundException("Crypto wallet for email " + email + " was not found.");
		}
		
		List<CryptoValuesModel> values = wallet.getValues();
		
		if(from != null) {
			
			if(quantity == null) {
				throw new BadRequestException("Quantity must not be null when 'from' currency is provided.");
			}
			
			if(quantity.compareTo(BigDecimal.ZERO) <= 0) {
				throw new BadRequestException("Quantity must be greater than 0.");
			}
			
			//Smanjiti from valutu
			CryptoValuesModel fromValue = findCryptoValues(values, from);
			if(fromValue == null) {
				throw new BadRequestException("Currency '" + from + "' was not found in the user's wallet.");
			}
			BigDecimal newFromValue = fromValue.getAmount().subtract(quantity);
			if(newFromValue.compareTo(BigDecimal.ZERO) < 0) {
				throw new BadRequestException("Insufficient funds in '" + from + "' balance.");
			}
			fromValue.setAmount(newFromValue);
		}
		
		if(to != null && totalAmount != null) {
			
			if(totalAmount.compareTo(BigDecimal.ZERO) <= 0) {
				throw new BadRequestException("Total amount must be greater than 0.");
			}
			
			//Povećati to valutu
			CryptoValuesModel toValue = findCryptoValues(values, to);
			if(toValue == null) {
				throw new BadRequestException("Currency '" + to + "' was not found in the user's wallet.");
			}
			BigDecimal newToValue = toValue.getAmount().add(totalAmount);
			toValue.setAmount(newToValue);
		}
		
		CryptoWalletModel updatedWallet = repo.save(wallet);
		CryptoWalletDto updatedDto = convertToDto(updatedWallet);
		
		return ResponseEntity.ok(updatedDto);
	}

	@Override
	public ResponseEntity<?> deleteWallet(@PathVariable String email,
							@RequestHeader("Authorization") String authorizationHeader) {
		
		String role = validateUserAndGetRole(authorizationHeader);
		
		if("OWNER".equals(role)) {
			throw new ForbiddenException("OWNER is not allowed to access CryptoWallet service.");
		}
		
		if(!"ADMIN".equals(role)) {
			throw new ForbiddenException("Only ADMIN can delete crypto wallets.");
		}
		
		CryptoWalletModel cryptoWallet = repo.findByEmail(email);
		if(cryptoWallet == null) {
			throw new NoDataFoundException("Crypto wallet for email " + email + " was not found.");
		}
		
		repo.delete(cryptoWallet);
		
		return ResponseEntity.ok("The crypto wallet for user " + email + " has been successfully deleted.");
		
	}
	
	@Override
	public ResponseEntity<Void> deleteWalletInternal(@PathVariable String email) {
		
		CryptoWalletModel wallet = repo.findByEmail(email);
		
		if(wallet == null) {
			throw new NoDataFoundException("Crypto wallet for email " + email + " was not found.");
		}
		
		repo.delete(wallet);
		
		return ResponseEntity.ok().build();
	}
	
	private CryptoValuesModel findCryptoValues(List<CryptoValuesModel> values, String crypto) {
		return values.stream()
				.filter(value -> value.getCrypto().equalsIgnoreCase(crypto))
				.findFirst()
				.orElse(null);
	}
	
	private CryptoWalletDto convertToDto(CryptoWalletModel model) {
		CryptoWalletDto dto = new CryptoWalletDto();
		dto.setEmail(model.getEmail());
		
		if(model.getValues() != null) {
			List<CryptoValuesDto> cryptoValuesDtos = model.getValues().stream()
					.map(cryptoValuesModel -> {
						CryptoValuesDto cryptoValuesDto = new CryptoValuesDto();
						cryptoValuesDto.setCrypto(cryptoValuesModel.getCrypto());
						cryptoValuesDto.setAmount(cryptoValuesModel.getAmount());
						return cryptoValuesDto;
					})
					.collect(Collectors.toList());
				dto.setValues(cryptoValuesDtos);
		}
		
		return dto;
	}
	
	private List<CryptoValuesModel> createInitialValues(CryptoWalletModel wallet) {
		List<CryptoValuesModel> values = new ArrayList<>();
		values.add(new CryptoValuesModel("BTC", BigDecimal.ZERO));
		values.add(new CryptoValuesModel("ETH", BigDecimal.ZERO));
		values.add(new CryptoValuesModel("LTC", BigDecimal.ZERO));
		for(CryptoValuesModel value : values) {
			value.setCryptoWallet(wallet);
		}
		return values;
	}
	
	private String validateUserAndGetRole(String authorizationHeader) {
		
		String currentUserEmail = userProxy.getCurrentUserEmail(authorizationHeader);
		
		if(currentUserEmail == null || currentUserEmail.isBlank()) {
			throw new UnauthorizedException("Unauthorized user.");
		}
		
		Boolean userExists = userProxy.getUser(currentUserEmail);
		if(userExists == null || !userExists) {
			throw new UnauthorizedException("User with email " + currentUserEmail + " does not exist.");
		}
		
		String role = userProxy.getCurrentUserRole(authorizationHeader);
		if(role == null) {
			throw new UnauthorizedException("Unauthorized role.");
		}
		
		return role;
	}
	
	private void validateCryptoValuesForUpdate(List<CryptoValuesDto> cryptoValues) {
		
		if(cryptoValues == null || cryptoValues.isEmpty()) {
			throw new BadRequestException("Crypto values must not be empty.");
		}
		
		if(cryptoValues.size() != ALLOWED_VALUES.size()) {
			throw new BadRequestException("All allowed values must be present exactly once.");
		}
		
		List<String> receivedCryptos = cryptoValues.stream()
				.map(CryptoValuesDto::getCrypto)
				.collect(Collectors.toList());
		
		for(String crypto : receivedCryptos) {
			if(crypto == null || crypto.isBlank()) {
				throw new BadRequestException("Crypto must not be empty.");
			}
			
			if(!ALLOWED_VALUES.contains(crypto)) {
				throw new BadRequestException("Crypto '" + crypto + "' is not allowed.");
			}
		}
		
		long distinctCount = receivedCryptos.stream().distinct().count();
		if(distinctCount != ALLOWED_VALUES.size()) {
			throw new BadRequestException("Cryptos must not be duplicated.");
		}
		
		for(String allowedValues : ALLOWED_VALUES) {
			if(!receivedCryptos.contains(allowedValues)) {
				throw new BadRequestException("Crypto '" + allowedValues + "' is missing.");
			}
		}
		
		for(CryptoValuesDto cryptoValuesDto : cryptoValues) {
			if(cryptoValuesDto.getAmount() == null) {
				throw new BadRequestException("Amount must not be null for crypto '" + cryptoValuesDto.getCrypto() + "'.");
			}
		}
		
	}

	

	

}
