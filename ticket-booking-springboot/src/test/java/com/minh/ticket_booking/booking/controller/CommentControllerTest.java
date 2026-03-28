package com.minh.ticket_booking.booking.controller;

import tools.jackson.databind.ObjectMapper;
import com.minh.ticket_booking.auth.config.properties.SecurityProperties;
import com.minh.ticket_booking.auth.security.*;
import com.minh.ticket_booking.booking.dto.request.CreateCommentRequest;
import com.minh.ticket_booking.booking.dto.response.CommentResponse;
import com.minh.ticket_booking.booking.service.CommentService;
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

import java.time.Instant;
import java.util.*;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(CommentController.class)
@AutoConfigureMockMvc(addFilters = false)
class CommentControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @MockitoBean private CommentService commentService;
    @MockitoBean private JwtTokenProvider jwtTokenProvider;
    @MockitoBean private JwtAuthenticationFilter jwtAuthenticationFilter;
    @MockitoBean private JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint;
    @MockitoBean private AccessDeniedHandlerImpl accessDeniedHandler;
    @MockitoBean private CustomUserDetailsService customUserDetailsService;
    @MockitoBean private SecurityProperties securityProperties;

    private UserPrincipal userPrincipal;
    private UUID eventId;
    private CommentResponse sampleComment;

    @BeforeEach
    void setUp() {
        userPrincipal = new UserPrincipal(
                UUID.randomUUID(), "user@test.com", "pass", "John", "Doe",
                true, true, true, false,
                List.of(new SimpleGrantedAuthority("ROLE_USER")));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(userPrincipal, null, userPrincipal.getAuthorities()));

        eventId = UUID.randomUUID();
        sampleComment = CommentResponse.builder()
                .id(UUID.randomUUID())
                .userId(userPrincipal.getId())
                .userName("John Doe")
                .content("Great event!")
                .rating(5)
                .badgeType("VIP")
                .badgeLabel("VIP Attendee")
                .edited(false)
                .replies(Collections.emptyList())
                .createdAt(Instant.now())
                .build();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Nested
    @DisplayName("GET /api/v1/events/{eventId}/comments")
    class GetComments {
        @Test
        void shouldReturnComments() throws Exception {
            when(commentService.getCommentsByEvent(eq(eventId), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(sampleComment)));

            mockMvc.perform(get("/api/v1/events/" + eventId + "/comments"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content[0].content").value("Great event!"))
                    .andExpect(jsonPath("$.content[0].badgeType").value("VIP"));
        }
    }

    @Nested
    @DisplayName("GET /api/v1/events/{eventId}/comments/rating")
    class GetRating {
        @Test
        void shouldReturnAverageRating() throws Exception {
            when(commentService.getAverageRating(eventId)).thenReturn(4.5);

            mockMvc.perform(get("/api/v1/events/" + eventId + "/comments/rating"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.averageRating").value(4.5));
        }

        @Test
        void shouldReturnZeroWhenNoRating() throws Exception {
            when(commentService.getAverageRating(eventId)).thenReturn(null);

            mockMvc.perform(get("/api/v1/events/" + eventId + "/comments/rating"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.averageRating").value(0.0));
        }
    }

    @Nested
    @DisplayName("POST /api/v1/events/{eventId}/comments")
    class CreateComment {
        @Test
        void shouldCreateComment() throws Exception {
            CreateCommentRequest request = new CreateCommentRequest();
            request.setContent("Awesome!");
            request.setRating(5);

            when(commentService.createComment(eq(eventId), any(CreateCommentRequest.class), any()))
                    .thenReturn(sampleComment);

            mockMvc.perform(post("/api/v1/events/" + eventId + "/comments")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.content").value("Great event!"));
        }
    }

    @Nested
    @DisplayName("PUT /api/v1/events/{eventId}/comments/{commentId}")
    class UpdateComment {
        @Test
        void shouldUpdateComment() throws Exception {
            CommentResponse updated = CommentResponse.builder()
                    .id(sampleComment.getId()).content("Updated!").edited(true)
                    .replies(Collections.emptyList()).build();
            when(commentService.updateComment(sampleComment.getId(), "Updated!", userPrincipal.getId()))
                    .thenReturn(updated);

            mockMvc.perform(put("/api/v1/events/" + eventId + "/comments/" + sampleComment.getId())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"content\":\"Updated!\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content").value("Updated!"))
                    .andExpect(jsonPath("$.edited").value(true));
        }
    }

    @Nested
    @DisplayName("DELETE /api/v1/events/{eventId}/comments/{commentId}")
    class DeleteComment {
        @Test
        void shouldDeleteComment() throws Exception {
            doNothing().when(commentService).deleteComment(sampleComment.getId(), userPrincipal.getId());

            mockMvc.perform(delete("/api/v1/events/" + eventId + "/comments/" + sampleComment.getId()))
                    .andExpect(status().isNoContent());

            verify(commentService).deleteComment(sampleComment.getId(), userPrincipal.getId());
        }
    }
}
