package util.exceptions;

public class BadRequestException extends RuntimeException{

	private static final long serialVersionUID = 1;
	
	public BadRequestException() {
		super();
	}
	
	public BadRequestException(String message) {
		super(message);
	}
}
