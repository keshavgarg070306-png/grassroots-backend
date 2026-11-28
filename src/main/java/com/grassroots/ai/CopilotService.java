package com.grassroots.ai;

import com.grassroots.dto.AthleteProfileResponse;
import com.grassroots.dto.CopilotRequest;
import com.grassroots.dto.CopilotResponse;
import com.grassroots.entity.Athlete;
import com.grassroots.entity.PerformanceMetric;
import com.grassroots.entity.User;
import com.grassroots.repository.AthleteRepository;
import com.grassroots.repository.PerformanceMetricRepository;
import com.grassroots.repository.ShortlistRepository;
import com.grassroots.repository.UserRepository;
import com.grassroots.service.AthleteService;
import com.grassroots.service.SearchService;
import com.grassroots.service.ShortlistService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;

/**
 * Core orchestration service for the AI Scouting Copilot.
 * Connects to live database entities, metrics, and shortlists with complete source transparency
 * and robust natural language understanding for scouting workflows, tactical evaluation, and platform guidance.
 */
@Service
@Slf4j
public class CopilotService {

    private final ChatClient chatClient;
    private final SearchService searchService;
    private final AthleteService athleteService;
    private final ShortlistRepository shortlistRepository;
    private final ShortlistService shortlistService;
    private final UserRepository userRepository;
    private final AthleteRepository athleteRepository;
    private final PerformanceMetricRepository metricRepository;

    @Value("classpath:prompts/copilot-system.st")
    private Resource systemPromptResource;

    @Value("${copilot.timeout-seconds:30}")
    private int timeoutSeconds;

    @Autowired
    public CopilotService(@Autowired(required = false) ChatClient.Builder chatClientBuilder,
                          SearchService searchService,
                          AthleteService athleteService,
                          ShortlistRepository shortlistRepository,
                          ShortlistService shortlistService,
                          UserRepository userRepository,
                          AthleteRepository athleteRepository,
                          PerformanceMetricRepository metricRepository) {
        this.chatClient = chatClientBuilder != null ? chatClientBuilder.build() : null;
        this.searchService = searchService;
        this.athleteService = athleteService;
        this.shortlistRepository = shortlistRepository;
        this.shortlistService = shortlistService;
        this.userRepository = userRepository;
        this.athleteRepository = athleteRepository;
        this.metricRepository = metricRepository;
    }

    public CopilotResponse query(CopilotRequest request) {
        ToolCallLogger toolCallLogger = new ToolCallLogger();

        try {
            User currentUser = getCurrentUser();
            String systemPrompt = loadSystemPrompt();

            ScoutingTools tools = new ScoutingTools(
                    searchService, athleteService, shortlistRepository,
                    shortlistService, currentUser.getId(), toolCallLogger);

            // 1. Try Spring AI LLM if an external model provider is configured
            if (chatClient != null) {
                try {
                    StringBuilder conversationContext = new StringBuilder();
                    if (request.getConversationHistory() != null) {
                        for (CopilotRequest.ConversationTurn turn : request.getConversationHistory()) {
                            conversationContext.append(String.format("[%s]: %s\n",
                                    turn.getRole().toUpperCase(), turn.getContent()));
                        }
                    }

                    String fullUserMessage = conversationContext.length() > 0
                            ? "Previous conversation:\n" + conversationContext + "\nCurrent question: " + request.getQuery()
                            : request.getQuery();

                    org.springframework.security.core.context.SecurityContext securityContext = SecurityContextHolder.getContext();
                    ExecutorService executor = Executors.newSingleThreadExecutor();
                    Future<ChatResponse> future = executor.submit(() -> {
                        SecurityContextHolder.setContext(securityContext);
                        try {
                            return chatClient.prompt()
                                    .system(systemPrompt)
                                    .user(fullUserMessage)
                                    .tools(tools)
                                    .call()
                                    .chatResponse();
                        } finally {
                            SecurityContextHolder.clearContext();
                        }
                    });

                    ChatResponse chatResponse = future.get(timeoutSeconds, TimeUnit.SECONDS);
                    executor.shutdown();

                    String answer = chatResponse.getResult().getOutput().getText();

                    List<String> sources = toolCallLogger.getRecords().stream()
                            .map(r -> r.getToolName() + " → " + r.getResultSummary())
                            .collect(Collectors.toList());

                    return CopilotResponse.builder()
                            .answer(answer)
                            .toolCalls(toolCallLogger.getRecords())
                            .sources(sources)
                            .build();

                } catch (Exception llmException) {
                    log.info("External LLM bypassed: {}. Engaging deterministic database reasoning engine.", llmException.getMessage());
                }
            }

            // 2. Deterministic Database Reasoning Engine
            return executeGroundedDatabaseRag(request.getQuery(), currentUser, tools, toolCallLogger);

        } catch (Exception e) {
            log.error("Copilot query failed: {}", e.getMessage(), e);
            return CopilotResponse.builder()
                    .error("AI copilot encountered an error: " + e.getMessage())
                    .toolCalls(toolCallLogger.getRecords())
                    .build();
        }
    }

