package com.example.demo.model;

import lombok.Data;

@Data
public class Pet {
    private Long id;
    private String name;
    private String breed;
    private String type;
    private String followers;
    private String description;
    private String avatar;
    private String platform;
}
