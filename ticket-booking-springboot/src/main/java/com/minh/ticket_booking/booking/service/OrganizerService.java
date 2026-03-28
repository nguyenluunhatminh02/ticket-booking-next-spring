package com.minh.ticket_booking.booking.service;

import com.minh.ticket_booking.auth.entity.User;
import com.minh.ticket_booking.auth.exception.ResourceNotFoundException;
import com.minh.ticket_booking.booking.dto.BookingMapper;
import com.minh.ticket_booking.booking.dto.request.CreateOrganizerRequest;
import com.minh.ticket_booking.booking.dto.response.OrganizerResponse;
import com.minh.ticket_booking.booking.entity.Organizer;
import com.minh.ticket_booking.booking.entity.OrganizerFollower;
import com.minh.ticket_booking.booking.repository.OrganizerFollowerRepository;
import com.minh.ticket_booking.booking.repository.OrganizerRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrganizerService {

    private final OrganizerRepository organizerRepository;
    private final OrganizerFollowerRepository followerRepository;

    @Transactional
    public OrganizerResponse createOrganizer(CreateOrganizerRequest request, User user) {
        Organizer organizer = new Organizer();
        organizer.setUser(user);
        organizer.setName(request.getName());
        organizer.setDescription(request.getDescription());
        organizer.setLogoUrl(request.getLogoUrl());
        organizer.setWebsite(request.getWebsite());
        organizer.setContactEmail(request.getContactEmail());
        organizer.setContactPhone(request.getContactPhone());
        organizerRepository.save(organizer);
        log.info("Organizer created: {} by user {}", organizer.getName(), user.getId());
        return BookingMapper.toOrganizerResponse(organizer, false);
    }

    @Transactional
    public OrganizerResponse updateOrganizer(UUID organizerId, CreateOrganizerRequest request, UUID userId) {
        Organizer organizer = organizerRepository.findById(organizerId)
                .orElseThrow(() -> new ResourceNotFoundException("Organizer", "id", organizerId));

        if (!organizer.getUser().getId().equals(userId)) {
            throw new IllegalArgumentException("Not authorized to update this organizer");
        }

        organizer.setName(request.getName());
        organizer.setDescription(request.getDescription());
        organizer.setLogoUrl(request.getLogoUrl());
        organizer.setWebsite(request.getWebsite());
        organizer.setContactEmail(request.getContactEmail());
        organizer.setContactPhone(request.getContactPhone());
        organizerRepository.save(organizer);
        return BookingMapper.toOrganizerResponse(organizer, false);
    }

    @Transactional(readOnly = true)
    public OrganizerResponse getOrganizer(UUID organizerId, UUID currentUserId) {
        Organizer organizer = organizerRepository.findById(organizerId)
                .orElseThrow(() -> new ResourceNotFoundException("Organizer", "id", organizerId));

        boolean following = currentUserId != null
                && followerRepository.existsByOrganizerIdAndUserId(organizerId, currentUserId);
        return BookingMapper.toOrganizerResponse(organizer, following);
    }

    @Transactional(readOnly = true)
    public Page<OrganizerResponse> listOrganizers(String search, Pageable pageable) {
        Page<Organizer> page;
        if (search != null && !search.isBlank()) {
            page = organizerRepository.findByNameContainingIgnoreCase(search, pageable);
        } else {
            page = organizerRepository.findAll(pageable);
        }
        return page.map(o -> BookingMapper.toOrganizerResponse(o, false));
    }

    @Transactional
    public OrganizerResponse followOrganizer(UUID organizerId, User user) {
        Organizer organizer = organizerRepository.findById(organizerId)
                .orElseThrow(() -> new ResourceNotFoundException("Organizer", "id", organizerId));

        if (followerRepository.existsByOrganizerIdAndUserId(organizerId, user.getId())) {
            return BookingMapper.toOrganizerResponse(organizer, true);
        }

        OrganizerFollower follower = new OrganizerFollower();
        follower.setOrganizer(organizer);
        follower.setUser(user);
        follower.setFollowedAt(Instant.now());
        followerRepository.save(follower);

        organizer.setFollowerCount(organizer.getFollowerCount() + 1);
        organizerRepository.save(organizer);
        log.info("User {} followed organizer {}", user.getId(), organizerId);
        return BookingMapper.toOrganizerResponse(organizer, true);
    }

    @Transactional
    public OrganizerResponse unfollowOrganizer(UUID organizerId, User user) {
        Organizer organizer = organizerRepository.findById(organizerId)
                .orElseThrow(() -> new ResourceNotFoundException("Organizer", "id", organizerId));

        Optional<OrganizerFollower> follower = followerRepository
                .findByOrganizerIdAndUserId(organizerId, user.getId());
        if (follower.isPresent()) {
            followerRepository.delete(follower.get());
            organizer.setFollowerCount(Math.max(0, organizer.getFollowerCount() - 1));
            organizerRepository.save(organizer);
        }
        log.info("User {} unfollowed organizer {}", user.getId(), organizerId);
        return BookingMapper.toOrganizerResponse(organizer, false);
    }
}
