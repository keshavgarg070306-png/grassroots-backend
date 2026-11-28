package com.grassroots.ai;

import com.grassroots.dto.AthleteProfileResponse;
import com.grassroots.dto.ShortlistResponse;
import com.grassroots.entity.AgeGroup;
import com.grassroots.entity.Athlete;
import com.grassroots.repository.ShortlistRepository;
import com.grassroots.service.AthleteService;
import com.grassroots.service.SearchService;
import com.grassroots.service.ShortlistService;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Tool-calling layer for the AI Scouting Copilot.
 * <p>
 * This is NOT a Spring bean — it is instantiated per-request with the scout's
 * userId injected, so each tool call enforces authorization for that specific scout.
 * The {@link ToolCallLogger} records every invocation for transparency and evaluation.
 */
public class ScoutingTools {

    private final SearchService searchService;
    private final AthleteService athleteService;
    private final ShortlistRepository shortlistRepository;
    private final ShortlistService shortlistService;
    private final Long scoutUserId;
    private final ToolCallLogger logger;

    public ScoutingTools(SearchService searchService,
                         AthleteService athleteService,
                         ShortlistRepository shortlistRepository,
                         ShortlistService shortlistService,
                         Long scoutUserId,
                         ToolCallLogger logger) {
        this.searchService = searchService;
        this.athleteService = athleteService;
        this.shortlistRepository = shortlistRepository;
        this.shortlistService = shortlistService;
        this.scoutUserId = scoutUserId;
        this.logger = logger;
    }

    @Tool(description = "Search for athletes by sport, state/location, and age group. " +
            "All parameters are optional — pass null or empty string to skip a filter. " +
            "Returns up to 10 matching athlete summaries with name, sport, age group, city, and state.")
    public String searchAthletes(
            @ToolParam(description = "Sport to filter by, e.g. 'Football', 'Basketball'. Pass null for all sports.") String sport,
            @ToolParam(description = "State/region to filter by, e.g. 'Punjab', 'Maharashtra'. Pass null for all states.") String state,
            @ToolParam(description = "Age group to filter by: U16, U17, U19, U23, or SENIOR. Pass null for all ages.") String ageGroup) {

        long start = System.currentTimeMillis();
        String args = String.format("sport=%s, state=%s, ageGroup=%s", sport, state, ageGroup);

        try {
            var results = searchService.searchAthletes(
                    sport, state, ageGroup, 0, 10);

            if (results.getContent().isEmpty()) {
                String result = "No athletes found matching the criteria.";
                logger.log("searchAthletes", args, result, System.currentTimeMillis() - start);
                return result;
            }

            StringBuilder sb = new StringBuilder();
            sb.append(String.format("Found %d athletes (showing up to 10):\n", results.getTotalElements()));

            results.getContent().forEach(a -> {
                sb.append(String.format(
                        "- ID: %d | Name: %s | Sport: %s | Age Group: %s | Location: %s, %s\n",
                        a.getId(), a.getName(), a.getSport(),
                        a.getAgeGroup() != null ? a.getAgeGroup().name() : "N/A",
                        a.getCity(), a.getState()));
            });

            String result = sb.toString();
            logger.log("searchAthletes", args, 
                    String.format("%d athletes found", results.getTotalElements()),
                    System.currentTimeMillis() - start);
            return result;

        } catch (Exception e) {
            String result = "Error searching athletes: " + e.getMessage();
            logger.log("searchAthletes", args, "ERROR: " + e.getMessage(), System.currentTimeMillis() - start);
            return result;
        }
    }

