package com.grassroots.controller;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import com.grassroots.entity.*;
import com.grassroots.repository.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/api/upload")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ATHLETE')")
@Tag(name = "Upload", description = "Cloudinary media upload for athletes")
@SecurityRequirement(name = "bearerAuth")
public class UploadController {

    private final Cloudinary cloudinary;
    private final UserRepository userRepository;
    private final AthleteRepository athleteRepository;
    private final ReelRepository reelRepository;

    private static final long MAX_VIDEO_SIZE = 10 * 1024 * 1024; // 10MB
    private static final long MAX_PHOTO_SIZE = 5 * 1024 * 1024;  // 5MB

    private static final Set<String> ALLOWED_VIDEO_TYPES = Set.of(
            "video/mp4", "video/quicktime", "video/x-msvideo", "video/x-matroska", "video/webm"
    );

    private static final Set<String> ALLOWED_PHOTO_TYPES = Set.of(
            "image/jpeg", "image/png", "image/gif", "image/webp"
    );

    @PostMapping(value = "/video", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Upload a video to Cloudinary and create a Reel (ATHLETE only)")
    public ResponseEntity<Map<String, String>> uploadVideo(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "description", required = false) String description
    ) {
        // 1. Validate File Presence
        if (file == null || file.isEmpty()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("error", "No file uploaded or file is empty"));
        }

        // 2. Validate File Size
        if (file.getSize() > MAX_VIDEO_SIZE) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("error", "File size exceeds the maximum limit of 10MB"));
        }

        // 3. Validate File Type
        String contentType = file.getContentType();
        if (contentType == null || !ALLOWED_VIDEO_TYPES.contains(contentType.toLowerCase())) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("error", "Invalid file type. Only video files (MP4, MOV, AVI, MKV, WEBM) are allowed."));
        }

        // 4. Retrieve Current Athlete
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
                .videoUrl("PENDING_UPLOAD") // placeholder
                .description(description != null ? description.trim() : "Highlight Reel")
                .status(ReelStatus.PENDING)
                .likesCount(0)
                .sharesCount(0)
                .build();
        reel = reelRepository.save(reel);

        // 6. Perform Cloudinary Upload and Update Status
        try {
            Map<?, ?> result = cloudinary.uploader().upload(
                    file.getBytes(),
                    ObjectUtils.asMap(
                            "folder",        "grassroots/videos",
                            "resource_type", "video"
                    )
            );
            String secureUrl = (String) result.get("secure_url");
            if (secureUrl == null) {
                throw new IOException("No secure_url returned from Cloudinary");
            }

            reel.setVideoUrl(secureUrl);
            reel.setStatus(ReelStatus.READY);
            reelRepository.save(reel);

            return ResponseEntity.ok(Map.of(
                    "url", secureUrl,
                    "status", "READY",
                    "reelId", reel.getId().toString()
            ));

        } catch (Exception e) {
            // Transition status to FAILED to avoid ghost records in database
            reel.setStatus(ReelStatus.FAILED);
            reelRepository.save(reel);

            return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                    .body(Map.of(
                            "error", "Cloudinary upload failed: " + e.getMessage(),
                            "status", "FAILED",
                            "reelId", reel.getId().toString()
                    ));
        }
    }

    @PostMapping(value = "/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Upload a photo to Cloudinary (ATHLETE only)")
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

        // 4. Perform Cloudinary Upload
        try {
            Map<?, ?> result = cloudinary.uploader().upload(
                    file.getBytes(),
                    ObjectUtils.asMap(
                            "folder",        "grassroots/photos",
                            "resource_type", "image"
                    )
            );
            String secureUrl = (String) result.get("secure_url");
            if (secureUrl == null) {
                throw new IOException("No secure_url returned from Cloudinary");
            }
            return ResponseEntity.ok(Map.of("url", secureUrl));

        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                    .body(Map.of("error", "Cloudinary photo upload failed: " + e.getMessage()));
        }
    }
}
