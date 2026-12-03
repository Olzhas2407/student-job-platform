package kz.studentjobs.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Map;

@Configuration
public class AccountConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    @Bean
    public UserDetailsService userDetailsService(PasswordEncoder encoder,
                                                 StudentAccountService students,
                                                 Environment environment) {
        // Keep Lab 5 staff accounts available only in the dev profile.
        Map<String, UserDetails> staff = environment.acceptsProfiles(Profiles.of("dev"))
                ? Map.of(
                        "recruiter", User.withUsername("recruiter")
                                .password(encoder.encode("student-dev")).roles("RECRUITER").build(),
                        "manager", User.withUsername("manager")
                                .password(encoder.encode("student-dev")).roles("MANAGER").build()
                )
                : Map.of();

        return username -> {
            String normalized = StudentAccountService.normalizeUsername(username);
            UserDetails devUser = staff.get(normalized);
            return devUser != null ? User.withUserDetails(devUser).build() : students.loadUser(normalized);
        };
    }
}
