package com.smartops.ticketservice.service;

import com.smartops.ticketservice.domain.Category;
import com.smartops.ticketservice.dto.CategoryRequest;
import com.smartops.ticketservice.dto.CategoryResponse;
import com.smartops.ticketservice.exception.ConflictException;
import com.smartops.ticketservice.exception.NotFoundException;
import com.smartops.ticketservice.repository.CategoryRepository;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class CategoryService {

    private final CategoryRepository categories;

    public CategoryService(CategoryRepository categories) {
        this.categories = categories;
    }

    @Transactional(readOnly = true)
    public List<CategoryResponse> list(boolean includeInactive) {
        List<Category> found = includeInactive ? categories.findAll(Sort.by("name")) : categories.findByActiveTrueOrderByName();
        return found.stream().map(CategoryResponse::from).toList();
    }

    @Transactional
    public CategoryResponse create(CategoryRequest request) {
        if (categories.existsByCode(request.code())) {
            throw new ConflictException("La catégorie " + request.code() + " existe déjà");
        }
        Category category = new Category(request.code(), request.name().trim(), request.requiredSkillCode());
        if (request.active() != null) {
            category.setActive(request.active());
        }
        return CategoryResponse.from(categories.save(category));
    }

    /** Le code est immuable (il est référencé dans les événements) ; le reste est modifiable. */
    @Transactional
    public CategoryResponse update(Long id, CategoryRequest request) {
        Category category = categories.findById(id)
                .orElseThrow(() -> new NotFoundException("Catégorie introuvable : " + id));
        category.setName(request.name().trim());
        category.setRequiredSkillCode(request.requiredSkillCode());
        if (request.active() != null) {
            category.setActive(request.active());
        }
        return CategoryResponse.from(category);
    }
}
