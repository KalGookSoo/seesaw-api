package kr.me.seesaw.framework.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** 공개 조회에서 토큰이 있는 경우 이용자별 접근 범위를 판단한다. */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface ResolveOptionalJwt {}
