package kr.me.seesaw.api.staticpage;

/**
 * 정적 페이지 문서(JSON) 형식이 올바르지 않을 때 발생한다.
 */
public class InvalidStaticPageContentException extends RuntimeException {

    public InvalidStaticPageContentException(String message) {
        super(message);
    }

}
