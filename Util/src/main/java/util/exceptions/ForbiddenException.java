package util.exceptions;

import org.springframework.http.HttpStatus;

public class ForbiddenException extends RuntimeException {

   private static final long serialVersionUID = 1L;

	public ForbiddenException(String message) {
        super(message);
    }

    public HttpStatus getStatus() {
        return HttpStatus.FORBIDDEN;
    }
}
