
package ru.practicum.ewm.repository;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

public class OffsetBasedPageRequest implements Pageable {

    private final int offset;
    private final int pageSize;
    private final Sort sort;

    public OffsetBasedPageRequest(int offset, int pageSize, Sort sort) {
        if (offset < 0 || pageSize < 1) {
            throw new IllegalArgumentException(
                    "Offset must be non-negative and page size must be positive"
            );
        }

        this.offset = offset;
        this.pageSize = pageSize;
        this.sort = sort == null ? Sort.unsorted() : sort;
    }

    @Override
    public int getPageNumber() {
        return offset / pageSize;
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
        return sort;
    }

    @Override
    public Pageable next() {
        return new OffsetBasedPageRequest(
                offset + pageSize,
                pageSize,
                sort
        );
    }

    @Override
    public Pageable previousOrFirst() {
        return hasPrevious()
                ? new OffsetBasedPageRequest(
                Math.max(0, offset - pageSize),
                pageSize,
                sort
        )
                : first();
    }

    @Override
    public Pageable first() {
        return new OffsetBasedPageRequest(0, pageSize, sort);
    }

    @Override
    public Pageable withPage(int pageNumber) {
        if (pageNumber < 0) {
            throw new IllegalArgumentException(
                    "Page index must not be negative"
            );
        }

        return new OffsetBasedPageRequest(
                Math.multiplyExact(pageNumber, pageSize),
                pageSize,
                sort
        );
    }

    @Override
    public boolean hasPrevious() {
        return offset > 0;
    }
}
