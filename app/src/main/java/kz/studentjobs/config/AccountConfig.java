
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
    public UserDetailsService userDetailsService(
            PasswordEncoder encoder,
            StudentAccountService students,
            Environment environment) {

        Map<String, UserDetails> staff;

        if (environment.acceptsProfiles(Profiles.of("prod"))) {

            String recruiterPassword =
                    environment.getRequiredProperty("CSS_RECRUITER_PASSWORD");

            String managerPassword =
                    environment.getRequiredProperty("CSS_MANAGER_PASSWORD");

            if (recruiterPassword.length() < 16
                    || managerPassword.length() < 16
                    || recruiterPassword.equals(managerPassword)) {
                throw new IllegalStateException(
                        "Production staff passwords must be strong and different"
                );
            }

            staff = Map.of(
                    "recruiter", User.withUsername("recruiter")
                            .password(encoder.encode(recruiterPassword))
                            .roles("RECRUITER")
                            .build(),

                    "manager", User.withUsername("manager")
                            .password(encoder.encode(managerPassword))
                            .roles("MANAGER")
                            .build()
            );

        } else if (environment.acceptsProfiles(Profiles.of("dev"))) {

            staff = Map.of(
                    "recruiter", User.withUsername("recruiter")
                            .password(encoder.encode("student-dev"))
                            .roles("RECRUITER")
                            .build(),

                    "manager", User.withUsername("manager")
                            .password(encoder.encode("student-dev"))
                            .roles("MANAGER")
                            .build()
            );

        } else {
            staff = Map.of();
        }

        return username -> {
            String normalized =
                    StudentAccountService.normalizeUsername(username);

            UserDetails staffUser = staff.get(normalized);

            return staffUser != null
                    ? User.withUserDetails(staffUser).build()
                    : students.loadUser(normalized);
        };
    }
}
