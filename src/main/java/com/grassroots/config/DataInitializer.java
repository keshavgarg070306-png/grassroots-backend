package com.grassroots.config;

import com.grassroots.entity.*;
import com.grassroots.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
@Profile("!prod & !test")
@RequiredArgsConstructor
public class DataInitializer implements CommandLineRunner {

    private final UserRepository userRepository;
    private final AthleteRepository athleteRepository;
    private final ScoutProfileRepository scoutProfileRepository;
    private final ReelRepository reelRepository;
    private final PerformanceMetricRepository metricRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    public void run(String... args) {
        // 1. Create Athlete Ranjit (Cricket)
        if (!userRepository.existsByEmail("ranjit@example.com")) {
            User u1 = User.builder()
                    .name("Ranjit Bajaj")
                    .username("ranjit")
                    .email("ranjit@example.com")
                    .passwordHash(passwordEncoder.encode("password"))
                    .role(Role.ATHLETE)
                    .emailVerified(true)
                    .provider("LOCAL")
                    .build();
            userRepository.save(u1);

            Athlete a1 = Athlete.builder()
                    .user(u1)
                    .sport("Cricket")
                    .ageGroup(AgeGroup.U19)
                    .city("Chandigarh")
                    .state("Punjab")
                    .bio("Top-order batsman with elite cover drive, high strike rate, and crisp footwork.")
                    .build();
            athleteRepository.save(a1);

            Reel r1 = Reel.builder()
                    .athlete(a1)
                    .videoUrl("https://res.cloudinary.com/demo/video/upload/v1631530605/sample.mp4")
                    .description("Cover Drive & Front Foot Defense against 140km/h pace in State Semis #cricket")
                    .likesCount(1240)
                    .aiMetadata("{\"sport\":\"Cricket\",\"scoutTier\":\"Tier-1 Elite Prospect\"}")
                    .status(ReelStatus.READY)
                    .build();
            reelRepository.save(r1);

            metricRepository.save(PerformanceMetric.builder().athlete(a1).metricType("STRIKE_RATE").metricValue(148.0).build());
            metricRepository.save(PerformanceMetric.builder().athlete(a1).metricType("BOWLING_SPEED").metricValue(134.0).build());
            metricRepository.save(PerformanceMetric.builder().athlete(a1).metricType("SHOT_PRECISION").metricValue(94.0).build());
            metricRepository.save(PerformanceMetric.builder().athlete(a1).metricType("POWER_HITTING").metricValue(92.0).build());
            metricRepository.save(PerformanceMetric.builder().athlete(a1).metricType("FIELDING_REFLEX").metricValue(96.0).build());
            metricRepository.save(PerformanceMetric.builder().athlete(a1).metricType("TACTICAL_IQ").metricValue(90.0).build());
        }

        // 2. Create Athlete Arjun (Football)
        if (!userRepository.existsByEmail("arjun@example.com")) {
            User u2 = User.builder()
                    .name("Arjun Singh")
                    .username("arjun")
                    .email("arjun@example.com")
                    .passwordHash(passwordEncoder.encode("password"))
                    .role(Role.ATHLETE)
                    .emailVerified(true)
                    .provider("LOCAL")
                    .build();
            userRepository.save(u2);

            Athlete a2 = Athlete.builder()
                    .user(u2)
                    .sport("Football")
                    .ageGroup(AgeGroup.U19)
                    .city("Mumbai")
                    .state("Maharashtra")
                    .bio("Forward striker with explosive first-step acceleration and dipping instep shots.")
                    .build();
            athleteRepository.save(a2);

            metricRepository.save(PerformanceMetric.builder().athlete(a2).metricType("SPRINT_SPEED").metricValue(92.0).build());
            metricRepository.save(PerformanceMetric.builder().athlete(a2).metricType("STAMINA").metricValue(88.0).build());
            metricRepository.save(PerformanceMetric.builder().athlete(a2).metricType("AGILITY").metricValue(91.0).build());
            metricRepository.save(PerformanceMetric.builder().athlete(a2).metricType("SHOT_POWER").metricValue(89.0).build());
        }

        // 3. Create Scout Jose
        if (!userRepository.existsByEmail("jose@gmail.com")) {
            User s1 = User.builder()
                    .name("Senior Scout Jose")
                    .username("jose_scout")
                    .email("jose@gmail.com")
                    .passwordHash(passwordEncoder.encode("password"))
                    .role(Role.SCOUT)
                    .emailVerified(true)
                    .provider("LOCAL")
                    .build();
            userRepository.save(s1);

            ScoutProfile sp1 = ScoutProfile.builder()
                    .user(s1)
                    .organization("North Zone Talent Academy")
                    .specialization("Cricket & Football Talent Scout")
                    .location("Chandigarh, India")
                    .experience("12 years scouting domestic leagues")
                    .bio("Dedicated to discovering top grassroots athletes across North India.")
                    .phonePublic(false)
                    .build();
            scoutProfileRepository.save(sp1);
        }

        // 4. Ensure Keshav Garg athlete profile exists across restarts
        if (!userRepository.existsByEmail("keshavgarg070306@gmail.com")) {
            User k = User.builder()
                    .name("Keshav Garg")
                    .username("keshavgarg")
                    .email("keshavgarg070306@gmail.com")
                    .passwordHash(passwordEncoder.encode("password"))
                    .role(Role.ATHLETE)
                    .emailVerified(true)
                    .provider("GOOGLE")
                    .build();
            userRepository.save(k);

            Athlete ak = Athlete.builder()
                    .user(k)
                    .sport("Cricket")
                    .ageGroup(AgeGroup.U19)
                    .city("Delhi")
                    .state("Delhi")
                    .bio("Top order batsman & wicket keeper prospect.")
                    .build();
            athleteRepository.save(ak);
        }

        System.out.println("Demo seed accounts successfully ensured (verified)! Ranjit Bajaj set to Cricket.");
    }
}
