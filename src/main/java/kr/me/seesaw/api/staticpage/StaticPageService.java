package kr.me.seesaw.api.staticpage;

import kr.me.seesaw.api.staticpage.dto.*;

import java.util.List;

public interface StaticPageService {

    List<StaticPageSummaryResponse> findAll(String siteId);

    StaticPageResponse find(String siteId, String pageId);

    StaticPageResponse create(String siteId, CreateStaticPageRequest request);

    StaticPageResponse update(String siteId, String pageId, UpdateStaticPageRequest request);

    StaticPageResponse saveDraft(String siteId, String pageId, SaveStaticPageDraftRequest request);

    StaticPageResponse publish(String siteId, String pageId, PublishStaticPageRequest request);

    StaticPageResponse unpublish(String siteId, String pageId);

    void delete(String siteId, String pageId);

    PublishedStaticPageResponse findPublished(String siteId, String slug);

    PublishedStaticPageResponse findPublishedByCategory(String categoryId);

}
