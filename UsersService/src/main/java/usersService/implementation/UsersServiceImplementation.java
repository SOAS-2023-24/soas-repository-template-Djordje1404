package usersService.implementation;

import java.util.ArrayList;
import java.util.List;

import org.bouncycastle.util.encoders.Base64;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import api.dtos.BankAccountDto;
import api.dtos.CryptoWalletDto;
import api.dtos.UserDto;
import api.dtos.UpdateEmailDto;
import api.feignProxies.BankAccountProxy;
import api.feignProxies.CryptoWalletProxy;
import api.services.UsersService;
import usersService.model.UserModel;
import usersService.repository.UsersServiceRepository;
import util.exceptions.ConflictException;
import util.exceptions.ForbiddenException;
import util.exceptions.InternalServerErrorException;
import util.exceptions.NoDataFoundException;
import util.exceptions.UnauthorizedException;

import org.springframework.transaction.annotation.Transactional;


@RestController
//@ComponentScan(basePackages = {"util", "util.exceptions"})
public class UsersServiceImplementation implements UsersService {

	@Autowired
	private UsersServiceRepository repo;
	
	@Autowired
	private BankAccountProxy bankAccountProxy;
	
	@Autowired
	private CryptoWalletProxy walletProxy;
	
	@Override
	public List<UserDto> getAllUsersForAuthentication() {
		List<UserModel> listOfModels = repo.findAll();
		
		if(listOfModels.isEmpty()) {
			throw new NoDataFoundException("No users found.");
		}
		
		List<UserDto> listOfDtos = new ArrayList<>();
		for(UserModel model : listOfModels) {
			listOfDtos.add(convertModelToDto(model));
		}
		
		return listOfDtos;
	}
	
	@Override
	public List<UserDto> getUsers(@RequestHeader("Authorization") String authorizationHeader) {
		String role = extractRoleFromAuthorizationHeader(authorizationHeader);
		
		if(role == null) {
			throw new UnauthorizedException("Unauthorized user.");
		}
		
		if("USER".equals(role)) {
			throw new ForbiddenException("Users do not have access to this service.");
		}
		
		List<UserModel> listOfModels = repo.findAll();
		
		if(listOfModels.isEmpty()) {
			throw new NoDataFoundException("No users found.");
		}
		
		List<UserDto> listOfDtos = new ArrayList<>();
	    for (UserModel model : listOfModels) {
	        listOfDtos.add(convertModelToDto(model));
	    }

	    return listOfDtos;

	}
	
	@Override
	public ResponseEntity<?> createAdmin(UserDto dto){
		try {
			if(repo.findByEmail(dto.getEmail()) != null) {
				throw new ConflictException("Admin with forwarded email already exists.");
			}
			dto.setRole("ADMIN");
			UserModel model = convertDtoToModel(dto);
			return ResponseEntity.status(201).body(repo.save(model));
			
		} catch(ConflictException ex) {
			throw ex;
		} catch(Exception ex) {
			throw new InternalServerErrorException("An unexpected error occurred while creating admin.");
		}
	}

