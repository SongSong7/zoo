package com.example.demo.model;

import lombok.Data;

@Data
public class PetPhoto {
    private Long id;
    private Long petId;
    private String objectName;
    private String url;
}
