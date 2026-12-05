package com.maxgarfinkel.recipes.devauth;

import com.maxgarfinkel.recipes.SecurityConfig;
import com.maxgarfinkel.recipes.unit.UnitController;
import com.maxgarfinkel.recipes.unit.UnitService;
import com.maxgarfinkel.recipes.user.AppUserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.ArgumentMatchers.anyString;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The real security chain under the dev profile: the dev token gets in as the dev user, nothing else does. */
@WebMvcTest(UnitController.class)
@Import({SecurityConfig.class, DevAuthConfig.class, DevAuthGuard.class})
@ActiveProfiles("dev")
@TestPropertySource(properties = "spring.datasource.url=jdbc:postgresql://localhost:5432/mydatabase")
class DevAuthWebMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private UnitService unitService;

    @MockBean
    private AppUserService appUserService;

    @Test
    void devTokenIsAcceptedAsTheDevUser() throws Exception {
        given(unitService.getUnitsAsDtos()).willReturn(List.of());

        mockMvc.perform(get("/api/v1/unit/").header(AUTHORIZATION, "Bearer " + DevJwtDecoder.TOKEN))
                .andExpect(status().isOk());

        verify(appUserService).findOrCreate(DevJwtDecoder.SUBJECT, DevJwtDecoder.NAME);
    }

    @Test
    void otherTokensAreRejected() throws Exception {
        mockMvc.perform(get("/api/v1/unit/").header(AUTHORIZATION, "Bearer some-auth0-token"))
                .andExpect(status().isUnauthorized());

        verify(appUserService, never()).findOrCreate(anyString(), anyString());
    }

    @Test
    void requestsWithoutATokenAreRejected() throws Exception {
        mockMvc.perform(get("/api/v1/unit/"))
                .andExpect(status().isUnauthorized());
    }
}
