package com.example.demo.service;

import com.example.demo.mapper.PetPhotoMapper;
import com.example.demo.model.PetPhoto;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@Service
public class PetPhotoService {

    private final PetPhotoMapper mapper;
    private final MinioService minioService;

    public PetPhotoService(PetPhotoMapper mapper, MinioService minioService) {
        this.mapper = mapper;
        this.minioService = minioService;
    }

    public List<PetPhoto> findByPetId(Long petId) {
        List<PetPhoto> photos = mapper.findByPetId(petId);
        for (PetPhoto p : photos) {
            p.setUrl(minioService.getUrl(p.getObjectName()));
        }
        return photos;
    }

    public PetPhoto upload(Long petId, MultipartFile file) {
        String objectName = minioService.upload(file);
        PetPhoto photo = new PetPhoto();
        photo.setPetId(petId);
        photo.setObjectName(objectName);
        mapper.insert(photo);
        photo.setUrl(minioService.getUrl(objectName));
        return photo;
    }

    public void delete(Long photoId) {
        PetPhoto photo = mapper.findById(photoId);
        if (photo != null) {
            minioService.delete(photo.getObjectName());
            mapper.delete(photoId);
        }
    }
}
