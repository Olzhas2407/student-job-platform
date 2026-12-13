package kz.studentjobs.config;

import java.util.UUID;

public record StudentDetails(
        UUID id,
        String username,
        String email,
        String fullName,
        String role
) {
}
