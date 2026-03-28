package com.minh.ticket_booking.booking.service;

import com.minh.ticket_booking.auth.entity.User;
import com.minh.ticket_booking.auth.exception.ResourceNotFoundException;
import com.minh.ticket_booking.booking.dto.request.CreateOrganizerRequest;
import com.minh.ticket_booking.booking.dto.response.OrganizerResponse;
import com.minh.ticket_booking.booking.entity.Organizer;
import com.minh.ticket_booking.booking.entity.OrganizerFollower;
import com.minh.ticket_booking.booking.repository.OrganizerFollowerRepository;
import com.minh.ticket_booking.booking.repository.OrganizerRepository;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.*;

import java.util.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrganizerServiceTest {

    @Mock private OrganizerRepository organizerRepository;
    @Mock private OrganizerFollowerRepository followerRepository;
    @InjectMocks private OrganizerService organizerService;

    private User testUser;
    private Organizer testOrganizer;

    @BeforeEach
    void setUp() {
        testUser = new User();
        testUser.setId(UUID.randomUUID());
        testUser.setEmail("organizer@test.com");

        testOrganizer = Organizer.builder()
                .id(UUID.randomUUID())
                .user(testUser)
                .name("Live Events Co")
                .description("Best events")
                .followerCount(100)
                .verified(false)
                .build();
    }

    @Nested
    @DisplayName("Create Organizer")
    class CreateOrganizer {

        @Test
        @DisplayName("should create organizer")
        void shouldCreateOrganizer() {
            CreateOrganizerRequest request = new CreateOrganizerRequest();
            request.setName("Live Events Co");
            request.setDescription("Best events");
            request.setContactEmail("info@live.com");

            when(organizerRepository.save(any(Organizer.class))).thenAnswer(inv -> {
                Organizer o = inv.getArgument(0);
                o.setId(UUID.randomUUID());
                return o;
            });

            OrganizerResponse result = organizerService.createOrganizer(request, testUser);

            assertThat(result.getName()).isEqualTo("Live Events Co");
            assertThat(result.isFollowing()).isFalse();
            verify(organizerRepository).save(any(Organizer.class));
        }
    }

    @Nested
    @DisplayName("Update Organizer")
    class UpdateOrganizer {

        @Test
        @DisplayName("should update organizer by owner")
        void shouldUpdateOrganizer() {
            CreateOrganizerRequest request = new CreateOrganizerRequest();
            request.setName("Updated Name");

            when(organizerRepository.findById(testOrganizer.getId()))
                    .thenReturn(Optional.of(testOrganizer));
            when(organizerRepository.save(any(Organizer.class))).thenAnswer(inv -> inv.getArgument(0));

            OrganizerResponse result = organizerService.updateOrganizer(
                    testOrganizer.getId(), request, testUser.getId());

            assertThat(result.getName()).isEqualTo("Updated Name");
        }

        @Test
        @DisplayName("should throw when not owner")
        void shouldThrowWhenNotOwner() {
            CreateOrganizerRequest request = new CreateOrganizerRequest();
            request.setName("Hacked");

            when(organizerRepository.findById(testOrganizer.getId()))
                    .thenReturn(Optional.of(testOrganizer));

            assertThatThrownBy(() -> organizerService.updateOrganizer(
                    testOrganizer.getId(), request, UUID.randomUUID()))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("should throw when not found")
        void shouldThrowWhenNotFound() {
            UUID fakeId = UUID.randomUUID();
            when(organizerRepository.findById(fakeId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> organizerService.updateOrganizer(
                    fakeId, new CreateOrganizerRequest(), testUser.getId()))
                    .isInstanceOf(ResourceNotFoundException.class);
        }
    }

    @Nested
    @DisplayName("Get Organizer")
    class GetOrganizer {

        @Test
        @DisplayName("should return organizer with following status")
        void shouldReturnWithFollowingStatus() {
            when(organizerRepository.findById(testOrganizer.getId()))
                    .thenReturn(Optional.of(testOrganizer));
            when(followerRepository.existsByOrganizerIdAndUserId(testOrganizer.getId(), testUser.getId()))
                    .thenReturn(true);

            OrganizerResponse result = organizerService.getOrganizer(testOrganizer.getId(), testUser.getId());

            assertThat(result.getName()).isEqualTo("Live Events Co");
            assertThat(result.isFollowing()).isTrue();
        }

        @Test
        @DisplayName("should return with following=false when no user")
        void shouldReturnNotFollowingForAnonymous() {
            when(organizerRepository.findById(testOrganizer.getId()))
                    .thenReturn(Optional.of(testOrganizer));

            OrganizerResponse result = organizerService.getOrganizer(testOrganizer.getId(), null);

            assertThat(result.isFollowing()).isFalse();
        }
    }

    @Nested
    @DisplayName("List Organizers")
    class ListOrganizers {

        @Test
        @DisplayName("should list all organizers")
        void shouldListAll() {
            Page<Organizer> page = new PageImpl<>(List.of(testOrganizer));
            when(organizerRepository.findAll(any(Pageable.class))).thenReturn(page);

            Page<OrganizerResponse> result = organizerService.listOrganizers(null, Pageable.unpaged());

            assertThat(result.getContent()).hasSize(1);
        }

        @Test
        @DisplayName("should search organizers by name")
        void shouldSearchByName() {
            Page<Organizer> page = new PageImpl<>(List.of(testOrganizer));
            when(organizerRepository.findByNameContainingIgnoreCase("Live", Pageable.unpaged()))
                    .thenReturn(page);

            Page<OrganizerResponse> result = organizerService.listOrganizers("Live", Pageable.unpaged());

            assertThat(result.getContent()).hasSize(1);
        }
    }

    @Nested
    @DisplayName("Follow / Unfollow")
    class FollowUnfollow {

        @Test
        @DisplayName("should follow organizer")
        void shouldFollow() {
            when(organizerRepository.findById(testOrganizer.getId()))
                    .thenReturn(Optional.of(testOrganizer));
            when(followerRepository.existsByOrganizerIdAndUserId(testOrganizer.getId(), testUser.getId()))
                    .thenReturn(false);
            when(followerRepository.save(any(OrganizerFollower.class))).thenAnswer(inv -> inv.getArgument(0));
            when(organizerRepository.save(any(Organizer.class))).thenAnswer(inv -> inv.getArgument(0));

            OrganizerResponse result = organizerService.followOrganizer(testOrganizer.getId(), testUser);

            assertThat(result.isFollowing()).isTrue();
            assertThat(result.getFollowerCount()).isEqualTo(101L);
            verify(followerRepository).save(any(OrganizerFollower.class));
        }

        @Test
        @DisplayName("should not duplicate follow")
        void shouldNotDuplicateFollow() {
            when(organizerRepository.findById(testOrganizer.getId()))
                    .thenReturn(Optional.of(testOrganizer));
            when(followerRepository.existsByOrganizerIdAndUserId(testOrganizer.getId(), testUser.getId()))
                    .thenReturn(true);

            OrganizerResponse result = organizerService.followOrganizer(testOrganizer.getId(), testUser);

            assertThat(result.isFollowing()).isTrue();
            verify(followerRepository, never()).save(any());
        }

        @Test
        @DisplayName("should unfollow organizer")
        void shouldUnfollow() {
            OrganizerFollower follower = new OrganizerFollower();
            follower.setId(UUID.randomUUID());

            when(organizerRepository.findById(testOrganizer.getId()))
                    .thenReturn(Optional.of(testOrganizer));
            when(followerRepository.findByOrganizerIdAndUserId(testOrganizer.getId(), testUser.getId()))
                    .thenReturn(Optional.of(follower));
            when(organizerRepository.save(any(Organizer.class))).thenAnswer(inv -> inv.getArgument(0));

            OrganizerResponse result = organizerService.unfollowOrganizer(testOrganizer.getId(), testUser);

            assertThat(result.isFollowing()).isFalse();
            assertThat(result.getFollowerCount()).isEqualTo(99L);
            verify(followerRepository).delete(follower);
        }

        @Test
        @DisplayName("should handle unfollowing when not following")
        void shouldHandleNotFollowing() {
            when(organizerRepository.findById(testOrganizer.getId()))
                    .thenReturn(Optional.of(testOrganizer));
            when(followerRepository.findByOrganizerIdAndUserId(testOrganizer.getId(), testUser.getId()))
                    .thenReturn(Optional.empty());

            OrganizerResponse result = organizerService.unfollowOrganizer(testOrganizer.getId(), testUser);

            assertThat(result.isFollowing()).isFalse();
            verify(followerRepository, never()).delete(any(OrganizerFollower.class));
        }
    }
}
