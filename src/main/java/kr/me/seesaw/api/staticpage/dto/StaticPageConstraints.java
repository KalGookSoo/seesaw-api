package kr.me.seesaw.api.staticpage.dto;

/**
 * 정적 페이지 요청 검증에 쓰는 상수.
 */
public final class StaticPageConstraints {

    /** 영문 소문자·숫자와 하이픈(-)으로 된 주소 이름 */
    public static final String SLUG = "^[a-z0-9]+(?:-[a-z0-9]+)*$";

    /** 문서(JSON·HTML) 최대 길이 */
    public static final int MAX_DOCUMENT_LENGTH = 2_000_000;

    private StaticPageConstraints() {
    }

}
