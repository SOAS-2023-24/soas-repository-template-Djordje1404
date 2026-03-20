package api.dtos;

public class UpdateEmailDto {

	private String oldEmail;
	private String newEmail;
	
	public UpdateEmailDto() {
		
	}

	public UpdateEmailDto(String oldEmail, String newEmail) {
		this.oldEmail = oldEmail;
		this.newEmail = newEmail;
	}

	public String getOldEmail() {
		return oldEmail;
	}

	public void setOldEmail(String oldEmail) {
		this.oldEmail = oldEmail;
	}

	public String getNewEmail() {
		return newEmail;
	}

	public void setNewEmail(String newEmail) {
		this.newEmail = newEmail;
	}
	
	
	
}
