
package com.highlands.order.service;

import com.highlands.order.dto.CategoryRequest;
import com.highlands.order.dto.CategoryResponse;
import com.highlands.order.exception.ResourceNotFoundException;
import com.highlands.order.model.Category;
import com.highlands.order.repository.CategoryRepository;
import com.highlands.order.repository.ProductRepository;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class CategoryService {

    // Repository quản lý danh mục sản phẩm
    private final CategoryRepository categoryRepository;

    // Repository quản lý sản phẩm
    private final ProductRepository productRepository;

    // Constructor injection
    public CategoryService(
            CategoryRepository categoryRepository,
            ProductRepository productRepository) {

        this.categoryRepository = categoryRepository;
        this.productRepository = productRepository;
    }

    // Lấy danh sách tất cả danh mục
    public List<CategoryResponse> getAllCategories() {

        return categoryRepository.findAll().stream()
                .map(CategoryResponse::from)
                .toList();
    }

    // Tạo danh mục mới
    @Transactional
    @PreAuthorize("hasAuthority('CATALOG_WRITE')")
    public CategoryResponse create(CategoryRequest request) {

        // Tạo đối tượng danh mục từ dữ liệu request
        Category category = Category.builder()
                .code(request.code().trim().toUpperCase())
                .name(request.name().trim())
                .imageUrl(request.imageUrl())
                .build();

        // Lưu danh mục và chuyển thành CategoryResponse
        return CategoryResponse.from(
                categoryRepository.save(category)
        );
    }

    // Cập nhật thông tin danh mục
    @Transactional
    @PreAuthorize("hasAuthority('CATALOG_WRITE')")
    public CategoryResponse update(Long id, CategoryRequest request) {

        // Tìm danh mục theo ID
        Category category = find(id);

        // Cập nhật thông tin danh mục
        category.setCode(request.code().trim().toUpperCase());
        category.setName(request.name().trim());
        category.setImageUrl(request.imageUrl());

        return CategoryResponse.from(category);
    }

    // Xóa danh mục
    @Transactional
    @PreAuthorize("hasAuthority('CATALOG_WRITE')")
    public void delete(Long id) {

        // Kiểm tra danh mục có sản phẩm hay không
        if (productRepository.existsByCategoryId(id)) {
            throw new IllegalArgumentException(
                    "Không thể xóa danh mục còn sản phẩm"
            );
        }

        // Xóa danh mục sau khi kiểm tra
        categoryRepository.delete(find(id));
    }

    // Tìm danh mục theo ID
    private Category find(Long id) {

        return categoryRepository.findById(id)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Không tìm thấy danh mục có ID: " + id
                        )
                );
    }
}
