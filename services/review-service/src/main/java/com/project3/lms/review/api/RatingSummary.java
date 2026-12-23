package com.project3.lms.review.api;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import com.project3.lms.review.infrastructure.ReviewRepository.RatingCount;

public record RatingSummary(long courseId, Double averageRating, long totalReviews, Map<Integer, Long> distribution) {

    public static RatingSummary of(long courseId, List<RatingCount> counts) {
        Map<Integer, Long> distribution = new TreeMap<>(Map.of(1, 0L, 2, 0L, 3, 0L, 4, 0L, 5, 0L));
        counts.forEach(c -> distribution.put(c.rating(), c.reviews()));
        long total = counts.stream().mapToLong(RatingCount::reviews).sum();
        long stars = counts.stream().mapToLong(c -> c.rating() * c.reviews()).sum();
        Double average = total == 0 ? null : Math.round(10.0 * stars / total) / 10.0;
        return new RatingSummary(courseId, average, total, distribution);
    }
}
