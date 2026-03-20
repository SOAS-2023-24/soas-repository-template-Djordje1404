package util.exceptions;

import org.springframework.context.annotation.ComponentScan;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
//import org.springframework.web.client.HttpServerErrorException.ServiceUnavailable;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.http.converter.HttpMessageNotReadableException;


@ControllerAdvice
//@ComponentScan(basePackages = {"util.exceptions"})
public class GlobalExceptionHandler {

	@ExceptionHandler(MissingServletRequestParameterException.class)
	public ResponseEntity<ExceptionModel> handleMissingParameters(MissingServletRequestParameterException ex){
		return ResponseEntity.status(400).body(
				new ExceptionModel(HttpStatus.BAD_REQUEST, ex.getMessage())
				);
	}
	
	@ExceptionHandler(MissingRequestHeaderException.class)
    public ResponseEntity<ExceptionModel> handleMissingHeader(MissingRequestHeaderException ex) {
        return new ResponseEntity<>(new ExceptionModel(HttpStatus.BAD_REQUEST, ex.getMessage()), HttpStatus.BAD_REQUEST);
    }
	
	@ExceptionHandler(NoDataFoundException.class)
	public ResponseEntity<ExceptionModel> handleNoDataFound(NoDataFoundException ex) {
		return ResponseEntity.status(404).body(
				new ExceptionModel(HttpStatus.NOT_FOUND, ex.getMessage())
				);
	}
	
	@ExceptionHandler(ServiceUnavailableException.class)
	public ResponseEntity<ExceptionModel> handleUnavailableService(ServiceUnavailableException ex){
		return ResponseEntity.status(503).body(
			new ExceptionModel(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage())
		);
	}
	
	@ExceptionHandler(BadRequestException.class)
    public ResponseEntity<ExceptionModel> handleBadRequest(BadRequestException ex) {
        return new ResponseEntity<>(new ExceptionModel(HttpStatus.BAD_REQUEST, ex.getMessage()), HttpStatus.BAD_REQUEST);
    }
	
	@ExceptionHandler(ForbiddenException.class)
	public ResponseEntity<ExceptionModel> handleForbiddenException(ForbiddenException ex) {
		System.out.println("Handling ForbiddenException: " + ex.getMessage());
		ExceptionModel errorResponse = new ExceptionModel(ex.getStatus(), ex.getMessage());
	    return new ResponseEntity<>(errorResponse, HttpStatus.FORBIDDEN);  // Ispravno vraćanje statusa 403
	}

	
	@ExceptionHandler(ConflictException.class)
    public ResponseEntity<ExceptionModel> handleConflict(ConflictException ex) {
        return new ResponseEntity<>(new ExceptionModel(HttpStatus.CONFLICT, ex.getMessage()), HttpStatus.CONFLICT);
    }
	
	@ExceptionHandler(InternalServerErrorException.class)
    public ResponseEntity<ExceptionModel> handleInternalError(InternalServerErrorException ex) {
        return new ResponseEntity<>(new ExceptionModel(HttpStatus.INTERNAL_SERVER_ERROR, ex.getMessage()), HttpStatus.INTERNAL_SERVER_ERROR);
    }
	
	@ExceptionHandler(UnauthorizedException.class)
	public ResponseEntity<ExceptionModel> handleUnauthorizedException(UnauthorizedException ex) {
	    return new ResponseEntity<>(new ExceptionModel(HttpStatus.UNAUTHORIZED, ex.getMessage()), HttpStatus.UNAUTHORIZED);
	}
	
	@ExceptionHandler(HttpMessageNotReadableException.class) //Ovo je vec ugradjena Spring klasa, ne kreiramo je kao npr. ForbiddenException
	public ResponseEntity<ExceptionModel> handleHttpMessageNotReadableException(HttpMessageNotReadableException ex) {
	    
	    String message = "Invalid request body.";

	    if (ex.getMessage().contains("balance")) {
	        message = "Balance must contain a numeric value.";
	    }

	    return new ResponseEntity<>(
	        new ExceptionModel(HttpStatus.BAD_REQUEST, message),
	        HttpStatus.BAD_REQUEST
	    );
	}
	
	// Fallback za neobrađene izuzetke
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ExceptionModel> handleGenericException(Exception ex) {
        return new ResponseEntity<>(new ExceptionModel(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred."), HttpStatus.INTERNAL_SERVER_ERROR);
    }
}
