package com.minh.ticket_booking.booking.service;

import com.minh.ticket_booking.auth.exception.ResourceNotFoundException;
import com.minh.ticket_booking.booking.entity.Event;
import com.minh.ticket_booking.booking.entity.EventMedia;
import com.minh.ticket_booking.booking.entity.enums.MediaType;
import com.minh.ticket_booking.booking.repository.EventMediaRepository;
import com.minh.ticket_booking.booking.repository.EventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class EventMediaService {

    private static final int MAX_MEDIA_PER_EVENT = 20;

    private final EventMediaRepository mediaRepository;
    private final EventRepository eventRepository;
    private final FileStorageService fileStorageService;

    /**
     * Upload multiple images for an event.
     */
    @Transactional
    public List<EventMedia> uploadImages(UUID eventId, List<MultipartFile> files) {
        Event event = findEvent(eventId);
        int currentCount = mediaRepository.countByEventId(eventId);

        if (currentCount + files.size() > MAX_MEDIA_PER_EVENT) {
            throw new IllegalArgumentException(
                    "Cannot upload " + files.size() + " files. Maximum " + MAX_MEDIA_PER_EVENT
                            + " media items per event. Current: " + currentCount);
        }

        List<EventMedia> result = new ArrayList<>();
        int sortOrder = currentCount;

        for (MultipartFile file : files) {
            String filePath = fileStorageService.storeImage(eventId, file);
            EventMedia media = EventMedia.builder()
                    .event(event)
                    .mediaType(MediaType.IMAGE)
                    .filePath(filePath)
                    .fileName(file.getOriginalFilename())
                    .fileSize(file.getSize())
                    .contentType(file.getContentType())
                    .sortOrder(sortOrder++)
                    .build();
            result.add(mediaRepository.save(media));
        }

        log.info("Uploaded {} images for event {}", files.size(), eventId);
        return result;
    }

    /**
     * Upload a gallery video for an event (stored locally).
     */
    @Transactional
    public EventMedia uploadVideo(UUID eventId, MultipartFile file, String caption) {
        Event event = findEvent(eventId);
        int currentCount = mediaRepository.countByEventId(eventId);

        if (currentCount >= MAX_MEDIA_PER_EVENT) {
            throw new IllegalArgumentException(
                    "Maximum " + MAX_MEDIA_PER_EVENT + " media items per event reached");
        }

        String filePath = fileStorageService.storeVideo(eventId, file);
        EventMedia media = EventMedia.builder()
                .event(event)
                .mediaType(MediaType.VIDEO)
                .filePath(filePath)
                .fileName(file.getOriginalFilename())
                .fileSize(file.getSize())
                .contentType(file.getContentType())
                .caption(caption)
                .sortOrder(currentCount)
                .build();

        log.info("Uploaded video for event {}: {}", eventId, file.getOriginalFilename());
        return mediaRepository.save(media);
    }

    /**
     * Get all media for an event.
     */
    @Transactional(readOnly = true)
    public List<EventMedia> getEventMedia(UUID eventId) {
        return mediaRepository.findByEventIdOrderBySortOrderAsc(eventId);
    }

    /**
     * Get media by type for an event.
     */
    @Transactional(readOnly = true)
    public List<EventMedia> getEventMediaByType(UUID eventId, MediaType type) {
        return mediaRepository.findByEventIdAndMediaTypeOrderBySortOrderAsc(eventId, type);
    }

    /**
     * Update caption for a media item.
     */
    @Transactional
    public EventMedia updateCaption(UUID mediaId, String caption) {
        EventMedia media = mediaRepository.findById(mediaId)
                .orElseThrow(() -> new ResourceNotFoundException("EventMedia", "id", mediaId.toString()));
        media.setCaption(caption);
        return mediaRepository.save(media);
    }

    /**
     * Delete a media item and its file.
     */
    @Transactional
    public void deleteMedia(UUID mediaId) {
        EventMedia media = mediaRepository.findById(mediaId)
                .orElseThrow(() -> new ResourceNotFoundException("EventMedia", "id", mediaId.toString()));

        fileStorageService.deleteFile(media.getFilePath());
        mediaRepository.delete(media);
        log.info("Deleted media {} for event {}", mediaId, media.getEvent().getId());
    }

    /**
     * Reorder media items for an event.
     */
    @Transactional
    public List<EventMedia> reorderMedia(UUID eventId, List<UUID> mediaIds) {
        List<EventMedia> mediaList = mediaRepository.findByEventIdOrderBySortOrderAsc(eventId);

        for (int i = 0; i < mediaIds.size(); i++) {
            UUID mediaId = mediaIds.get(i);
            int newOrder = i;
            mediaList.stream()
                    .filter(m -> m.getId().equals(mediaId))
                    .findFirst()
                    .ifPresent(m -> m.setSortOrder(newOrder));
        }

        return mediaRepository.saveAll(mediaList);
    }

    private Event findEvent(UUID eventId) {
        return eventRepository.findById(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("Event", "id", eventId.toString()));
    }
}
