package kr.me.seesaw.api.calendar.application;

import kr.me.seesaw.api.article.application.ContentReadGuard;
import java.util.function.Predicate;
import kr.me.seesaw.api.calendar.ICalendarFeedService;
import kr.me.seesaw.core.domain.event.VEvent;
import kr.me.seesaw.api.calendar.dto.SearchEventsRequest;
import kr.me.seesaw.core.domain.event.EventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class DefaultICalendarFeedService implements ICalendarFeedService {

    private final EventRepository eventRepository;

    private final ICalendarFeedFactory iCalendarFeedFactory;

    private final ContentReadGuard contentReadGuard;

    @Override
    @Transactional(readOnly = true)
    public String createFeed(SearchEventsRequest request) {
        final String categoryId = request.categoryId();
        // 구독 피드는 토큰 없이 호출되고 공용 캐시를 허용하므로 비로그인 읽기 범위로 거른다.
        Predicate<String> readable = contentReadGuard.readableAuthorIn(categoryId);
        List<VEvent> events = eventRepository.findAll(categoryId, request.start(), request.end(), request.query()).stream()
                .filter(event -> readable.test(event.getArticle().getCreatedBy()))
                .toList();
        return iCalendarFeedFactory.create(events, categoryId);
    }

}
