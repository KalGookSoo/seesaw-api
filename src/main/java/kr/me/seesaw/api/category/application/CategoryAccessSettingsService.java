package kr.me.seesaw.api.category.application;

import kr.me.seesaw.api.category.dto.CategoryAccessSettings;
import kr.me.seesaw.core.domain.category.Category;
import kr.me.seesaw.core.domain.category.CategoryAuthority;
import kr.me.seesaw.core.domain.category.CategoryAuthorityName;
import kr.me.seesaw.core.domain.category.CategoryAuthorityRepository;
import kr.me.seesaw.core.domain.category.CategoryRepository;
import kr.me.seesaw.core.domain.role.RoleName;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.NoSuchElementException;

@Service
@RequiredArgsConstructor
public class CategoryAccessSettingsService {
    private final CategoryRepository categories;
    private final CategoryAuthorityRepository authorities;

    @Transactional(readOnly = true)
    public CategoryAccessSettings get(String siteId, String categoryId) {
        verifySite(categories.findById(categoryId).orElseThrow(NoSuchElementException::new), siteId);
        List<CategoryAuthority> rows = authorities.findByCategoryId(categoryId);
        return new CategoryAccessSettings(has(rows, RoleName.ROLE_USER, CategoryAuthorityName.ARTICLE_READ),
                has(rows, RoleName.ROLE_USER, CategoryAuthorityName.ARTICLE_CREATE),
                has(rows, RoleName.ROLE_ANONYMOUS, CategoryAuthorityName.ARTICLE_READ));
    }

    @Transactional
    public CategoryAccessSettings update(String siteId, String categoryId, CategoryAccessSettings settings) {
        Category category = categories.findByIdForUpdate(categoryId).orElseThrow(NoSuchElementException::new);
        verifySite(category, siteId);
        authorities.deleteAll(authorities.findByCategoryId(categoryId));
        authorities.flush();
        if (settings.userRead()) authorities.save(new CategoryAuthority(category, RoleName.ROLE_USER, CategoryAuthorityName.ARTICLE_READ));
        if (settings.userCreate()) authorities.save(new CategoryAuthority(category, RoleName.ROLE_USER, CategoryAuthorityName.ARTICLE_CREATE));
        if (settings.anonymousRead()) authorities.save(new CategoryAuthority(category, RoleName.ROLE_ANONYMOUS, CategoryAuthorityName.ARTICLE_READ));
        return settings;
    }

    private void verifySite(Category category, String siteId) {
        if (!siteId.equals(category.getSite().getId())) throw new NoSuchElementException("해당 사이트의 카테고리를 찾을 수 없습니다.");
    }

    private boolean has(List<CategoryAuthority> rows, RoleName role, CategoryAuthorityName authority) {
        return rows.stream().anyMatch(row -> row.getRole() == role && row.getAuthority() == authority);
    }
}
