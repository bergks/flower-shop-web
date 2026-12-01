package ru.mirea.flowershop.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.http.HttpStatus;
import ru.mirea.flowershop.dto.AdminDtos.PageView;
import ru.mirea.flowershop.error.ApiException;

import java.util.List;
import java.util.Locale;
import java.util.Set;

final class AdminQueries {
    static final char LIKE_ESCAPE = '!';

    private AdminQueries() {}

    static Pageable pageable(Integer page, Integer size, String sort, Set<String> allowed) {
        Sort ordering = Sort.by(Sort.Direction.DESC, "createdAt");
        if (sort != null) {
            var parts = sort.split(",", -1);
            if (parts.length != 2 || !allowed.contains(parts[0].strip())) {
                throw invalid("Unsupported sort field or format");
            }
            var direction = Sort.Direction.fromOptionalString(parts[1].strip())
                    .orElseThrow(() -> invalid("Sort direction must be asc or desc"));
            ordering = Sort.by(direction, parts[0].strip());
        }
        return PageRequest.of(page == null ? 0 : page, size == null ? 20 : size, ordering.and(Sort.by("id")));
    }

    static <T> Page<T> read(JpaSpecificationExecutor<T> repository, Specification<T> specification, Pageable pageable) {
        if (pageable.getOffset() <= Integer.MAX_VALUE) {
            return repository.findAll(specification, pageable);
        }
        long count = repository.count(specification);
        if (pageable.getOffset() < count) {
            throw invalid("Page offset exceeds the supported range");
        }
        return new PageImpl<>(List.of(), pageable, count);
    }

    static <T> PageView<T> view(Page<T> page) {
        return new PageView<>(page.getContent(), page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
    }

    static String containsPattern(String search) {
        if (search == null || search.isBlank()) {
            return null;
        }
        return "%" + search.strip().toLowerCase(Locale.ROOT)
                .replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
    }

    static ApiException invalid(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", message);
    }
}
