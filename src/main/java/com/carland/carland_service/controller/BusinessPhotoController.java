package com.carland.carland_service.controller;

import com.carland.carland_service.dto.response.GeneratePhotoResponse;
import com.carland.carland_service.dto.response.PhotoResponse;
import com.carland.carland_service.service.BusinessPhotoService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/business")
@RequiredArgsConstructor
public class BusinessPhotoController {

    private final BusinessPhotoService businessPhotoService;

    @PostMapping(value = "/car/{carId}/photo/generate", produces = MediaType.APPLICATION_JSON_VALUE)
    public GeneratePhotoResponse generateCarPhoto(@PathVariable Long carId,
                                                  @RequestHeader("phoneNumber") String phoneNumber,
                                                  @RequestHeader("X-Business-User-Id") String businessUserId,
                                                  @RequestHeader("Accept-Language") String acceptLanguage) {
        return businessPhotoService.generateCarPhoto(carId, phoneNumber, businessUserId, acceptLanguage);
    }

    @GetMapping(value = "/car/{carId}/photo", produces = MediaType.ALL_VALUE)
    public ResponseEntity<byte[]> carPhoto(@PathVariable Long carId,
                                           @RequestHeader("phoneNumber") String phoneNumber,
                                           @RequestHeader("X-Business-User-Id") String businessUserId,
                                           @RequestHeader("Accept-Language") String acceptLanguage) {
        return businessPhotoService.carPhoto(carId, phoneNumber, businessUserId, acceptLanguage);
    }

    @GetMapping(value = "/profile/photo", produces = MediaType.ALL_VALUE)
    public ResponseEntity<byte[]> profilePhoto(@RequestHeader("phoneNumber") String phoneNumber,
                                               @RequestHeader("X-Business-User-Id") String businessUserId,
                                               @RequestHeader("Accept-Language") String acceptLanguage) {
        return businessPhotoService.profilePhoto(phoneNumber, businessUserId, acceptLanguage);
    }

    @PostMapping(value = "/profile/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public PhotoResponse uploadProfilePhoto(@RequestPart("file") MultipartFile file,
                                            @RequestHeader("phoneNumber") String phoneNumber,
                                            @RequestHeader("X-Business-User-Id") String businessUserId,
                                            @RequestHeader("Accept-Language") String acceptLanguage) {
        return businessPhotoService.uploadProfilePhoto(file, phoneNumber, businessUserId, acceptLanguage);
    }

    @DeleteMapping("/profile/photo")
    public PhotoResponse deleteProfilePhoto(@RequestHeader("phoneNumber") String phoneNumber,
                                            @RequestHeader("X-Business-User-Id") String businessUserId,
                                            @RequestHeader("Accept-Language") String acceptLanguage) {
        return businessPhotoService.deleteProfilePhoto(phoneNumber, businessUserId, acceptLanguage);
    }
}
