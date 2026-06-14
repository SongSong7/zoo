package com.example.demo.mapper;

import com.example.demo.model.Greeting;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface GreetingMapper {
    Greeting findById(Long id);
}