package com.carland.carland_service.repository;

import com.carland.carland_service.entity.BranchDirectConversation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface BranchDirectConversationRepository extends JpaRepository<BranchDirectConversation, Long> {

    Optional<BranchDirectConversation> findByBranch_IdAndCustomerUserId(Long branchId, Long customerUserId);

    @Query("select c from BranchDirectConversation c join fetch c.branch where c.id = :id")
    Optional<BranchDirectConversation> findWithBranch(@Param("id") Long id);
}
