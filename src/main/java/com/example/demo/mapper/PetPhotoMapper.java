package com.example.demo.mapper;

import com.example.demo.model.PetPhoto;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface PetPhotoMapper {
    List<PetPhoto> findByPetId(Long petId);
    void insert(PetPhoto photo);
    void delete(Long id);
    PetPhoto findById(Long id);
}
