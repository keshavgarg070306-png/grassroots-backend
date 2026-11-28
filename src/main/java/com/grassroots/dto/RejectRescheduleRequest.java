package com.grassroots.dto;

import jakarta.validation.constraints.Size;
import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RejectRescheduleRequest {

    @Size(max = 500, message = "Reason cannot exceed 500 characters")
    private String reason;
}
