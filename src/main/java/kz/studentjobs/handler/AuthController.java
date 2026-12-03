package kz.studentjobs.handler;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;

import jakarta.validation.Valid;

import kz.studentjobs.security.TokenService;
import kz.studentjobs.config.StudentAccountService;
import kz.studentjobs.config.StudentDetails;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final TokenService tokenService;
    private final StudentAccountService students;

    public AuthController(
            AuthenticationManager authenticationManager,
            TokenService tokenService,
            StudentAccountService students
    ) {
        this.authenticationManager =
                authenticationManager;

        this.tokenService =
                tokenService;
        this.students = students;
    }

    @Operation(summary = "Register a student account")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Student registered"),
            @ApiResponse(responseCode = "400", description = "Validation error"),
            @ApiResponse(responseCode = "409", description = "Username or email already exists")
    })
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public StudentDetails register(@Valid @RequestBody RegisterStudentRequest request) {
        return students.register(request.username(), request.email(), request.fullName(), request.password());
    }

    @Operation(summary = "Login and receive JWT")
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "Login successful"
            ),
            @ApiResponse(
                    responseCode = "400",
                    description = "Validation error"
            ),
            @ApiResponse(
                    responseCode = "401",
                    description = "Bad username or password"
            )
    })
    @PostMapping("/login")
    public LoginResponse login(
            @Valid @RequestBody LoginRequest request
    ) {

        Authentication authentication =
                authenticationManager.authenticate(
                        UsernamePasswordAuthenticationToken
                                .unauthenticated(
                                        request.username(),
                                        request.password()
                                )
                );

        String token =
                tokenService.issue(authentication);

        return new LoginResponse(
                token,
                "Bearer",
                TokenService.EXPIRES_IN
        );
    }
}