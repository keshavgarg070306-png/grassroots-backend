package com.grassroots.dto;

import lombok.Data;

@Data
public class ScoutProfileRequest {
    private String organization;
    private String specialization;
    private String location;
    private String experience;
    private String bio;
    private String contactPhone;
    private boolean phonePublic;
}
