package api.dtos;

public class CryptoConversionResultDto {

	private CryptoWalletDto cryptoWallet;
	private String message;
	
	public CryptoConversionResultDto() {
		
	}

	public CryptoConversionResultDto(CryptoWalletDto cryptoWallet, String message) {
		this.cryptoWallet = cryptoWallet;
		this.message = message;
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
