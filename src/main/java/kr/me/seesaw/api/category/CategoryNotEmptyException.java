package kr.me.seesaw.api.category;

/**
 * 게시글이나 하위 카테고리가 남아 있는 카테고리를 삭제하려 할 때 발생한다.
 */
public class CategoryNotEmptyException extends RuntimeException {

    public CategoryNotEmptyException(String categoryId) {
        super("게시글이나 하위 카테고리가 남아 있어 카테고리를 삭제할 수 없습니다. categoryId: " + categoryId);
    }

}
