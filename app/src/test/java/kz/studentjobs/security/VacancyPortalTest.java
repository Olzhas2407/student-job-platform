package kz.studentjobs.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import kz.studentjobs.config.Application;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.Map;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;

@SpringBootTest(classes = Application.class)
@AutoConfigureMockMvc
@ActiveProfiles({"dev", "test"})
class VacancyPortalTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    private static final String PORTAL = "/api/v1/portal";

    private RequestPostProcessor user(String name, String role) {
        return jwt().jwt(j -> j.subject(name)).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    private String student() throws Exception {
        String name = "portal_" + UUID.randomUUID().toString().replace("-", "").substring(0, 18);
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("username", name, "email", name + "@example.com",
                        "fullName", "Portal Test Student", "password", "test-password-2026"))))
                .andExpect(status().isCreated());
        return name;
    }

    @Test
    void vacancyApplicationIsOwnedAndOnlyManagerHasAllStudentApplications() throws Exception {
        String first = student(), second = student();
        String vacancyBody = json.writeValueAsString(Map.of("title", "Warehouse assistant", "company", "Test company",
                "location", "Astana", "salary", "200000 KZT", "description", "Student job"));
        mvc.perform(post(PORTAL + "/vacancies").with(user(first,"STUDENT"))
                .contentType(MediaType.APPLICATION_JSON).content(vacancyBody)).andExpect(status().isForbidden());
        String vacancy = json.readTree(mvc.perform(post(PORTAL + "/vacancies").with(user("recruiter","RECRUITER"))
                .contentType(MediaType.APPLICATION_JSON).content(vacancyBody)).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("id").asText();
        mvc.perform(get(PORTAL + "/vacancies").with(user(first,"STUDENT")))
                .andExpect(status().isOk()).andExpect(jsonPath("$[*].id",hasItem(vacancy)));
        String form = json.writeValueAsString(Map.of("university","Test university","studyYear",3,
                "phone","+70000000000","motivation","Available during summer"));
        String apply = PORTAL + "/vacancies/" + vacancy + "/apply";
        String id = json.readTree(mvc.perform(post(apply).with(user(first,"STUDENT"))
                .contentType(MediaType.APPLICATION_JSON).content(form)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT")).andReturn().getResponse().getContentAsString()).get("id").asText();
        mvc.perform(post(apply).with(user(first,"STUDENT")).contentType(MediaType.APPLICATION_JSON).content(form))
                .andExpect(status().isConflict());
        mvc.perform(get(PORTAL + "/my-applications").with(user(first,"STUDENT")))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(id))
                .andExpect(jsonPath("$[0].university").value("Test university"));
        mvc.perform(get(PORTAL + "/my-applications").with(user(second,"STUDENT")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get(PORTAL + "/applications").with(user(first,"STUDENT"))).andExpect(status().isForbidden());
        mvc.perform(get(PORTAL + "/applications").with(user("recruiter","RECRUITER"))).andExpect(status().isForbidden());
        mvc.perform(get(PORTAL + "/applications").with(user("manager","MANAGER")))
                .andExpect(status().isOk()).andExpect(jsonPath("$[*].id",hasItem(id)));
        mvc.perform(get("/api/v1/applications/" + id).with(user("recruiter","RECRUITER"))).andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/applications/" + id + "/submit").with(user(first,"STUDENT"))).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/applications/" + id + "/submit").with(user("recruiter","RECRUITER"))).andExpect(status().isForbidden());
        mvc.perform(post(PORTAL + "/vacancies/" + vacancy + "/close").with(user("recruiter","RECRUITER")))
                .andExpect(status().isNoContent());
        mvc.perform(post(apply).with(user(second,"STUDENT")).contentType(MediaType.APPLICATION_JSON).content(form))
                .andExpect(status().isNotFound());
        mvc.perform(get(PORTAL + "/vacancies").with(user(second,"STUDENT")))
                .andExpect(status().isOk()).andExpect(jsonPath("$[*].id",not(hasItem(vacancy))));
    }
}
