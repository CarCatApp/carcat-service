package com.carland.carland_service.dto.booking;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * tr: Head admin sohbet kutusundaki şube seçenekleri.
 * en: Branch options in the head-admin chat dock.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StaffChatBranchOption {
    Long id;
    String name;
}
