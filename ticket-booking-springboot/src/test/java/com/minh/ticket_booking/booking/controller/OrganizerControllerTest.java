package com.minh.ticket_booking.booking.controller;

import tools.jackson.databind.ObjectMapper;
import com.minh.ticket_booking.auth.config.properties.SecurityProperties;
import com.minh.ticket_booking.auth.security.*;
import com.minh.ticket_booking.booking.dto.request.CreateOrganizerRequest;
import com.minh.ticket_booking.booking.dto.response.OrganizerResponse;
import com.minh.ticket_booking.booking.service.OrganizerService;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.*;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(OrganizerController.class)
@AutoConfigureMockMvc(addFilters = false)
class OrganizerControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @MockitoBean private OrganizerService organizerService;
    @MockitoBean private JwtTokenProvider jwtTokenProvider;
    @MockitoBean private JwtAuthenticationFilter jwtAuthenticationFilter;
    @MockitoBean private JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint;
    @MockitoBean private AccessDeniedHandlerImpl accessDeniedHandler;
    @MockitoBean private CustomUserDetailsService customUserDetailsService;
    @MockitoBean private SecurityProperties securityProperties;

    private UserPrincipal userPrincipal;
    private OrganizerResponse sampleOrganizer;
    private UUID organizerId;

    @BeforeEach
    void setUp() {
        userPrincipal = new UserPrincipal(
                UUID.randomUUID(), "user@test.com", "pass", "John", "Doe",
                true, true, true, false,
                List.of(new SimpleGrantedAuthority("ROLE_USER")));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(userPrincipal, null, userPrincipal.getAuthorities()));

        organizerId = UUID.randomUUID();
        sampleOrganizer = OrganizerResponse.builder()
                .id(organizerId)
                .userId(userPrincipal.getId())
                .name("Live Events Co")
                .description("Best events")
                .followerCount(100L)
                .verified(false)
                .following(false)
                .build();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Nested
    @DisplayName("GET /api/v1/organizers")
    class ListOrganizers {
        @Test
        void shouldListOrganizers() throws Exception {
            when(organizerService.listOrganizers(isNull(), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(sampleOrganizer)));

            mockMvc.perform(get("/api/v1/organizers"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content[0].name").value("Live Events Co"))
                    .andExpect(jsonPath("$.content[0].followerCount").value(100));
        }

        @Test
        void shouldSearchOrganizers() throws Exception {
            when(organizerService.listOrganizers(eq("Live"), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(sampleOrganizer)));

            mockMvc.perform(get("/api/v1/organizers").param("search", "Live"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content").isArray());
        }
    }

    @Nested
    @DisplayName("GET /api/v1/organizers/{id}")
    class GetOrganizer {
        @Test
        void shouldReturnOrganizer() throws Exception {
            when(organizerService.getOrganizer(organizerId, userPrincipal.getId()))
                    .thenReturn(sampleOrganizer);

            mockMvc.perform(get("/api/v1/organizers/" + organizerId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.name").value("Live Events Co"));
        }
    }

    @Nested
    @DisplayName("POST /api/v1/organizers")
    class CreateOrganizer {
        @Test
        void shouldCreateOrganizer() throws Exception {
            CreateOrganizerRequest request = new CreateOrganizerRequest();
            request.setName("New Org");

            when(organizerService.createOrganizer(any(CreateOrganizerRequest.class), any()))
                    .thenReturn(sampleOrganizer);

            mockMvc.perform(post("/api/v1/organizers")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.name").value("Live Events Co"));
        }
    }

    @Nested
    @DisplayName("PUT /api/v1/organizers/{id}")
    class UpdateOrganizer {
        @Test
        void shouldUpdateOrganizer() throws Exception {
            CreateOrganizerRequest request = new CreateOrganizerRequest();
            request.setName("Updated Org");

            OrganizerResponse updated = OrganizerResponse.builder()
                    .id(organizerId).name("Updated Org").followerCount(100L).build();
            when(organizerService.updateOrganizer(eq(organizerId), any(), eq(userPrincipal.getId())))
                    .thenReturn(updated);

            mockMvc.perform(put("/api/v1/organizers/" + organizerId)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.name").value("Updated Org"));
        }
    }

    @Nested
    @DisplayName("POST /api/v1/organizers/{id}/follow")
    class FollowOrganizer {
        @Test
        void shouldFollowOrganizer() throws Exception {
            OrganizerResponse followed = OrganizerResponse.builder()
                    .id(organizerId).name("Live Events Co").followerCount(101L).following(true).build();
            when(organizerService.followOrganizer(eq(organizerId), any())).thenReturn(followed);

            mockMvc.perform(post("/api/v1/organizers/" + organizerId + "/follow"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.following").value(true))
                    .andExpect(jsonPath("$.followerCount").value(101));
        }
    }

    @Nested
    @DisplayName("DELETE /api/v1/organizers/{id}/follow")
    class UnfollowOrganizer {
        @Test
        void shouldUnfollowOrganizer() throws Exception {
            OrganizerResponse unfollowed = OrganizerResponse.builder()
                    .id(organizerId).name("Live Events Co").followerCount(99L).following(false).build();
            when(organizerService.unfollowOrganizer(eq(organizerId), any())).thenReturn(unfollowed);

            mockMvc.perform(delete("/api/v1/organizers/" + organizerId + "/follow"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.following").value(false))
                    .andExpect(jsonPath("$.followerCount").value(99));
        }
    }
}
