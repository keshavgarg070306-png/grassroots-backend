# Architecture Decisions Record

This document records architectural decisions, trade-offs, and justifications for components in the Grassroots Radar system.

---

## ADR 1: Deferral of Apache Kafka in Favor of In-Process Asynchrony and Database-Backed Outbox

### Status
**Accepted / Deferred**

### Context
A message broker / event streaming platform like Apache Kafka is frequently recommended for decoupling long-running or resource-intensive tasks (e.g., video transcoding/analysis, real-time activity feeds, third-party webhook dispatch) from synchronous HTTP request/response loops.

However, introducing Kafka introduces substantial operational, infrastructure, and development overhead:
- Local setup requires managing ZooKeeper/KRaft, Kafka brokers, and schemas.
- Production deployment requires dedicated clusters (e.g., Confluent Cloud, MSK), which increases infrastructure costs.
- Development requires handling distributed systems problems, such as consumer group offsets, out-of-order execution, poison pills, and duplicate processing (requiring idempotent consumers).

### Decision
For the current scale of Grassroots Radar (focusing on local/regional recruitment clubs and initial launch phases), **we reject/defer the introduction of Apache Kafka**.

Instead, we will utilize simpler, lighter, and more maintainable alternatives to achieve the same decoupling of long-running operations without adding infrastructure overhead:
1. **Spring `@Async`**: For CPU-bound or I/O-bound background processing (e.g., triggering Cloudinary processing or dispatching notifications) where message durability across app restarts is not strictly critical.
2. **Transactional Outbox Pattern**: For critical events requiring guaranteed delivery (e.g., payment, user registration events). We write events to a local DB `outbox` table in the same transaction as the business operation, and a scheduled task polls and publishes them (e.g., via HTTP or simple WebSocket).

---

### Concrete Example: Decoupling Video Upload and AI Skeletal Analysis

#### 1. The Decoupled Use Case
When an athlete uploads a high-definition video highlight reel, the system must trigger a long-running AI skeletal tracking and pose analysis.
- **The Event**: `ReelUploadedEvent`
- **Synchronous path**: Upload video to Cloudinary, save `Reel` entity with status `PENDING`, and return HTTP 200/202 to the client.
- **Asynchronous path**: Run the video through the skeletal tracking engine, generate biomechanical JSON data, update `Reel`'s `aiMetadata`, and set status to `READY`.

#### 2. The Kafka Approach (Over-engineered for current scale)
```
[Client] ---> (UploadController) ---> [Save Reel PENDING]
                                           |
                                      (Produce to Kafka Topic: "reel-uploads")
                                           |
                                           v
[Kafka Broker (Topic: reel-uploads)] <--- (Consumer: PoseEstimationService)
                                           |
                                      [Run Heavy AI Tracking]
                                           |
                                      [Update Reel to READY]
```

#### 3. The Simpler Alternative (Implemented using Spring `@Async`)
We can decouple the execution in-process by declaring an asynchronous event listener. If a node crashes, the `Reel` status remains `PENDING` or `FAILED`, allowing clean retry logic.

```java
// 1. Publish ApplicationEvent inside transaction
@Transactional
public ReelResponse uploadVideo(MultipartFile file) {
    Reel reel = savePendingReel();
    // Start Cloudinary upload...
    applicationEventPublisher.publishEvent(new ReelUploadedEvent(reel.getId(), fileBytes));
    return toResponse(reel);
}

// 2. Handle Event Asynchronously in a separate thread pool
@Component
public class ReelUploadListener {

    @Async("taskExecutor") // Decoupled thread execution
    @EventListener
    public void handleReelUploaded(ReelUploadedEvent event) {
        try {
            // Invoke Pose estimation, skeletal analysis, and Cloudinary transcoding
            String aiMetadataJson = poseEstimationService.analyzeVideo(event.getFileBytes());
            
            // Update database record
            reelService.markReelReady(event.getReelId(), aiMetadataJson);
        } catch (Exception e) {
            reelService.markReelFailed(event.getReelId());
        }
    }
}
```

### Consequences
- **Pros**:
  - Zero external infrastructure dependency (No Kafka setup, no cluster costs).
  - Faster local startup time and trivial local testing (`mvn test` runs out-of-the-box).
  - Strongly transactional: database and events remain in sync.
- **Cons**:
  - In-process memory buffer limits: `@Async` uses an in-memory queue which can drop events if the server crashes mid-execution (mitigated by tracking `PENDING`/`FAILED` status in DB for easy recovery batch jobs).
  - Resource contention: Heavy video transcoding on the same JVM can affect web traffic response times (mitigated by using Cloudinary for cloud-based video transcoding/hosting instead of running it locally).
