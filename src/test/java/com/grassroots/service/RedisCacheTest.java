package com.grassroots.service;

import com.grassroots.dto.*;
import com.grassroots.entity.*;
import com.grassroots.repository.AthleteRepository;
import com.grassroots.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;

import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "spring.sql.init.mode=never",
        "spring.jpa.defer-datasource-initialization=false",
        "spring.cache.type=simple"
})
@ActiveProfiles("test")
public class RedisCacheTest {

    @Autowired
    private AthleteService athleteService;

    @Autowired
    private SearchService searchService;

    @Autowired
    private AthleteRepository athleteRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CacheManager cacheManager;

    private User athleteUser;
    private Athlete athlete;

    @BeforeEach
    void setUp() {
        // Clear caches before each test
        Objects.requireNonNull(cacheManager.getCache("athleteProfiles")).clear();
        Objects.requireNonNull(cacheManager.getCache("searchResults")).clear();

        athleteUser = User.builder()
                .name("Ranjit Cache")
                .email("ranjit.cache@example.com")
                .passwordHash("hashedpassword")
                .role(Role.ATHLETE)
                .build();
        athleteUser = userRepository.save(athleteUser);

        athlete = Athlete.builder()
                .user(athleteUser)
                .sport("Tennis")
                .ageGroup(AgeGroup.U19)
                .city("Chandigarh")
                .state("Punjab")
                .bio("Biomechanical testing")
                .build();
        athlete = athleteRepository.save(athlete);
    }

    @AfterEach
    void tearDown() {
        athleteRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    @WithMockUser(username = "ranjit.cache@example.com", roles = {"ATHLETE"})
    void verifyCacheAndEvictionLifecycle() {
        Long athleteId = athlete.getId();

        // 1. Fetch Profile - First Read (Must load and cache)
        AthleteProfileResponse profile1 = athleteService.getAthleteById(athleteId);
        assertNotNull(profile1);

        Cache profileCache = cacheManager.getCache("athleteProfiles");
        assertNotNull(profileCache);
        assertNotNull(profileCache.get(athleteId), "Profile should be cached after read");

        // 2. Perform Search - Cache Search Results
        CustomPage<AthleteSearchResponse> search1 = searchService.searchAthletes("Tennis", "Punjab", "U19", 0, 10);
        assertNotNull(search1);

        Cache searchCache = cacheManager.getCache("searchResults");
        assertNotNull(searchCache);

        // 3. Update Profile - Evict Cache entries
        AthleteProfileRequest updateRequest = new AthleteProfileRequest();
        updateRequest.setSport("Tennis");
        updateRequest.setAgeGroup(AgeGroup.U19);
        updateRequest.setCity("Chandigarh");
        updateRequest.setState("Punjab");
        updateRequest.setBio("Updated Bio");
        updateRequest.setLatitude(30.7333);
        updateRequest.setLongitude(76.7794);

        athleteService.createOrUpdateProfile(updateRequest);

        // 4. Verify Invalidation
        assertNull(profileCache.get(athleteId), "Athlete profile cache should be evicted after update");
    }
}
