package com.grassroots.controller;

import com.cloudinary.Cloudinary;
import com.cloudinary.Uploader;
import com.grassroots.entity.*;
import com.grassroots.repository.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.sql.init.mode=never",
        "spring.jpa.defer-datasource-initialization=false",
        "spring.cache.type=simple"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class UploadPipelineTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AthleteRepository athleteRepository;

    @Autowired
    private ReelRepository reelRepository;

    @MockBean
    private Cloudinary cloudinary;

    @Mock
    private Uploader uploader;

    private User athleteUser;
    private Athlete athlete;

    @BeforeEach
    void setUp() {
        athleteUser = User.builder()
                .name("Ranjit Video")
                .email("ranjit.video@example.com")
                .passwordHash("hashedpassword")
                .role(Role.ATHLETE)
                .build();
        athleteUser = userRepository.save(athleteUser);

        athlete = Athlete.builder()
                .user(athleteUser)
                .sport("Football")
                .ageGroup(AgeGroup.U19)
                .city("Chandigarh")
                .state("Punjab")
                .build();
        athlete = athleteRepository.save(athlete);

        when(cloudinary.uploader()).thenReturn(uploader);
    }

    @AfterEach
    void tearDown() {
        reelRepository.deleteAll();
        athleteRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    @WithMockUser(username = "ranjit.video@example.com", roles = {"ATHLETE"})
    void uploadVideo_HappyPath_CreatesReelAndReturnsReady() throws Exception {
        MockMultipartFile validVideo = new MockMultipartFile(
                "file",
                "highlight.mp4",
                "video/mp4",
                new byte[1000] // 1KB
        );

        when(uploader.upload(any(byte[].class), any(Map.class)))
                .thenReturn(Map.of("secure_url", "https://res.cloudinary.com/test-highlight.mp4"));

        mockMvc.perform(multipart("/api/upload/video")
                        .file(validVideo)
                        .param("description", "Amazing highlight"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("READY"))
                .andExpect(jsonPath("$.url").value("https://res.cloudinary.com/test-highlight.mp4"))
                .andExpect(jsonPath("$.reelId").exists());

        List<Reel> reels = reelRepository.findByStatusOrderByCreatedAtDesc(ReelStatus.READY);
        assertEquals(1, reels.size());
        assertEquals("Amazing highlight", reels.get(0).getDescription());
        assertEquals("https://res.cloudinary.com/test-highlight.mp4", reels.get(0).getVideoUrl());
        assertEquals(ReelStatus.READY, reels.get(0).getStatus());
    }

    @Test
    @WithMockUser(username = "ranjit.video@example.com", roles = {"ATHLETE"})
    void uploadVideo_OversizedFile_ReturnsBadRequest() throws Exception {
        // File size: 101MB (exceeds 100MB limit)
        MockMultipartFile oversizedVideo = new MockMultipartFile(
                "file",
                "huge.mp4",
                "video/mp4",
                new byte[101 * 1024 * 1024]
        );

        mockMvc.perform(multipart("/api/upload/video")
                        .file(oversizedVideo))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("File size exceeds the maximum limit of 100MB"));

        // Assert no Reel was created in the database
        assertEquals(0, reelRepository.count());
    }

    @Test
    @WithMockUser(username = "ranjit.video@example.com", roles = {"ATHLETE"})
    void uploadVideo_InvalidType_ReturnsBadRequest() throws Exception {
        MockMultipartFile invalidFile = new MockMultipartFile(
                "file",
                "resume.pdf",
                "application/pdf",
                new byte[100]
        );

        mockMvc.perform(multipart("/api/upload/video")
                        .file(invalidFile))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Invalid file type. Only video files (MP4, MOV, AVI, MKV, WEBM) are allowed."));

        // Assert no Reel was created in the database
        assertEquals(0, reelRepository.count());
    }

    @Test
    @WithMockUser(username = "ranjit.video@example.com", roles = {"ATHLETE"})
    void uploadVideo_CloudinaryFailure_TransitionsToFailedAndReturnsBadGateway() throws Exception {
        MockMultipartFile validVideo = new MockMultipartFile(
                "file",
                "highlight.mp4",
                "video/mp4",
                new byte[1000]
        );

        // Simulate Cloudinary outage
        when(uploader.upload(any(byte[].class), any(Map.class)))
                .thenThrow(new IOException("Timeout communicating with Cloudinary api"));

        mockMvc.perform(multipart("/api/upload/video")
                        .file(validVideo))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.error").value("Cloudinary upload failed: Timeout communicating with Cloudinary api"))
                .andExpect(jsonPath("$.reelId").exists());

        // Verify the record exists but status is FAILED (no ghost record)
        assertEquals(1, reelRepository.count());
        List<Reel> failedReels = reelRepository.findAll();
        assertEquals(1, failedReels.size());
        assertEquals(ReelStatus.FAILED, failedReels.get(0).getStatus());
        // Ready feed should be empty
        assertEquals(0, reelRepository.findByStatusOrderByCreatedAtDesc(ReelStatus.READY).size());
    }
}
