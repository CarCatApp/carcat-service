package com.carland.carland_service.repository;

import com.carland.carland_service.entity.BusinessCustomer;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BusinessCustomerRepository extends JpaRepository<BusinessCustomer, Long> {

    BusinessCustomer findByPhoneNumber(String phoneNumber);

    BusinessCustomer findByBusinessUserId(Long businessUserId);

    BusinessCustomer findByBusinessUserIdAndPhoneNumberAndStatus(Long businessUserId, String phoneNumber, String status);
}
