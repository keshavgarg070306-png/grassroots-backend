package com.grassroots.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MapPinResponse {
    private Long id;
    private String name;
    private String sport;
    private String city;
    private Double latitude;
    private Double longitude;
}
