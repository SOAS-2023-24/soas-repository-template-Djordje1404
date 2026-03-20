package currencyExchange.implementation;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import api.dtos.CurrencyExchangeDto;
import api.services.CurrencyExchangeService;
import currencyExchange.model.CurrencyExchangeModel;
import currencyExchange.repository.CurrencyExchangeRepository;
import util.exceptions.BadRequestException;
import util.exceptions.NoDataFoundException;

@RestController
public class CurrencyExchangeServiceImpl implements CurrencyExchangeService {

	@Autowired
	private CurrencyExchangeRepository repo;
	
	@Autowired
	private Environment environment;
	
	@Override
	public ResponseEntity<CurrencyExchangeDto> getExchange(String from, String to) {
		
		if(from == null || from.isBlank() || to == null || to.isBlank()) {
			throw new BadRequestException("Parameters 'from' and 'to' are required.");
		}
		
		from = from.toUpperCase();
		to = to.toUpperCase();
		
		if(from.length() != 3 || to.length() != 3) {
			throw new BadRequestException("Currency codes must contain exactly 3 letters.");
		}
		
		CurrencyExchangeModel model = repo.findByFromAndTo(from, to);
		
		if(model == null) {
			throw new NoDataFoundException("Requested exchange pair [" + from + " into " + to + "] could not be found.");
		}
		return ResponseEntity.ok(convertModelToDto(model));
	}

	public CurrencyExchangeDto convertModelToDto(CurrencyExchangeModel model) {
		CurrencyExchangeDto dto =  new CurrencyExchangeDto(model.getFrom(), model.getTo(), model.getExchangeValue());
		dto.setInstancePort(environment.getProperty("local.server.port"));
		return dto;
	}
	
}