	@Override
	public ResponseEntity<?> createUser(UserDto dto, @RequestHeader("Authorization") String authorizationHeader) {
	    String role = extractRoleFromAuthorizationHeader(authorizationHeader);
	    
	    if ("USER".equals(role)) {
	    	throw new ForbiddenException("User does not have access to this service.");
        }
	    
	    if (!"USER".equals(role) && !"ADMIN".equals(role) && !"OWNER".equals(role)) {
	    	throw new UnauthorizedException("Unregistered users do not have access to this service.");
	    }
	    
	    UserModel user = convertDtoToModel(dto);

	    try {
	        switch (role) {
	            case "ADMIN": {
	                if (!"USER".equals(dto.getRole())) {
	                	throw new ConflictException("Admin can only create users with the 'USER' role.");
	                }

	                if (repo.existsById(user.getId())) {
	                	throw new ConflictException("User with ID " + user.getId() + " already exists.");
	                }
	                
	                if (repo.existsByEmail(user.getEmail())) {
	                	throw new ConflictException("User with email " + user.getEmail() + " already exists.");
	                }

	                UserModel createdUser = repo.save(user);

	                BankAccountDto bankAccountDto = new BankAccountDto();
	                bankAccountDto.setEmail(dto.getEmail());
	                ResponseEntity<?> bankAccountResponse = bankAccountProxy.createBankAccount(bankAccountDto, authorizationHeader);
	                if (!bankAccountResponse.getStatusCode().is2xxSuccessful()) {
	                    repo.delete(createdUser);
	                    throw new InternalServerErrorException("Failed to create a bank account for the user.");
	                }

	                CryptoWalletDto cryptoWalletDto = new CryptoWalletDto();
	                cryptoWalletDto.setEmail(dto.getEmail());
	                ResponseEntity<?> cryptoWalletResponse = walletProxy.createWallet(cryptoWalletDto, authorizationHeader);
	                if (!cryptoWalletResponse.getStatusCode().is2xxSuccessful()) {
	                    repo.delete(createdUser);
	                    throw new InternalServerErrorException("Failed to create a crypto-wallet for the user.");
	                }
	                
	                return ResponseEntity.ok(createdUser);}

	            case "OWNER": {

	                if (!"USER".equals(dto.getRole()) && !"ADMIN".equals(dto.getRole())) {
	                    throw new ConflictException("Owner can only create useres with role 'USER' or 'ADMIN'.");
	                }
	                
	                if (repo.existsById(user.getId())) {
	                	throw new ConflictException("User with ID " + user.getId() + " already exists.");
	                }
	                
	                if (repo.existsByEmail(user.getEmail())) {
	                	throw new ConflictException("User with email " + user.getEmail() + " already exists.");
	                }

	                UserModel createdUser = repo.save(user);
	                
	                if("USER".equals(dto.getRole())) {
	                	BankAccountDto bankAccountDto = new BankAccountDto();
	                	bankAccountDto.setEmail(dto.getEmail());
	                	
	                	ResponseEntity<?> bankAccountResponse =
	                			bankAccountProxy.createBankAccountInternal(bankAccountDto);
	                	
	                	if(!bankAccountResponse.getStatusCode().is2xxSuccessful()) {
	                		repo.delete(createdUser);
	                		throw new InternalServerErrorException("Failed to create a bank account for the user.");
	                	}
	                	
	                	CryptoWalletDto cryptoWalletDto = new CryptoWalletDto();
	                	cryptoWalletDto.setEmail(dto.getEmail());
	                	
	                	ResponseEntity<?> cryptoWalletResponse = 
	                			walletProxy.createWalletInternal(cryptoWalletDto);
	                	
	                	if(!cryptoWalletResponse.getStatusCode().is2xxSuccessful()) {
	                		repo.delete(createdUser);
	                		throw new InternalServerErrorException("Failed to create a crypto-wallet for the user.");
	                	}
	                }
	                return new ResponseEntity<>(createdUser, HttpStatus.CREATED);}

	            default:
	                if ("OWNER".equals(user.getRole())) {
	                    if (repo.existsByRole("OWNER")) {
	                    	throw new ConflictException("A user with role 'OWNER' already exists.");
	                    }
	                }

	                if (repo.existsById(user.getId())) {
	                	throw new ConflictException("User with ID " + user.getId() + " already exists.");
	                }
	                
	                if (repo.existsByEmail(user.getEmail())) {
						throw new ConflictException("User with email " + user.getEmail() + " already exists.");
					}

	                UserModel createdUser = repo.save(user);
	                return new ResponseEntity<>(createdUser, HttpStatus.CREATED);
	        }
	    } catch (UnauthorizedException | ConflictException | InternalServerErrorException ex) {
	    	throw ex;
	    } catch(Exception e) {
	        e.printStackTrace();
	        throw new InternalServerErrorException("Unexpected error while creating a user: " + e.getClass().getSimpleName() + " - " + e.getMessage());
	    }
	}
	

	@Override
	@Transactional
	public ResponseEntity<?> updateUser(@PathVariable int id, @RequestBody UserDto dto, 
	        @RequestHeader("Authorization") String authorizationHeader) {
	    
	    String role = extractRoleFromAuthorizationHeader(authorizationHeader);
	    
	    if(role == null) {
	        throw new UnauthorizedException("Unauthorized role.");
	    }
	    
	    if("USER".equals(role)) {
	        throw new ForbiddenException("Users don't have access to this service.");
	    }
	    
	    UserModel user = repo.findById(id).orElse(null);
	    
	    if(user == null) {
	        throw new NoDataFoundException("User with ID " + id + " was not found.");
	    }
	    
	    if("ADMIN".equals(role) && !"USER".equals(user.getRole())) {
	        throw new ForbiddenException("Admins can only update users with the 'USER' role.");
	    }
	    
	    // Rola naloga ne sme da se menja
	    if(!user.getRole().equals(dto.getRole())) {
	        throw new ConflictException("User role cannot be changed. Each account has a fixed role. Create a new account with the desired role instead.");
	    }
	    
	    String oldEmail = user.getEmail();
	    String newEmail = dto.getEmail();

	    System.out.println("=== UPDATE USER START ===");
	    System.out.println("User ID: " + id);
	    System.out.println("Old email: " + oldEmail);
	    System.out.println("New email: " + newEmail);
	    System.out.println("User role: " + user.getRole());
	    System.out.println("Requested by role: " + role);
	    
	    UserModel existingUser = repo.findByEmail(newEmail);
	    if(existingUser != null && existingUser.getId() != user.getId()) {
	        throw new ConflictException("User with email " + newEmail + " already exists.");
	    }
	    
	    user.setEmail(dto.getEmail());
	    user.setPassword(dto.getPassword());

	    System.out.println("Saving user in UsersService...");
	    repo.save(user);
	    System.out.println("User saved in UsersService.");
	    
	    // Ako je USER nalog i promenjen je email, azuriraj i povezane entitete
	    if("USER".equals(user.getRole()) && !oldEmail.equals(newEmail)) {
	        UpdateEmailDto updateEmailDto = new UpdateEmailDto(oldEmail, newEmail);

	        System.out.println("Calling BankAccountService update...");
	        ResponseEntity<?> bankResponse = bankAccountProxy.updateBankAccountEmail(updateEmailDto);
	        System.out.println("BankAccountService update finished. Status: " + bankResponse.getStatusCode());
	        
	        if(!bankResponse.getStatusCode().is2xxSuccessful()) {
	            throw new InternalServerErrorException("Failed to update bank account email.");
	        }
	        
	        System.out.println("Calling CryptoWalletService update...");
	        ResponseEntity<?> walletResponse = walletProxy.updateWalletEmail(updateEmailDto);
	        System.out.println("CryptoWalletService update finished. Status: " + walletResponse.getStatusCode());
	        
	        if(!walletResponse.getStatusCode().is2xxSuccessful()) {
	            throw new InternalServerErrorException("Failed to update crypto wallet email.");
	        }
	    }

	    System.out.println("Returning updated user response...");
	    System.out.println("=== UPDATE USER END ===");
	    
	    return ResponseEntity.ok(convertModelToDto(user));
	}
	
