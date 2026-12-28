package com.shadiwaley.server.crm.recommendation.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CustomerRecommendationPageResponse {

    private List<CustomerRecommendationHistoryItem> recommendations;
    private int page;
    private int size;
    private long totalElements;
    private int totalPages;
    private boolean last;
}

