package trade_service.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import trade_service.model.TradeModel;

public interface TradeServiceRepository extends JpaRepository<TradeModel, Integer> {

	TradeModel findByFromAndToIgnoreCase(String from, String to);
}
