package kz.studentjobs.handler;

import com.fasterxml.jackson.databind.ObjectMapper;

import kz.studentjobs.config.Application;
import kz.studentjobs.config.ApplicationDetails;
import kz.studentjobs.config.ApplicationService;
import kz.studentjobs.domain.ApplicationNotFound;
import kz.studentjobs.domain.DuplicateApplication;
import kz.studentjobs.security.SecurityConfig;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;

import org.springframework.http.MediaType;

import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;

import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ApplicationController.class)
@ContextConfiguration(classes = Application.class)
@Import({SecurityConfig.class, CorrelationFilter.class})
class ApplicationControllerTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private ApplicationService service;

    @MockitoBean
    private JwtDecoder jwtDecoder;


    @Test
    void createReturns201() throws Exception {

        UUID id = UUID.randomUUID();

        when(
                service.register(
                        any(),
                        eq("APP-1042"),
                        eq("Warehouse application")
                )
        ).thenReturn(
                new ApplicationDetails(
                        id,
                        "APP-1042",
                        "DRAFT",
                        "Warehouse application"
                )
        );

        CreateApplicationRequest request =
                new CreateApplicationRequest(
                        "APP-1042",
                        "Warehouse application"
                );

        mvc.perform(
                        post("/api/v1/applications")
                                .with(
                                        jwt()
                                                .jwt(j -> j.subject("recruiter"))
                                                .authorities(
                                                        new SimpleGrantedAuthority(
                                                                "ROLE_RECRUITER"
                                                        )
                                                )
                                )
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(request)
                                )
                )
                .andExpect(status().isCreated())
                .andExpect(
                        header().string(
                                "Location",
                                "/api/v1/applications/" + id
                        )
                )
                .andExpect(
                        jsonPath("$.id")
                                .value(id.toString())
                )
                .andExpect(
                        jsonPath("$.businessKey")
                                .value("APP-1042")
                )
                .andExpect(
                        jsonPath("$.status")
                                .value("DRAFT")
                )
                .andExpect(
                        jsonPath("$.title")
                                .value("Warehouse application")
                );
    }


    @Test
    void blankTitleReturns400AndDoesNotCallService()
            throws Exception {

        CreateApplicationRequest request =
                new CreateApplicationRequest(
                        "APP-1042",
                        "   "
                );

        mvc.perform(
                        post("/api/v1/applications")
                                .with(
                                        jwt()
                                                .jwt(j -> j.subject("recruiter"))
                                                .authorities(
                                                        new SimpleGrantedAuthority(
                                                                "ROLE_RECRUITER"
                                                        )
                                                )
                                )
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(request)
                                )
                )
                .andExpect(status().isBadRequest())
                .andExpect(
                        jsonPath("$.code")
                                .value("VALIDATION")
                )
                .andExpect(
                        jsonPath("$.message")
                                .value(
                                        org.hamcrest.Matchers
                                                .containsString("title")
                                )
                );

        verify(
                service,
                never()
        ).register(
                any(),
                any(),
                any()
        );
    }


    @Test
    void missingApplicationReturns404()
            throws Exception {

        UUID id = UUID.randomUUID();

        when(
                service.findById(id)
        ).thenThrow(
                new ApplicationNotFound(id)
        );

        mvc.perform(
                        get(
                                "/api/v1/applications/" + id
                        )
                                .with(
                                        jwt()
                                                .jwt(j -> j.subject("recruiter"))
                                                .authorities(
                                                        new SimpleGrantedAuthority(
                                                                "ROLE_RECRUITER"
                                                        )
                                                )
                                )
                )
                .andExpect(status().isNotFound())
                .andExpect(
                        jsonPath("$.code")
                                .value("NOT_FOUND")
                );
    }


    @Test
    void duplicateReturns409()
            throws Exception {

        when(
                service.register(
                        any(),
                        eq("APP-1042"),
                        eq("Warehouse application")
                )
        ).thenThrow(
                new DuplicateApplication(
                        "APP-1042"
                )
        );

        CreateApplicationRequest request =
                new CreateApplicationRequest(
                        "APP-1042",
                        "Warehouse application"
                );

        mvc.perform(
                        post("/api/v1/applications")
                                .with(
                                        jwt()
                                                .jwt(j -> j.subject("recruiter"))
                                                .authorities(
                                                        new SimpleGrantedAuthority(
                                                                "ROLE_RECRUITER"
                                                        )
                                                )
                                )
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(request)
                                )
                )
                .andExpect(status().isConflict())
                .andExpect(
                        jsonPath("$.code")
                                .value("DUPLICATE")
                );
    }


    @Test
    void invalidUuidReturns400()
            throws Exception {

        mvc.perform(
                        get(
                                "/api/v1/applications/APP-1042"
                        )
                                .with(
                                        jwt()
                                                .jwt(j -> j.subject("recruiter"))
                                                .authorities(
                                                        new SimpleGrantedAuthority(
                                                                "ROLE_RECRUITER"
                                                        )
                                                )
                                )
                )
                .andExpect(status().isBadRequest())
                .andExpect(
                        jsonPath("$.code")
                                .value("VALIDATION")
                )
                .andExpect(
                        jsonPath("$.message")
                                .value("id must be a UUID")
                );
    }


    @Test
    void correlationIdIsReturned()
            throws Exception {

        CreateApplicationRequest request =
                new CreateApplicationRequest(
                        "APP-1042",
                        ""
                );

        mvc.perform(
                        post("/api/v1/applications")
                                .with(
                                        jwt()
                                                .jwt(j -> j.subject("recruiter"))
                                                .authorities(
                                                        new SimpleGrantedAuthority(
                                                                "ROLE_RECRUITER"
                                                        )
                                                )
                                )
                                .header(
                                        "X-Correlation-Id",
                                        "test-123"
                                )
                                .contentType(
                                        MediaType.APPLICATION_JSON
                                )
                                .content(
                                        objectMapper.writeValueAsString(request)
                                )
                )
                .andExpect(status().isBadRequest())
                .andExpect(
                        jsonPath("$.correlationId")
                                .value("test-123")
                );
    }


    @Test
    void noTokenReturns401()
            throws Exception {

        UUID id = UUID.randomUUID();

        mvc.perform(
                        get(
                                "/api/v1/applications/" + id
                        )
                )
                .andExpect(
                        status().isUnauthorized()
                )
                .andExpect(
                        jsonPath("$.code")
                                .value("UNAUTHENTICATED")
                )
                .andExpect(
                        jsonPath("$.message")
                                .value("valid token required")
                );

        verify(
                service,
                never()
        ).findById(any());
    }


    @Test
    void recruiterCannotSubmit()
            throws Exception {

        UUID id = UUID.randomUUID();

        mvc.perform(
                        post(
                                "/api/v1/applications/"
                                        + id
                                        + "/submit"
                        )
                                .with(
                                        jwt()
                                                .jwt(
                                                        j -> j.subject(
                                                                "recruiter"
                                                        )
                                                )
                                                .authorities(
                                                        new SimpleGrantedAuthority(
                                                                "ROLE_RECRUITER"
                                                        )
                                                )
                                )
                )
                .andExpect(
                        status().isForbidden()
                )
                .andExpect(
                        jsonPath("$.code")
                                .value("FORBIDDEN")
                )
                .andExpect(
                        jsonPath("$.message")
                                .value(
                                        "not allowed for your role"
                                )
                );

        verify(
                service,
                never()
        ).submit(
                any(),
                any()
        );
    }


    @Test
    void managerCanSubmit()
            throws Exception {

        UUID id = UUID.randomUUID();

        when(
                service.submit(
                        id,
                        "manager"
                )
        ).thenReturn(
                new ApplicationDetails(
                        id,
                        "APP-9001",
                        "SUBMITTED",
                        "Defense application"
                )
        );

        mvc.perform(
                        post(
                                "/api/v1/applications/"
                                        + id
                                        + "/submit"
                        )
                                .with(
                                        jwt()
                                                .jwt(
                                                        j -> j.subject(
                                                                "manager"
                                                        )
                                                )
                                                .authorities(
                                                        new SimpleGrantedAuthority(
                                                                "ROLE_MANAGER"
                                                        )
                                                )
                                )
                )
                .andExpect(
                        status().isOk()
                )
                .andExpect(
                        jsonPath("$.id")
                                .value(id.toString())
                )
                .andExpect(
                        jsonPath("$.businessKey")
                                .value("APP-9001")
                )
                .andExpect(
                        jsonPath("$.status")
                                .value("SUBMITTED")
                )
                .andExpect(
                        jsonPath("$.title")
                                .value("Defense application")
                );

        verify(service)
                .submit(
                        id,
                        "manager"
                );
    }

    @Test
    void correlationHeaderIsEchoedOnSuccess() throws Exception {
        UUID id = UUID.randomUUID();
        when(service.findById(id)).thenReturn(new ApplicationDetails(id, "APP-1042", "DRAFT", "test"));
        mvc.perform(get("/api/v1/applications/" + id)
                .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_RECRUITER")))
                .header(CorrelationFilter.HEADER, "studentjobs-4421"))
                .andExpect(status().isOk())
                .andExpect(header().string(CorrelationFilter.HEADER, "studentjobs-4421"));
    }

    @Test
    void noHeaderGetsOneUuidSharedWith401Body() throws Exception {
        var result = mvc.perform(get("/api/v1/applications/" + UUID.randomUUID()))
                .andExpect(status().isUnauthorized())
                .andReturn().getResponse();
        String id = result.getHeader(CorrelationFilter.HEADER);
        org.junit.jupiter.api.Assertions.assertEquals(id, UUID.fromString(id).toString());
        org.junit.jupiter.api.Assertions.assertEquals(id,
                objectMapper.readTree(result.getContentAsString()).get("correlationId").asText());
    }

    @Test
    void tooLongOrWhitespaceHeaderIsReplacedIn400() throws Exception {
        for (String invalid : new String[]{"x".repeat(65), "bad id", " "}) {
            var result = mvc.perform(post("/api/v1/applications")
                    .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_RECRUITER")))
                    .header(CorrelationFilter.HEADER, invalid)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{}"))
                    .andExpect(status().isBadRequest())
                    .andReturn().getResponse();
            String id = result.getHeader(CorrelationFilter.HEADER);
            org.junit.jupiter.api.Assertions.assertEquals(id, UUID.fromString(id).toString());
            org.junit.jupiter.api.Assertions.assertEquals(id,
                    objectMapper.readTree(result.getContentAsString()).get("correlationId").asText());
        }
    }

    @Test
    void security403UsesSameCorrelationId() throws Exception {
        mvc.perform(post("/api/v1/applications/" + UUID.randomUUID() + "/submit")
                .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_RECRUITER")))
                .header(CorrelationFilter.HEADER, "studentjobs-denied"))
                .andExpect(status().isForbidden())
                .andExpect(header().string(CorrelationFilter.HEADER, "studentjobs-denied"))
                .andExpect(jsonPath("$.correlationId").value("studentjobs-denied"));
    }
}