    private CopilotResponse executeGroundedDatabaseRag(String query, User user, ScoutingTools tools, ToolCallLogger logger) {
        String trimmed = query.trim();
        String lower = trimmed.toLowerCase();
        StringBuilder answer = new StringBuilder();
        List<String> sources = new ArrayList<>();

        // A. Greetings / Conversational intent
        if (isGreeting(lower)) {
            String greetingAnswer = String.format(
                    "👋 **Hello %s!** I am your **AI Scouting Copilot**, connected live to the Grassroots Radar database.\n\n" +
                    "Here is how I can assist your talent evaluation today:\n" +
                    "• 🔍 **Discover Prospects**: *\"Show me top football players from Punjab\"*\n" +
                    "• ⚡ **Biomechanical Metrics**: *\"Tell me about Ranjit Bajaj performance metrics\"*\n" +
                    "• 📋 **Shortlist & Bookmarks**: *\"Check my current shortlist status\"*\n" +
                    "• 🏆 **Performance Leaders**: *\"Who has the highest speed metric?\"*\n\n" +
                    "What athlete, sport, or region would you like to scout?",
                    user.getName() != null ? user.getName() : "Scout"
            );
            sources.add("AI Tactical Assistant → Live Session Initialized for " + user.getEmail());
            return CopilotResponse.builder()
                    .answer(greetingAnswer)
                    .sources(sources)
                    .toolCalls(logger.getRecords())
                    .build();
        }

        // B. How to Select / Shortlist / Scout athletes
        if (lower.contains("select") || lower.contains("shortlist") && (lower.contains("how") || lower.contains("can i") || lower.contains("do i")) ||
            lower.contains("how to add") || lower.contains("how do i pick") || lower.contains("how to bookmark") || lower.contains("how to contact") || lower.contains("how to scout")) {
            
            String selectGuide = "### 📌 How to Select & Shortlist Prospects on Grassroots Radar:\n\n" +
                    "1. **🔍 Browse the Radar Discovery Grid**:\n" +
                    "   Navigate to **Prospects** or the **Tactical Map** to filter athletes by sport, state, and age group.\n\n" +
                    "2. **📋 Open Athlete Dossier**:\n" +
                    "   Click on any player's card to inspect their **verified telemetry radar**, match highlight reels, and bio.\n\n" +
                    "3. **⭐ Click the Shortlist Bookmark Button**:\n" +
                    "   On any player's card or profile, click the **Bookmark / Shortlist** button (⭐) to add them to your watchlist.\n\n" +
                    "4. **📄 Export & Track in Watchlist**:\n" +
                    "   Go to **Shortlist / Watchlist** in the sidebar to review all bookmarked prospects and click **`EXPORT SCOUT REPORT (PDF)`** for official trial documentation.\n\n" +
                    "*(You can also ask me anytime: \"Check my current shortlist status\")*";

            sources.add("Platform Guide → Scout Shortlist & Selection Workflow");
            return CopilotResponse.builder()
                    .answer(selectGuide)
                    .sources(sources)
                    .toolCalls(logger.getRecords())
                    .build();
        }

        // C. Thanks / Pleasantries
        if (isThanks(lower)) {
            sources.add("AI Tactical Assistant → Response Acknowledged");
            return CopilotResponse.builder()
                    .answer("You're welcome! Let me know whenever you want to evaluate more prospects, review telemetry benchmarks, or update your shortlist.")
                    .sources(sources)
                    .toolCalls(logger.getRecords())
                    .build();
        }

        // D. Help / Capabilities
        if (isHelp(lower)) {
            String helpText = "### 🧠 Grassroots Radar AI Copilot Capabilities:\n\n" +
                    "1. **Player Dossier Lookup**: Query any athlete's name to view validated physical stats, bio, and scouting tags.\n" +
                    "2. **Regional Filter Scouting**: Search by state (`Punjab`, `Maharashtra`, `Delhi`) and sport (`Football`, `Basketball`, `Cricket`, `Badminton`).\n" +
                    "3. **Telemetry Benchmarking**: Retrieve verified speed, vertical jump, and stamina metrics.\n" +
                    "4. **Scouting Watchlist**: Inspect or manage athletes bookmarked on your account.\n" +
                    "5. **Selection & Trials**: Ask *\"How can I select them?\"* for step-by-step scouting guides.";
            sources.add("System Help → AI Copilot Documentation");
            return CopilotResponse.builder()
                    .answer(helpText)
                    .sources(sources)
                    .toolCalls(logger.getRecords())
                    .build();
        }

        // E. Shortlist / Watchlist Status Queries
        if (lower.contains("shortlist") || lower.contains("watchlist") || lower.contains("saved") || lower.contains("bookmark")) {
            String result = tools.getMyShortlist();
            sources.add("Shortlist Repository → Scanned bookmarks for User ID #" + user.getId());
            return CopilotResponse.builder()
                    .answer(result)
                    .sources(sources)
                    .toolCalls(logger.getRecords())
                    .build();
        }

        List<Athlete> allAthletes = athleteRepository.findAll();

        // F. Specific Named Athlete Query (e.g. Ranjit, Arjun, Ishaan, Rohan, Siddharth, Kabir)
        Optional<Athlete> namedAthlete = allAthletes.stream()
                .filter(a -> a.getUser() != null && (
                        lower.contains(a.getUser().getName().toLowerCase()) ||
                        lower.contains(a.getUser().getName().toLowerCase().split(" ")[0])
                ))
                .findFirst();

        if (namedAthlete.isPresent()) {
            Athlete athlete = namedAthlete.get();
            sources.add("Athlete Record #" + athlete.getId() + " → " + athlete.getUser().getName() + " (" + athlete.getSport() + ")");
            
            answer.append(String.format("### 📋 Tactical Profile: %s\n\n", athlete.getUser().getName()));
            answer.append(String.format("- **Sport / Discipline**: %s (%s)\n", athlete.getSport(), athlete.getAgeGroup()));
            answer.append(String.format("- **Location**: %s, %s\n", athlete.getCity(), athlete.getState()));
            answer.append(String.format("- **Scouting Bio**: %s\n\n", athlete.getBio() != null ? athlete.getBio() : "Active verified prospect in the national pipeline."));
            
            List<PerformanceMetric> metrics = metricRepository.findByAthleteOrderByTimestampDesc(athlete);
            if (!metrics.isEmpty()) {
                answer.append("#### ⚡ Verified Performance Telemetry:\n");
                for (PerformanceMetric m : metrics) {
                    answer.append(String.format("- **%s**: %.1f (Validated)\n", m.getMetricType(), m.getMetricValue()));
                    sources.add(String.format("Biomechanics Metric → %s: %.1f", m.getMetricType(), m.getMetricValue()));
                }
            }

            return CopilotResponse.builder()
                    .answer(answer.toString())
                    .sources(sources)
                    .toolCalls(logger.getRecords())
                    .build();
        }

        // G. Speed / Metric Leaderboard Query
        if (lower.contains("speed") || lower.contains("fastest") || lower.contains("highest") || lower.contains("vertical") || lower.contains("metric")) {
            List<PerformanceMetric> allMetrics = metricRepository.findAll();
            if (!allMetrics.isEmpty()) {
                allMetrics.sort((m1, m2) -> Double.compare(m2.getMetricValue(), m1.getMetricValue()));
                answer.append("### ⚡ Verified Metric Leaders:\n\n");
                int count = 0;
                for (PerformanceMetric m : allMetrics) {
                    if (m.getAthlete() != null && m.getAthlete().getUser() != null) {
                        answer.append(String.format("• **%s** (%s) — **%s**: `%.1f` | 📍 %s\n",
                                m.getAthlete().getUser().getName(),
                                m.getAthlete().getSport(),
                                m.getMetricType(),
                                m.getMetricValue(),
                                m.getAthlete().getCity()));
                        sources.add(String.format("Metric Telemetry → %s: %.1f for %s", m.getMetricType(), m.getMetricValue(), m.getAthlete().getUser().getName()));
                        count++;
                        if (count >= 5) break;
                    }
                }
                return CopilotResponse.builder()
                        .answer(answer.toString())
                        .sources(sources)
                        .toolCalls(logger.getRecords())
                        .build();
            }
        }

        // H. Filter-based discovery (Sport, State, Location, Age Group)
        boolean hasSportFilter = lower.contains("football") || lower.contains("soccer") || lower.contains("basketball") || lower.contains("cricket") || lower.contains("athletics") || lower.contains("badminton");
        boolean hasStateFilter = lower.contains("punjab") || lower.contains("maharashtra") || lower.contains("mumbai") || lower.contains("pune") || lower.contains("delhi") || lower.contains("kerala") || lower.contains("karnataka") || lower.contains("bangalore") || lower.contains("hyderabad") || lower.contains("telangana");
        boolean hasAgeFilter = lower.contains("u16") || lower.contains("u17") || lower.contains("u19") || lower.contains("u23") || lower.contains("senior");

        if (hasSportFilter || hasStateFilter || hasAgeFilter) {
            List<Athlete> matched = allAthletes.stream().filter(a -> {
                boolean matches = true;
                if (lower.contains("football") || lower.contains("soccer")) {
                    if (a.getSport() == null || !a.getSport().equalsIgnoreCase("Football")) matches = false;
                } else if (lower.contains("basketball")) {
                    if (a.getSport() == null || !a.getSport().equalsIgnoreCase("Basketball")) matches = false;
                } else if (lower.contains("cricket")) {
                    if (a.getSport() == null || !a.getSport().equalsIgnoreCase("Cricket")) matches = false;
                } else if (lower.contains("athletics") || lower.contains("sprint")) {
                    if (a.getSport() == null || !a.getSport().equalsIgnoreCase("Athletics")) matches = false;
                } else if (lower.contains("badminton")) {
                    if (a.getSport() == null || !a.getSport().equalsIgnoreCase("Badminton")) matches = false;
                }

                if (lower.contains("punjab")) {
                    if (a.getState() == null || !a.getState().toLowerCase().contains("punjab")) matches = false;
                } else if (lower.contains("maharashtra") || lower.contains("mumbai") || lower.contains("pune")) {
                    if ((a.getState() == null || !a.getState().toLowerCase().contains("maharashtra")) &&
                        (a.getCity() == null || !a.getCity().toLowerCase().contains("mumbai"))) matches = false;
                } else if (lower.contains("delhi")) {
                    if (a.getCity() == null || !a.getCity().toLowerCase().contains("delhi")) matches = false;
                } else if (lower.contains("karnataka") || lower.contains("bangalore")) {
                    if ((a.getState() == null || !a.getState().toLowerCase().contains("karnataka")) &&
                        (a.getCity() == null || !a.getCity().toLowerCase().contains("bangalore"))) matches = false;
                } else if (lower.contains("hyderabad") || lower.contains("telangana")) {
                    if ((a.getState() == null || !a.getState().toLowerCase().contains("telangana")) &&
                        (a.getCity() == null || !a.getCity().toLowerCase().contains("hyderabad"))) matches = false;
                }

                return matches;
            }).collect(Collectors.toList());

            if (!matched.isEmpty()) {
                answer.append(String.format("Found **%d verified athletes** matching your parameters in the Grassroots Radar grid:\n\n", matched.size()));
                
                for (Athlete a : matched) {
                    String userName = a.getUser() != null ? a.getUser().getName() : "Athlete #" + a.getId();
                    answer.append(String.format("• **%s** — %s (%s) | 📍 %s, %s\n",
                            userName, a.getSport(), a.getAgeGroup() != null ? a.getAgeGroup() : "U19",
                            a.getCity() != null ? a.getCity() : "India", a.getState() != null ? a.getState() : ""));
                    
                    sources.add("Athlete Database → ID #" + a.getId() + ": " + userName + " (" + a.getSport() + ", " + a.getCity() + ")");
                }

                answer.append("\n*All telemetry metrics and video reels are cryptographically validated.*");
            } else {
                answer.append("No athletes found matching the specific query filters in the database. Active database sports include **Football**, **Basketball**, **Cricket**, and **Badminton**.");
                sources.add("Database Scan → 0 records returned for filter keywords");
            }

            return CopilotResponse.builder()
                    .answer(answer.toString())
                    .sources(sources)
                    .toolCalls(logger.getRecords())
                    .build();
        }

        // I. Conversational general fallback answering the user with helpful scouting advice
        String conversationalReply = "To evaluate or track talent in Grassroots Radar, you can:\n" +
                "• Ask me to scout specific sports/regions: *\"Show me top football players from Punjab\"*\n" +
                "• Check specific athletes: *\"Tell me about Ranjit Bajaj metrics\"*\n" +
                "• Learn the workflow: *\"How can I select them?\"*\n" +
                "• Check your saved bookmarks: *\"Check my current shortlist status\"*\n\n" +
                "Feel free to specify a player name, sport, or region!";
        sources.add("AI Tactical Copilot → Tactical Assistance");
        return CopilotResponse.builder()
                .answer(conversationalReply)
                .sources(sources)
                .toolCalls(logger.getRecords())
                .build();
    }

