package com.carland.carland_service.service;

import com.carland.carland_service.dto.booking.BookingRatingCreateRequest;
import com.carland.carland_service.dto.booking.BookingRatingView;
import com.carland.carland_service.entity.Branch;
import com.carland.carland_service.entity.Partner;
import com.carland.carland_service.entity.Rating;
import com.carland.carland_service.exceptions.MissingFieldException;
import com.carland.carland_service.exceptions.ResourceNotFoundException;
import com.carland.carland_service.repository.BranchRepository;
import com.carland.carland_service.repository.RatingRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * tr: Eski şube yorumu. Satırı yazar. {@code branches.rating} ve {@code partners.rating}
 *     artık buradan güncellenmez; o kolonlar submitted booking feedback ortalamasıdır.
 * en: Legacy branch review. Stores the row. {@code branches.rating} and {@code partners.rating}
 *     are no longer updated here; those columns are the submitted booking-feedback average.
 */
@Service
@RequiredArgsConstructor
public class BookingRatingService {

    private final RatingRepository ratingRepository;
    private final BranchRepository branchRepository;

    @Transactional
    public BookingRatingView add(Long branchId, Long userId, BookingRatingCreateRequest request) {
        if (branchId == null) {
            throw new MissingFieldException("branchId boş ola bilməz");
        }
        if (userId == null) {
            throw MissingFieldException.required("X-User-Id");
        }
        Branch branch = branchRepository.findById(branchId)
                .orElseThrow(() -> new ResourceNotFoundException("Şöbə tapılmadı"));
        Integer score = request == null ? null : request.getScore();
        String text = request == null ? null : blankToNull(request.getText());
        String reaction = request == null ? null : blankToNull(request.getReaction());
        if (score != null && (score < 1 || score > 5)) {
            throw new MissingFieldException("score 1–5 aralığında olmalıdır");
        }
        if (score == null && text == null && reaction == null) {
            throw new MissingFieldException("score, text və ya reaction tələb olunur");
        }
        Rating saved = ratingRepository.save(Rating.builder()
                .branch(branch)
                .userId(userId)
                .score(score)
                .text(text)
                .reaction(reaction)
                .build());
        Partner partner = branch.getPartner();
        return BookingRatingView.builder()
                .id(saved.getId())
                .branchId(branchId)
                .partnerId(partner == null ? null : partner.getId())
                .userId(userId)
                .score(saved.getScore())
                .text(saved.getText())
                .reaction(saved.getReaction())
                .createdAt(saved.getCreatedAt())
                .rating(branch.getRating())
                .ratingCount(storedCount(branch.getRatingCount()))
                .partnerRating(partner == null ? null : partner.getRating())
                .partnerRatingCount(partner == null ? 0L : storedCount(partner.getRatingCount()))
                .build();
    }

    static Long storedCount(Long value) {
        return value == null ? 0L : value;
    }

    private static String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
