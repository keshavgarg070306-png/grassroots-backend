package com.grassroots.controller;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import com.grassroots.entity.*;
import com.grassroots.repository.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Slf4j
@RestController
@RequestMapping("/api/upload")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ATHLETE')")
@Tag(name = "Upload", description = "Media upload for athletes with Cloudinary & Local Fallback")
@SecurityRequirement(name = "bearerAuth")
public class UploadController {

    @Autowired(required = false)
    private Cloudinary cloudinary;

    private final UserRepository userRepository;
    private final AthleteRepository athleteRepository;
    private final ReelRepository reelRepository;

    private static final long MAX_VIDEO_SIZE = 100 * 1024 * 1024; // 100MB
    private static final long MAX_PHOTO_SIZE = 10 * 1024 * 1024;  // 10MB

    private static final Set<String> ALLOWED_VIDEO_TYPES = Set.of(
            "video/mp4", "video/quicktime", "video/x-msvideo", "video/x-matroska", "video/webm"
    );

    private static final Set<String> ALLOWED_PHOTO_TYPES = Set.of(
            "image/jpeg", "image/png", "image/gif", "image/webp"
    );

    @PostMapping(value = "/video", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Upload a video (Cloudinary with Local Fallback) and create a Reel (ATHLETE only)")
    public ResponseEntity<Map<String, String>> uploadVideo(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "description", required = false) String description
    ) {
        return createPost(file, description, "VIDEO", null);
    }

    @PostMapping(value = "/post", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Publish a performance post (Video or Photo) with caption and location (ATHLETE only)")
    public ResponseEntity<Map<String, String>> createPost(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "description", required = false) String description,
            @RequestParam(value = "mediaType", defaultValue = "VIDEO") String mediaType,
            @RequestParam(value = "location", required = false) String location
    ) {
        if (file == null || file.isEmpty()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("error", "No file uploaded or file is empty"));
        }

        boolean isVideo = !"PHOTO".equalsIgnoreCase(mediaType);
        long maxSize = isVideo ? MAX_VIDEO_SIZE : MAX_PHOTO_SIZE;
        Set<String> allowedTypes = isVideo ? ALLOWED_VIDEO_TYPES : ALLOWED_PHOTO_TYPES;

