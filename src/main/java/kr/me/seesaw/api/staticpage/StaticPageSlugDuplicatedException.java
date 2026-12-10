package kr.me.seesaw.api.staticpage;

/**
 * 같은 사이트에 이미 사용 중인 slug로 정적 페이지를 만들거나 바꾸려 할 때 발생한다.
 */
public class StaticPageSlugDuplicatedException extends RuntimeException {

    public StaticPageSlugDuplicatedException(String siteId, String slug) {
        super("이미 사용 중인 정적 페이지 주소입니다. siteId: " + siteId + ", slug: " + slug);
    }

}
