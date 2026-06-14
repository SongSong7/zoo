package com.example.demo.service;

import com.example.demo.mapper.PetMapper;
import com.example.demo.model.Pet;
import org.springframework.stereotype.Service;

import org.springframework.web.multipart.MultipartFile;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class PetService {

    private final PetMapper petMapper;
    private final MinioService minioService;

    public PetService(PetMapper petMapper, MinioService minioService) {
        this.petMapper = petMapper;
        this.minioService = minioService;
    }

    public List<Pet> findAll() {
        return petMapper.findAll();
    }

    private static final java.util.Set<String> ALLOWED_SORT = java.util.Set.of("id", "name", "type", "followers", "platform");

    public Map<String, Object> findByPage(int page, int size, String orderBy, String orderDir) {
        if (orderBy == null || !ALLOWED_SORT.contains(orderBy)) orderBy = "type";
        if (orderDir == null || (!orderDir.equalsIgnoreCase("ASC") && !orderDir.equalsIgnoreCase("DESC"))) orderDir = "ASC";

        int offset = (page - 1) * size;
        List<Pet> list = petMapper.findByPage(offset, size, orderBy, orderDir.toUpperCase());
        int total = petMapper.count();
        int totalPages = (int) Math.ceil((double) total / size);

        // 给有头像的 pet 生成预签名 URL
        for (Pet pet : list) {
            if (pet.getAvatar() != null && !pet.getAvatar().isEmpty()) {
                pet.setAvatar(minioService.getUrl(pet.getAvatar()));
            }
        }

        Map<String, Object> result = new HashMap<>();
        result.put("list", list);
        result.put("page", page);
        result.put("size", size);
        result.put("total", total);
        result.put("totalPages", totalPages);
        return result;
    }

    public String uploadAvatar(Long petId, MultipartFile file) {
        String objectName = minioService.upload(file);
        Pet pet = petMapper.findById(petId);
        if (pet.getAvatar() != null && !pet.getAvatar().isEmpty()) {
            minioService.delete(pet.getAvatar()); // 删掉旧头像
        }
        pet.setAvatar(objectName);
        petMapper.update(pet);
        return minioService.getUrl(objectName);
    }

    public Pet findById(Long id) {
        return petMapper.findById(id);
    }

    public void insert(Pet pet) {
        petMapper.insert(pet);
    }

    public void update(Pet pet) {
        petMapper.update(pet);
    }

    public void delete(Long id) {
        petMapper.delete(id);
    }
}
