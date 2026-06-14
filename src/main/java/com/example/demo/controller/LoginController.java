package com.example.demo.controller;

import com.example.demo.model.User;
import com.example.demo.service.PetPhotoService;
import com.example.demo.service.PetService;
import com.example.demo.service.UserService;
import jakarta.servlet.http.HttpSession;
import org.springframework.web.bind.annotation.*;

import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
public class LoginController {

    private final UserService userService;
    private final PetService petService;
    private final PetPhotoService petPhotoService;

    public LoginController(UserService userService, PetService petService, PetPhotoService petPhotoService) {
        this.userService = userService;
        this.petService = petService;
        this.petPhotoService = petPhotoService;
    }

    @PostMapping("/api/login")
    public Map<String, Object> login(@RequestBody Map<String, String> body, HttpSession session) {
        String username = body.get("username");
        String password = body.get("password");

        User user = userService.findByUsername(username);
        if (userService.validatePassword(user, password)) {
            session.setAttribute("user", user);
            return Map.of("success", true, "nickname", user.getNickname());
        }
        return Map.of("success", false, "message", "用户名或密码错误");
    }

    @GetMapping("/api/user")
    public Map<String, Object> currentUser(HttpSession session) {
        User user = (User) session.getAttribute("user");
        if (user != null) {
            return Map.of("loggedIn", true, "nickname", user.getNickname(), "username", user.getUsername());
        }
        return Map.of("loggedIn", false);
    }

    @PostMapping("/api/logout")
    public Map<String, Object> logout(HttpSession session) {
        session.invalidate();
        return Map.of("success", true);
    }

    @GetMapping("/api/pets")
    public Map<String, Object> pets(@RequestParam(defaultValue = "1") int page,
                                     @RequestParam(defaultValue = "5") int size,
                                     @RequestParam(defaultValue = "type") String orderBy,
                                     @RequestParam(defaultValue = "ASC") String orderDir) {
        return petService.findByPage(page, size, orderBy, orderDir);
    }

    @PostMapping("/api/pets")
    public Map<String, Object> addPet(@RequestBody com.example.demo.model.Pet pet) {
        petService.insert(pet);
        return Map.of("success", true, "id", pet.getId());
    }

    @PutMapping("/api/pets/{id}")
    public Map<String, Object> updatePet(@PathVariable Long id, @RequestBody com.example.demo.model.Pet pet) {
        pet.setId(id);
        petService.update(pet);
        return Map.of("success", true);
    }

    @DeleteMapping("/api/pets/{id}")
    public Map<String, Object> deletePet(@PathVariable Long id) {
        petService.delete(id);
        return Map.of("success", true);
    }

    @PostMapping("/api/pets/{id}/avatar")
    public Map<String, Object> uploadAvatar(@PathVariable Long id, @RequestParam("file") MultipartFile file) {
        String url = petService.uploadAvatar(id, file);
        return Map.of("success", true, "url", url);
    }

    @GetMapping("/api/pets/{id}/photos")
    public List<com.example.demo.model.PetPhoto> getPhotos(@PathVariable Long id) {
        return petPhotoService.findByPetId(id);
    }

    @PostMapping("/api/pets/{id}/photos")
    public Map<String, Object> uploadPhoto(@PathVariable Long id, @RequestParam("file") MultipartFile file) {
        var photo = petPhotoService.upload(id, file);
        return Map.of("success", true, "id", photo.getId(), "url", photo.getUrl());
    }

    @DeleteMapping("/api/photos/{photoId}")
    public Map<String, Object> deletePhoto(@PathVariable Long photoId) {
        petPhotoService.delete(photoId);
        return Map.of("success", true);
    }
}