    @Tool(description = "Fetch a specific athlete's full profile including name, sport, age group, " +
            "city, state, bio, and recent performance metrics. Use this when asked about a specific athlete.")
    public String getAthleteProfile(
            @ToolParam(description = "The numeric ID of the athlete to look up.") Long athleteId) {

        long start = System.currentTimeMillis();
        String args = String.format("athleteId=%d", athleteId);

        try {
            if (athleteId == null || athleteId <= 0) {
                String result = "Invalid athlete ID. Please provide a positive numeric ID.";
                logger.log("getAthleteProfile", args, result, System.currentTimeMillis() - start);
                return result;
            }

            AthleteProfileResponse profile = athleteService.getAthleteById(athleteId);

            StringBuilder sb = new StringBuilder();
            sb.append(String.format("Athlete Profile (ID: %d):\n", profile.getId()));
            sb.append(String.format("  Name: %s\n", profile.getName()));
            sb.append(String.format("  Sport: %s\n", profile.getSport()));
            sb.append(String.format("  Age Group: %s\n", profile.getAgeGroup()));
            sb.append(String.format("  Location: %s, %s\n", profile.getCity(), profile.getState()));
            sb.append(String.format("  Bio: %s\n", profile.getBio() != null ? profile.getBio() : "Not provided"));

            if (profile.getMetrics() != null && !profile.getMetrics().isEmpty()) {
                sb.append("  Performance Metrics:\n");
                profile.getMetrics().forEach(m ->
                        sb.append(String.format("    - %s: %.1f (recorded: %s)\n",
                                m.getType(), m.getValue(),
                                m.getTimestamp() != null ? m.getTimestamp().toString() : "N/A")));
            } else {
                sb.append("  Performance Metrics: None recorded\n");
            }

            String result = sb.toString();
            logger.log("getAthleteProfile", args, "Profile retrieved for " + profile.getName(),
                    System.currentTimeMillis() - start);
            return result;

        } catch (RuntimeException e) {
            String result = "Athlete not found with ID: " + athleteId;
            logger.log("getAthleteProfile", args, "NOT_FOUND", System.currentTimeMillis() - start);
            return result;
        }
    }

    @Tool(description = "Check whether the current scout has already shortlisted a specific athlete. " +
            "Returns true/false indicating shortlist status.")
    public String getShortlistStatus(
            @ToolParam(description = "The numeric ID of the athlete to check shortlist status for.") Long athleteId) {

        long start = System.currentTimeMillis();
        String args = String.format("athleteId=%d, scoutUserId=%d", athleteId, scoutUserId);

        try {
            if (athleteId == null || athleteId <= 0) {
                String result = "Invalid athlete ID.";
                logger.log("getShortlistStatus", args, result, System.currentTimeMillis() - start);
                return result;
            }

            boolean isShortlisted = shortlistRepository.existsByScoutIdAndAthleteId(scoutUserId, athleteId);
            String result = String.format("Athlete ID %d is %s on your shortlist.",
                    athleteId, isShortlisted ? "ALREADY" : "NOT");

            logger.log("getShortlistStatus", args, result, System.currentTimeMillis() - start);
            return result;

        } catch (Exception e) {
            String result = "Error checking shortlist status: " + e.getMessage();
            logger.log("getShortlistStatus", args, "ERROR", System.currentTimeMillis() - start);
            return result;
        }
    }

    @Tool(description = "Retrieve the current scout's complete shortlist/watchlist. " +
            "Returns all athletes the scout has shortlisted with their names, sports, and locations.")
    public String getMyShortlist() {

        long start = System.currentTimeMillis();

        try {
            List<com.grassroots.entity.Shortlist> shortlist = shortlistRepository.findByScoutId(scoutUserId);

            if (shortlist.isEmpty()) {
                String result = "Your shortlist is empty. You haven't shortlisted any athletes yet.";
                logger.log("getMyShortlist", "scoutUserId=" + scoutUserId, result,
                        System.currentTimeMillis() - start);
                return result;
            }

            StringBuilder sb = new StringBuilder();
            sb.append(String.format("Your shortlist contains %d athletes:\n", shortlist.size()));

            shortlist.forEach(s -> {
                Athlete a = s.getAthlete();
                String athleteName = (a != null && a.getUser() != null && a.getUser().getName() != null)
                        ? a.getUser().getName()
                        : (a != null ? "Athlete #" + a.getId() : "Unknown");
                sb.append(String.format("- Athlete ID: %d | Name: %s | Sport: %s | Location: %s, %s\n",
                        a != null ? a.getId() : 0, athleteName, a != null ? a.getSport() : "N/A",
                        (a != null && a.getCity() != null) ? a.getCity() : "N/A",
                        (a != null && a.getState() != null) ? a.getState() : "N/A"));
            });

            String result = sb.toString();
            logger.log("getMyShortlist", "scoutUserId=" + scoutUserId,
                    String.format("%d athletes in shortlist", shortlist.size()),
                    System.currentTimeMillis() - start);
            return result;

        } catch (Exception e) {
            String result = "Error retrieving shortlist: " + e.getMessage();
            logger.log("getMyShortlist", "scoutUserId=" + scoutUserId, "ERROR",
                    System.currentTimeMillis() - start);
            return result;
        }
    }
}
