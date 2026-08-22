package com.myoutube.minecraftyoutubeplayer.client.youtube;

import org.schabi.newpipe.extractor.InfoItem;
import org.schabi.newpipe.extractor.NewPipe;
import org.schabi.newpipe.extractor.ServiceList;
import org.schabi.newpipe.extractor.kiosk.KioskInfo;
import org.schabi.newpipe.extractor.search.SearchInfo;
import org.schabi.newpipe.extractor.stream.StreamInfoItem;

import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class YoutubeService {

    private static final Logger LOGGER = LoggerFactory.getLogger("minecraftyoutubeplayer");

    public record VideoEntry(String title, String author, String url) { }

    private static boolean initialized = false;

    public static synchronized void init() {
        if (!initialized) {
            NewPipe.init(new ModDownloader());
            initialized = true;
        }
    }

    public static List<VideoEntry> loadHome() throws Exception {
        init();
        try {
            // Получаем список каталогов через ServiceList — надёжнее, чем хардкодить URL
            var kiosks = ServiceList.YouTube.getKioskList();
            var defaultKiosk = kiosks.getDefaultKioskExtractor();
            KioskInfo info = KioskInfo.getInfo(defaultKiosk);
            LOGGER.info("[YouTube] Тренды: элементов = {}", info.getRelatedItems().size());
            return toEntries(new ArrayList<>(info.getRelatedItems()));
        } catch (Exception e) {
            LOGGER.warn("[YouTube] Тренды не загрузились: {}", e.toString());
            LOGGER.warn("[YouTube] Фолбэк на поиск 'minecraft'");
            return search("minecraft");
        }
    }

    public static List<VideoEntry> search(String query) throws Exception {
        init();
        SearchInfo info = SearchInfo.getInfo(ServiceList.YouTube.getSearchExtractor(query));
        List<InfoItem> items = new ArrayList<>(info.getRelatedItems());
        LOGGER.info("[YouTube] Поиск '{}': элементов = {}", query, items.size());

        if (items.isEmpty()) {
            // Диагностика: посмотрим, что вернул YouTube
            LOGGER.warn("[YouTube] Пустой результат для запроса: {}", query);
            LOGGER.warn("[YouTube] Ошибок в info: {}", info.getErrors());
        }

        for (InfoItem item : items) {
            LOGGER.info("[YouTube]   {}: {}", item.getClass().getSimpleName(), item.getName());
        }
        return toEntries(items);
    }

    private static List<VideoEntry> toEntries(List<InfoItem> items) {
        List<VideoEntry> result = new ArrayList<>();
        for (InfoItem item : items) {
            if (item instanceof StreamInfoItem s) {
                result.add(new VideoEntry(s.getName(), s.getUploaderName(), s.getUrl()));
            }
        }
        return result;
    }
}