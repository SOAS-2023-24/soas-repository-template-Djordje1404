package api.dtos;

public class CurrencyConversionResultDto {

	private BankAccountDto bankAccount;
	private String message;
	
	public CurrencyConversionResultDto() {
		
	}

	public CurrencyConversionResultDto(BankAccountDto bankAccount, String message) {
		this.bankAccount = bankAccount;
		this.message = message;
	}

	public BankAccountDto getBankAccount() {
		return bankAccount;
	}

	public void setBankAccount(BankAccountDto bankAccount) {
		this.bankAccount = bankAccount;
	}

	public String getMessage() {
		return message;
	}

	public void setMessage(String message) {
		this.message = message;
	}
	
	
	
	
	
}
