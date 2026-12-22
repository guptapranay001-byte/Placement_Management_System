package com.placement.common;

import com.placement.common.exception.BadRequestException;
import com.placement.common.util.SearchLikeSupport;
import com.placement.common.util.SortValidationUtil;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SearchLikeSupportAndPaginationUnitTest {

    @Test
    void toContainsPattern_escapesWildcardsAndBackslashesAndHandlesNullOrBlank() {
        assertThat(SearchLikeSupport.toContainsPattern(null)).isNull();
        assertThat(SearchLikeSupport.toContainsPattern("   \t\n  ")).isNull();
        assertThat(SearchLikeSupport.toContainsPattern("  Java_Dev  ")).isEqualTo("%java\\_dev%");
        assertThat(SearchLikeSupport.toContainsPattern("100%")).isEqualTo("%100\\%%");
        assertThat(SearchLikeSupport.toContainsPattern("a\\b_c%d")).isEqualTo("%a\\\\b\\_c\\%d%");
    }

    @Test
    void validateOffset_allowsUpToIntegerMaxValueAndRejectsOverflowWithBadRequest() {
        assertThat(SortValidationUtil.validateOffset(null)).isZero();
        assertThat(SortValidationUtil.validateOffset(Pageable.unpaged())).isZero();
        assertThat(SortValidationUtil.validateOffset(PageRequest.of(2, 25))).isEqualTo(50);

        Pageable exactMaxOffset = new OffsetBoundaryPageable(Integer.MAX_VALUE, 10);
        assertThat(SortValidationUtil.validateOffset(exactMaxOffset)).isEqualTo(Integer.MAX_VALUE);

        Pageable overflowOffset = new OffsetBoundaryPageable((long) Integer.MAX_VALUE + 1L, 10);
        assertThatThrownBy(() -> SortValidationUtil.validateOffset(overflowOffset))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("offset");

        Pageable hugePage = PageRequest.of(30_000_000, 100, Sort.by("id"));
        assertThatThrownBy(() -> SortValidationUtil.validateSort(hugePage, Set.of("id"), "id"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("offset");
    }

    private record OffsetBoundaryPageable(long offset, int pageSize) implements Pageable {
        @Override
        public int getPageNumber() {
            return (int) (offset / pageSize);
        }

        @Override
        public int getPageSize() {
            return pageSize;
        }

        @Override
        public long getOffset() {
            return offset;
        }

        @Override
        public Sort getSort() {
            return Sort.unsorted();
        }

        @Override
        public Pageable next() {
            return this;
        }

        @Override
        public Pageable previousOrFirst() {
            return this;
        }

        @Override
        public Pageable first() {
            return this;
        }

        @Override
        public Pageable withPage(int pageNumber) {
            return this;
        }

        @Override
        public boolean hasPrevious() {
            return offset > 0;
        }
    }
}