        if (file.getSize() > maxSize) {
            String limit = isVideo ? "100MB" : "10MB";
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("error", "File size exceeds the maximum limit of " + limit));
        }

        String contentType = file.getContentType();
        if (contentType == null || !allowedTypes.contains(contentType.toLowerCase())) {
            String msg = isVideo 
                    ? "Invalid file type. Only video files (MP4, MOV, AVI, MKV, WEBM) are allowed."
                    : "Invalid file type. Only image files (JPEG, PNG, GIF, WEBP) are allowed.";
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("error", msg));
        }

        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        User user = userRepository.findByEmail(email).orElse(null);
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Authenticated user not found"));
        }

        Athlete athlete = athleteRepository.findByUserId(user.getId()).orElse(null);
        if (athlete == null) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("error", "Athlete profile must be created before uploading reels"));
        }

        // 5. Persist a PENDING Reel to the database
        Reel reel = Reel.builder()
                .athlete(athlete)
                .videoUrl("PENDING_UPLOAD")
                .mediaType(isVideo ? "VIDEO" : "PHOTO")
                .description(description != null && !description.isBlank() ? description.trim() : (isVideo ? "Highlight Reel" : "Performance Photo"))
                .location(location != null && !location.isBlank() ? location.trim() : (athlete.getCity() != null ? athlete.getCity() : null))
                .status(ReelStatus.PENDING)
                .likesCount(0)
                .commentsCount(0)
                .sharesCount(0)
                .build();
        reel = reelRepository.save(reel);

        String mediaUrl = null;

        if (cloudinary != null) {
            try {
                Map<?, ?> result = cloudinary.uploader().upload(
                        file.getBytes(),
                        ObjectUtils.asMap(
                                "folder", isVideo ? "grassroots/videos" : "grassroots/photos",
                                "resource_type", isVideo ? "video" : "image"
                        )
                );
                mediaUrl = (String) result.get("secure_url");
                log.info("Uploaded media to Cloudinary: {}", mediaUrl);
            } catch (Exception e) {
                log.warn("Cloudinary upload failed: {}", e.getMessage());
                reel.setStatus(ReelStatus.FAILED);
                reelRepository.save(reel);
                return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                        .body(Map.of("error", "Cloudinary upload failed: " + e.getMessage(), "status", "FAILED", "reelId", reel.getId().toString()));
            }
        } else {
            try {
                mediaUrl = saveFileLocally(file, isVideo ? "videos" : "photos");
                log.info("Saved media locally: {}", mediaUrl);
            } catch (IOException e) {
                log.error("Local media storage failed", e);
                reel.setStatus(ReelStatus.FAILED);
                reelRepository.save(reel);
                return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                        .body(Map.of("error", "Failed to store media locally: " + e.getMessage(), "status", "FAILED"));
            }
        }

        reel.setVideoUrl(mediaUrl);
        reel.setStatus(ReelStatus.READY);
        reelRepository.save(reel);

        return ResponseEntity.ok(Map.of(
                "url", mediaUrl,
                "status", "READY",
                "reelId", reel.getId().toString(),
                "mediaType", reel.getMediaType()
        ));
    }

    @PostMapping(value = "/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Upload a photo (Cloudinary with Local Fallback) (ATHLETE only)")
    public ResponseEntity<Map<String, String>> uploadPhoto(
            @RequestParam("file") MultipartFile file
    ) {
        // 1. Validate File Presence
        if (file == null || file.isEmpty()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("error", "No file uploaded or file is empty"));
        }

        // 2. Validate File Size
        if (file.getSize() > MAX_PHOTO_SIZE) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("error", "File size exceeds the maximum limit of 5MB"));
        }

        // 3. Validate File Type
        String contentType = file.getContentType();
        if (contentType == null || !ALLOWED_PHOTO_TYPES.contains(contentType.toLowerCase())) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("error", "Invalid file type. Only image files (JPEG, PNG, GIF, WEBP) are allowed."));
        }

        String photoUrl = null;

        // 4. Try Cloudinary first if configured
        if (cloudinary != null) {
            try {
                Map<?, ?> result = cloudinary.uploader().upload(
                        file.getBytes(),
                        ObjectUtils.asMap(
                                "folder",        "grassroots/photos",
                                "resource_type", "image"
                        )
                );
                photoUrl = (String) result.get("secure_url");
                log.info("Uploaded photo to Cloudinary: {}", photoUrl);
            } catch (Exception e) {
                log.error("Cloudinary photo upload failed: {}", e.getMessage());
                return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                        .body(Map.of("error", "Cloudinary photo upload failed: " + e.getMessage()));
            }
        } else {
            // Local File Storage Fallback
            try {
                photoUrl = saveFileLocally(file, "photos");
                log.info("Saved photo locally: {}", photoUrl);
            } catch (IOException e) {
                log.error("Local photo storage failed", e);
                return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                        .body(Map.of("error", "Failed to store photo locally: " + e.getMessage()));
            }
        }

        return ResponseEntity.ok(Map.of("url", photoUrl));
    }

    private String saveFileLocally(MultipartFile file, String subfolder) throws IOException {
        String originalFilename = file.getOriginalFilename();
        String extension = "";
        if (originalFilename != null && originalFilename.contains(".")) {
            extension = originalFilename.substring(originalFilename.lastIndexOf("."));
        } else {
            extension = subfolder.equals("videos") ? ".mp4" : ".jpg";
        }

        String uniqueFilename = System.currentTimeMillis() + "_" + UUID.randomUUID().toString().substring(0, 8) + extension;
        Path uploadDirectory = Paths.get("uploads", subfolder).toAbsolutePath();
        
        if (!Files.exists(uploadDirectory)) {
            Files.createDirectories(uploadDirectory);
        }

        Path targetFilePath = uploadDirectory.resolve(uniqueFilename);
        Files.copy(file.getInputStream(), targetFilePath, StandardCopyOption.REPLACE_EXISTING);

        String baseUrl = ServletUriComponentsBuilder.fromCurrentContextPath().build().toUriString();
        return baseUrl + "/uploads/" + subfolder + "/" + uniqueFilename;
    }
}
