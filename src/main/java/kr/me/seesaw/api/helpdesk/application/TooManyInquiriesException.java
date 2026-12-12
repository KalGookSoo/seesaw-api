package kr.me.seesaw.api.helpdesk.application;

/** 같은 IP에서 짧은 시간에 비즈니스 문의를 너무 많이 접수했다. */
public class TooManyInquiriesException extends RuntimeException {

    public TooManyInquiriesException(String ip) {
        super("비즈니스 문의 접수 제한을 넘었습니다. ip: " + ip);
    }

}
