package com.shadiwaley.server.fastmatch.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.util.List;

@Getter
@Builder
public class FastMatchPageResponse {
    private FastMatchFamilyOptionResponse sourceFamily;
    private List<FastMatchCandidateResponse> items;
    private int page;
    private int size;
    private long totalElements;
    private int totalPages;
    private boolean last;
}
