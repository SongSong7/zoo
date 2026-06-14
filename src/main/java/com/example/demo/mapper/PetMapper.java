package com.example.demo.mapper;

import com.example.demo.model.Pet;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface PetMapper {
    List<Pet> findAll();
    Pet findById(Long id);
    void insert(Pet pet);
    void update(Pet pet);
    void delete(Long id);
    List<Pet> findByPage(@Param("offset") int offset, @Param("size") int size,
                          @Param("orderBy") String orderBy, @Param("orderDir") String orderDir);
    int count();
}
