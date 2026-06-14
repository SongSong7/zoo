package com.example.demo.controller;

import com.example.demo.mapper.GreetingMapper;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class HelloController {

    private final GreetingMapper greetingMapper;

    public HelloController(GreetingMapper greetingMapper) {
        this.greetingMapper = greetingMapper;
    }

    @GetMapping("/hello")
    public String hello() {
        return greetingMapper.findById(1L).getMessage();
    }
}
