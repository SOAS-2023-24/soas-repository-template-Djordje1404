package soas.crypto_exchange.implementation;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import api.dtos.CryptoExchangeDto;
import api.services.CryptoExchangeService;
import soas.crypto_exchange.model.CryptoExchangeModel;
import soas.crypto_exchange.repository.CryptoExchangeRepository;

import util.exceptions.BadRequestException;
import util.exceptions.NoDataFoundException;

@RestController
public class CryptoExchangeServisImpl implements CryptoExchangeService{

	@Autowired
	private CryptoExchangeRepository repo;
	
	@Autowired
	private Environment environment;
	
	@Override
	public ResponseEntity<CryptoExchangeDto> getExchange(@RequestParam String from,@RequestParam String to) {
		
		if(from == null || from.isBlank() || to == null || to.isBlank()) {
			throw new BadRequestException("Parameters 'from' and 'to' are required.");
		}
		
		from = from.toUpperCase();
		to = to.toUpperCase();
		
		if(from.length() != 3 || to.length() != 3) {
			throw new BadRequestException("Crypto codes must contain exactly 3 letters.");
		}
		
		CryptoExchangeModel model = repo.findByFromAndTo(from, to);
		
		if(model == null) {
			throw new NoDataFoundException("Requested exchange pair [" + from + " into " + to + "] could not be found.");
		}
		
		return ResponseEntity.ok(convertModelToDto(model));
	}
	
	public CryptoExchangeDto convertModelToDto(CryptoExchangeModel model) {
		CryptoExchangeDto dto = new CryptoExchangeDto(
										model.getFrom(), 
										model.getTo(), 
										model.getExchangeValue());
		dto.setInstancePort(environment.getProperty("local.server.port"));
		return dto;
				
	}

}
