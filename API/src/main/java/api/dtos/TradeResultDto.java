package api.dtos;

public class TradeResultDto {

	private BankAccountDto bankAccount;
	private CryptoWalletDto cryptoWallet;
	private String message;
	
	public TradeResultDto() {
	
	}

	public TradeResultDto(BankAccountDto bankAccount, CryptoWalletDto cryptoWallet, String message) {
		this.bankAccount = bankAccount;
		this.cryptoWallet = cryptoWallet;
		this.message = message;
	}

	public BankAccountDto getBankAccount() {
		return bankAccount;
	}

	public void setBankAccount(BankAccountDto bankAccount) {
		this.bankAccount = bankAccount;
	}

	public CryptoWalletDto getCryptoWallet() {
		return cryptoWallet;
	}

	public void setCryptoWallet(CryptoWalletDto cryptoWallet) {
		this.cryptoWallet = cryptoWallet;
	}

	public String getMessage() {
		return message;
	}

	public void setMessage(String message) {
		this.message = message;
	}
	
	
	
}
