package com.grassroots.dto;

import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CreateConnectionRequest {
    @Size(max = 1000, message = "Notes cannot exceed 1000 characters")
    private String notes;
}
