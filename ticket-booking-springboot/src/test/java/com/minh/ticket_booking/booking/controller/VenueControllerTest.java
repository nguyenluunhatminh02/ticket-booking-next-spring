package com.minh.ticket_booking.booking.controller;

import com.minh.ticket_booking.auth.config.properties.SecurityProperties;
import com.minh.ticket_booking.auth.security.*;
import tools.jackson.databind.ObjectMapper;
import com.minh.ticket_booking.auth.security.UserPrincipal;
import com.minh.ticket_booking.booking.dto.request.CreateVenueRequest;
import com.minh.ticket_booking.booking.entity.Venue;
import com.minh.ticket_booking.booking.repository.VenueRepository;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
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

@WebMvcTest(VenueController.class)
@AutoConfigureMockMvc(addFilters = false)
class VenueControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @MockitoBean private VenueRepository venueRepository;
    @MockitoBean private JwtTokenProvider jwtTokenProvider;
    @MockitoBean private JwtAuthenticationFilter jwtAuthenticationFilter;
    @MockitoBean private JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint;
    @MockitoBean private AccessDeniedHandlerImpl accessDeniedHandler;
    @MockitoBean private CustomUserDetailsService customUserDetailsService;
    @MockitoBean private SecurityProperties securityProperties;

    private UUID venueId;
    private Venue testVenue;
    private UserPrincipal adminPrincipal;

    @BeforeEach
    void setUp() {
        venueId = UUID.randomUUID();
        testVenue = Venue.builder()
                .id(venueId)
                .name("Opera House")
                .address("1 Main St")
                .city("Saigon")
                .country("VN")
                .capacity(800)
                .build();

        adminPrincipal = new UserPrincipal(
                UUID.randomUUID(), "admin@test.com", "pass", "Admin", "User",
                true, true, true, false,
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(adminPrincipal, null, adminPrincipal.getAuthorities()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Nested
    @DisplayName("GET /api/v1/venues")
    class ListVenues {
        @Test
        void shouldListAllVenues() throws Exception {
            when(venueRepository.findAll()).thenReturn(List.of(testVenue));

            mockMvc.perform(get("/api/v1/venues"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].name").value("Opera House"))
                    .andExpect(jsonPath("$[0].city").value("Saigon"));
        }
    }

    @Nested
    @DisplayName("GET /api/v1/venues/{venueId}")
    class GetVenue {
        @Test
        void shouldReturnVenueById() throws Exception {
            when(venueRepository.findById(venueId)).thenReturn(Optional.of(testVenue));

            mockMvc.perform(get("/api/v1/venues/{venueId}", venueId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.name").value("Opera House"))
                    .andExpect(jsonPath("$.capacity").value(800));
        }

        @Test
        void shouldReturn404WhenVenueNotFound() throws Exception {
            UUID missingId = UUID.randomUUID();
            when(venueRepository.findById(missingId)).thenReturn(Optional.empty());

            mockMvc.perform(get("/api/v1/venues/{venueId}", missingId))
                    .andExpect(status().isNotFound());
        }
    }

    @Nested
    @DisplayName("POST /api/v1/venues")
    class CreateVenue {
        @Test
        void shouldCreateVenue() throws Exception {
            when(venueRepository.save(any(Venue.class))).thenAnswer(inv -> {
                Venue v = inv.getArgument(0);
                v.setId(UUID.randomUUID());
                return v;
            });

            CreateVenueRequest request = CreateVenueRequest.builder()
                    .name("New Venue")
                    .address("123 Test St")
                    .city("Hanoi")
                    .country("VN")
                    .capacity(500)
                    .build();

            mockMvc.perform(post("/api/v1/venues")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.name").value("New Venue"))
                    .andExpect(jsonPath("$.city").value("Hanoi"));
        }
    }

    @Nested
    @DisplayName("DELETE /api/v1/venues/{venueId}")
    class DeleteVenue {
        @Test
        void shouldDeleteVenue() throws Exception {
            when(venueRepository.existsById(venueId)).thenReturn(true);
            doNothing().when(venueRepository).deleteById(venueId);

            mockMvc.perform(delete("/api/v1/venues/{venueId}", venueId))
                    .andExpect(status().isNoContent());

            verify(venueRepository).deleteById(venueId);
        }

        @Test
        void shouldReturn404WhenDeletingNonExistentVenue() throws Exception {
            UUID missingId = UUID.randomUUID();
            when(venueRepository.existsById(missingId)).thenReturn(false);

            mockMvc.perform(delete("/api/v1/venues/{venueId}", missingId))
                    .andExpect(status().isNotFound());
        }
    }
}
