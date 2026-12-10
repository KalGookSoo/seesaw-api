package kr.me.seesaw.api.media;

/**
 * 업로드한 미디어 파일이 허용 형식·크기·개수를 벗어났을 때 발생한다.
 */
public class InvalidMediaException extends RuntimeException {

    public InvalidMediaException(String message) {
        super(message);
    }

}
