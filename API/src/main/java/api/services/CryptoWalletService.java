package api.services;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;

import api.dtos.CryptoWalletDto;
import api.dtos.UpdateEmailDto;

public interface CryptoWalletService {
	
	@GetMapping("/crypto-wallet")
	public ResponseEntity<List<CryptoWalletDto>> getAllWallets(@RequestHeader("Authorization") String authorization);
	
	@GetMapping("/crypto-wallet/{email}")
	CryptoWalletDto getWalletByEmail(@PathVariable("email") String email);
	
	@GetMapping("/wallet/user")
	CryptoWalletDto getWalletForUser(@RequestHeader("Authorization") String authorizationHeader);
	
	@GetMapping("/crypto-wallet/{email}/{cryptoFrom}")
	public BigDecimal getUserCryptoAmount(@PathVariable("email") String email, @PathVariable("cryptoFrom") String cryptoFrom);
	
	@PostMapping("/crypto-wallet")
	ResponseEntity<?> createWallet(@RequestBody CryptoWalletDto dto, @RequestHeader("Authorization") String authorizationHeader);
	
	@PostMapping("/internal/crypto-wallet")
	ResponseEntity<Void> createWalletInternal(@RequestBody CryptoWalletDto dto);
	
	@PutMapping("/crypto-wallet/{email}")
	ResponseEntity<?> updateWallet(@PathVariable String email, @RequestBody CryptoWalletDto dto, @RequestHeader("Authorization") String authorizationHeader);
	
	@PutMapping("/internal/crypto-wallet/email")
	ResponseEntity<Void> updateWalletEmail(@RequestBody UpdateEmailDto dto);
	
	@PutMapping("/crypto-wallet/wallet")
	ResponseEntity<CryptoWalletDto> updateWalletCurrency(@RequestParam(value = "email") String email,
			@RequestParam(value = "from", required = false) String from,
            @RequestParam(value = "to", required = false) String to,
            @RequestParam(value = "quantity", required = false) BigDecimal quantity,
            @RequestParam(value = "totalAmount", required = false) BigDecimal totalAmount);
	
	@DeleteMapping("/crypto-wallet/{email}")
	ResponseEntity<?> deleteWallet(@PathVariable("email") String email, @RequestHeader("Authorization") String authorizationHeader);
	
	@DeleteMapping("/internal/crypto-wallet/{email}")
	ResponseEntity<Void> deleteWalletInternal(@PathVariable String email);
	
	
	

}
