package kr.me.seesaw.api.category;

import kr.me.seesaw.api.category.dto.CreateCategoryRequest;
import kr.me.seesaw.api.category.dto.MoveCategoryRequest;
import kr.me.seesaw.api.category.dto.UpdateCategoryRequest;
import kr.me.seesaw.api.category.dto.CategoryResponse;
import kr.me.seesaw.api.category.dto.UpdateBackofficeCategoryRequest;
import kr.me.seesaw.api.category.dto.CreateBackofficeCategoryRequest;

import java.util.List;

public interface CategoryService {

    CategoryResponse createCategory(CreateCategoryRequest command);

    CategoryResponse createBackofficeCategory(String siteId, CreateBackofficeCategoryRequest command);

    CategoryResponse getCategoryById(String id);

    CategoryResponse updateCategory(String id, UpdateCategoryRequest command);

    CategoryResponse updateBackofficeCategory(String siteId, String categoryId, UpdateBackofficeCategoryRequest command);

    void deleteCategoryById(String id);

    /** 사이트에 속한 카테고리만 삭제한다. 게시글이나 하위 카테고리가 남아 있으면 거절한다. */
    void deleteBackofficeCategory(String siteId, String categoryId);

    List<CategoryResponse> getCategoriesBySiteId(String siteId);

    List<CategoryResponse> getAllCategoriesBySiteId(String siteId);

    CategoryResponse moveCategory(String id, MoveCategoryRequest command);

}
