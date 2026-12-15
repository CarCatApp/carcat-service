package com.carland.carland_service.repository;


import com.carland.carland_service.entity.UserPhoto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/**
 * tr: UserPhoto entity'si için JPA repository; kullanıcı profil fotoğraflarını sorgular.
 * en: JPA repository for the UserPhoto entity; queries user profile photos.
 */
@Repository
public interface UserPhotoRepository extends JpaRepository<UserPhoto, Long> {

    @Query("""
            select p from UserPhoto p
            where p.userId = :userId
              and p.userPhoneNumber = :phoneNumber
              and (p.ownerType is null or p.ownerType = 'USER')
            """)
    UserPhoto findByUserIdAndUserPhoneNumber(@Param("userId") Long userId, @Param("phoneNumber") String phoneNumber);

    @Query("""
            select p from UserPhoto p
            where p.userId = :userId
              and (p.ownerType is null or p.ownerType = 'USER')
            order by p.imageId desc
            """)
    UserPhoto findFirstByUserIdOrderByImageIdDesc(@Param("userId") Long userId);

    UserPhoto findByUserIdAndUserPhoneNumberAndOwnerType(Long userId, String phoneNumber, String ownerType);



}







