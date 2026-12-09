package kr.me.seesaw.api.site;

/**
 * 콘텐츠(카테고리)가 남아 있는 사이트를 삭제하려 할 때 발생한다.
 */
public class SiteNotEmptyException extends RuntimeException {

    public SiteNotEmptyException(String siteId) {
        super("카테고리가 남아 있어 사이트를 삭제할 수 없습니다. siteId: " + siteId);
    }

}