	@Override
	public ResponseEntity<?> deleteUser(@PathVariable int id, @RequestHeader("Authorization") String authorizationHeader) {
		
		String role = extractRoleFromAuthorizationHeader(authorizationHeader);
		
		if(role == null) {
	        throw new UnauthorizedException("Unauthorized role.");
	    }
		
		if(!"OWNER".equals(role)) {
	        throw new ForbiddenException("Only owner can delete users.");
	    }
		
		UserModel user = repo.findById(id).orElse(null);
		
		if(user == null) {
			throw new NoDataFoundException("User with ID " + id + " was not found.");
		}
		
		if("USER".equals(user.getRole())) {
			ResponseEntity<Void> bankResponse = bankAccountProxy.deleteAccountInternal(user.getEmail());
			if(!bankResponse.getStatusCode().is2xxSuccessful()) {
				throw new InternalServerErrorException("Failed to delete bank account.");
			}
			
			ResponseEntity<Void> walletResponse = walletProxy.deleteWalletInternal(user.getEmail());
			if(!walletResponse.getStatusCode().is2xxSuccessful()) {
				throw new InternalServerErrorException("Failed to delete crypto wallet.");
			}
		}
		
		repo.deleteById(id);
		
		return ResponseEntity.ok("User with ID: " + id + " has been deleted.");
		
	}
	

	private String extractRoleFromAuthorizationHeader(String authorizationHeader) {
		try {
			String encodedCredentials = authorizationHeader.replaceFirst("Basic ", "");
			byte[] decodedBytes = Base64.decode(encodedCredentials.getBytes());
			String decodedCredentials = new String (decodedBytes);
			String[] credentials = decodedCredentials.split(":"); //podela na username i password
			String email = credentials[0]; //prvi deo predstavlja korisnicko ime odnosno email
			UserModel user = repo.findByEmail(email);
			if (user != null) {
				System.out.println("Extracted role: " + user.getRole());
				return user.getRole();
			} else {
				System.out.println("User not found for email: " + email);
				return null; // 
			}
			
		} catch (Exception e) {
			System.out.println("Error extractiong role: " + e.getMessage());
			return null;
		}
	}
	
	public String extractEmailFromAuthorizationHeader(String authorizationHeader) {
		String encodedCredentials = authorizationHeader.replaceFirst("Basic ", "");
		byte[] decodedBytes = Base64.decode(encodedCredentials.getBytes());
		String decodedCredentials = new String(decodedBytes);
		String[] credentials = decodedCredentials.split(":");
		String role = credentials[0]; // email se unosi kao username
		return role;
	}
	
	@Override
	 public Boolean getUser(String email) {
       UserModel user = repo.findByEmail(email);
       return user != null;
	}

	@Override
	public String getUsersRole(String email) {
       UserModel user = repo.findByEmail(email);
       if (user != null) {
           return user.getRole();
       } else {
           return "User not found";
       }
	}
	
	@Override
	public String getCurrentUserRole(String authorizationHeader) {
        String role = extractRoleFromAuthorizationHeader(authorizationHeader);
        if (role != null) {
            return role;
        } else {
            return "Unauthorized";
        }
    }
	
	@Override
	public String getCurrentUserEmail(String authorizationHeader) {
        String email = extractEmailFromAuthorizationHeader(authorizationHeader);
        if (email != null) {
            return email;
        } else {
            return "Unauthorized";
        }
    }
	
	@Override 
	public UserDto getUserForAuthentication(String email) {
		UserModel user = repo.findByEmail(email);
		
		if(user == null) {
			throw new NoDataFoundException("User with email: " + email + " was not found.");
		}
		
		return convertModelToDto(user);
	}
	
	public UserModel convertDtoToModel(UserDto dto) {
		return new UserModel(dto.getEmail(), dto.getPassword(), dto.getRole());
	}
	
	public UserDto convertModelToDto(UserModel model) {
		return new UserDto(model.getEmail(), model.getPassword(), model.getRole());
	}


	@Override
	public ResponseEntity<?> updateUser(UserDto dto) {
		// TODO Auto-generated method stub
		return null;
	}

}
