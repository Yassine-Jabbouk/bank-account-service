package net.yassine.creditservice;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.startsWith;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Checks the rights required by the specification, on the server side. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:credit-test",
        "eureka.client.enabled=false",
        "spring.cloud.discovery.enabled=false"})
@AutoConfigureMockMvc
class CreditSecurityTest {
    @Autowired
    MockMvc mvc;

    static JwtRequestPostProcessor user(String sub, String username, String role) {
        return jwt().jwt(j -> j.subject(sub).claim("preferred_username", username).claim("name", username))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    static final JwtRequestPostProcessor CLIENT1 = user("id-client1", "client1", "CLIENT");
    static final JwtRequestPostProcessor CLIENT2 = user("id-client2", "client2", "CLIENT");
    static final JwtRequestPostProcessor ADVISOR = user("id-adv", "conseiller1", "CONSEILLER");

    private String submit(JwtRequestPostProcessor who) throws Exception {
        String json = mvc.perform(post("/api/credit-requests").with(who).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\": 50000, \"durationMonths\": 24}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.channel").value("WEB"))
                .andExpect(jsonPath("$.reference").value(startsWith("CR-")))
                .andReturn().getResponse().getContentAsString();
        return json.replaceAll(".*\"reference\":\"([^\"]+)\".*", "$1");
    }

    @Test
    void anonymousIsRejected() throws Exception {
        mvc.perform(get("/api/credit-requests/mine")).andExpect(status().isUnauthorized());
    }

    @Test
    void anotherClientCannotReadTheRequest() throws Exception {
        String ref = submit(CLIENT1);
        mvc.perform(get("/api/credit-requests/" + ref).with(CLIENT1)).andExpect(status().isOk());
        mvc.perform(get("/api/credit-requests/" + ref).with(CLIENT2)).andExpect(status().isForbidden());
        mvc.perform(get("/api/credit-requests/" + ref).with(ADVISOR)).andExpect(status().isOk());
    }

    @Test
    void clientCannotSeeDashboardNorDecide() throws Exception {
        String ref = submit(CLIENT1);
        mvc.perform(get("/api/credit-requests/stats").with(CLIENT1)).andExpect(status().isForbidden());
        mvc.perform(get("/api/credit-requests").with(CLIENT1)).andExpect(status().isForbidden());
        mvc.perform(put("/api/credit-requests/" + ref + "/decision").with(CLIENT1)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"decision\":\"ACCEPT\",\"reason\":\"ok\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void advisorDecidesOnceWithAReason() throws Exception {
        String ref = submit(CLIENT1);
        mvc.perform(put("/api/credit-requests/" + ref + "/decision").with(ADVISOR)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"decision\":\"REJECT\",\"reason\":\"\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/credit-requests/" + ref + "/decision").with(ADVISOR)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"decision\":\"REJECT\",\"reason\":\"Taux d'endettement trop élevé\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.decidedBy").value("conseiller1"));
        mvc.perform(put("/api/credit-requests/" + ref + "/decision").with(ADVISOR)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"decision\":\"ACCEPT\",\"reason\":\"changement\"}"))
                .andExpect(status().isConflict());
        mvc.perform(get("/api/credit-requests/" + ref).with(CLIENT1))
                .andExpect(jsonPath("$.status").value("REJECTED"));
    }

    @Test
    void invalidAmountIsRefused() throws Exception {
        mvc.perform(post("/api/credit-requests").with(CLIENT1).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\": 10, \"durationMonths\": 24}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void mcpEndpointIsReservedToTheBot() throws Exception {
        mvc.perform(post("/mcp").with(CLIENT1)).andExpect(status().isForbidden());
    }
}
