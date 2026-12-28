package com.shadiwaley.server.rishtapipeline.dto.response;

import com.shadiwaley.server.rishtapipeline.domain.RishtaPipelineStage;
import lombok.Builder;
import lombok.Getter;

import java.util.List;

@Getter
@Builder
public class RishtaPipelineKanbanColumnResponse {

    private RishtaPipelineStage stage;
    private String label;
    private long count;
    private int page;
    private int size;
    private long totalElements;
    private boolean hasMore;
    private List<RishtaPipelineItemResponse> items;
}