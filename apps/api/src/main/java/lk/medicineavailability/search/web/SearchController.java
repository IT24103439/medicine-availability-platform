package lk.medicineavailability.search.web;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lk.medicineavailability.platform.PageResponse;
import lk.medicineavailability.search.SearchResultResponse;
import lk.medicineavailability.search.SearchService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/search")
class SearchController {

    private final SearchService searchService;

    SearchController(SearchService searchService) {
        this.searchService = searchService;
    }

    @GetMapping
    PageResponse<SearchResultResponse> search(
            @RequestParam
                    @Size(max = 100)
                    @Pattern(regexp = "(?s)\\s*\\S.*\\S\\s*", message = "must contain at least 2 characters")
                    String medicine,
            @RequestParam(defaultValue = "") @Size(max = 100) String location,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size) {
        return searchService.search(medicine, location, page, size);
    }
}