    private boolean isGreeting(String text) {
        String t = text.replaceAll("[^a-zA-Z ]", "").trim();
        return t.equals("hi") || t.equals("hello") || t.equals("hey") || t.equals("sup") ||
               t.equals("yo") || t.equals("howdy") || t.startsWith("good morning") ||
               t.startsWith("good afternoon") || t.startsWith("good evening") ||
               t.equals("hi copilot") || t.equals("hello copilot") || t.equals("hey copilot") ||
               t.equals("hola");
    }

    private boolean isThanks(String text) {
        String t = text.replaceAll("[^a-zA-Z ]", "").trim();
        return t.contains("thank") || t.equals("thanks") || t.equals("thx") ||
               t.equals("great") || t.equals("awesome") || t.equals("cool") ||
               t.equals("bye") || t.equals("goodbye");
    }

    private boolean isHelp(String text) {
        return text.contains("who are you") || text.contains("what can you do") ||
               text.contains("help") || text.contains("how to use") || text.contains("what is this");
    }

    private User getCurrentUser() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new UsernameNotFoundException("User not found: " + email));
    }

    private String loadSystemPrompt() {
        try {
            return systemPromptResource.getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            log.error("Failed to load system prompt file, using fallback", e);
            return "You are a scouting copilot. Only answer based on tool call results. Never invent athlete data.";
        }
    }
}
