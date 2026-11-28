package com.grassroots.dto;

import com.grassroots.entity.Role;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class GoogleAuthRequest {
    private String idToken;
    private String email;
    private String name;
    private Role role;
    private String sport;
    private String city;
    private String state;
}
