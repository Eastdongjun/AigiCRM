package com.aigicrm.it;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 【P0 2026-12-09】集成测试里看应用真正交给数据库的语句。
 *
 * <p>生产档的 SQL 日志走日志框架，这里把指定 Mapper 的日志临时调到调试级、挂一个收集器，
 * 就能读到「Preparing」那一条语句和「Total」那一行结果行数。用完关掉，级别恢复原样。</p>
 */
final class SqlLogProbe implements AutoCloseable {

    private final List<Logger> loggers = new ArrayList<>();
    private final List<Level> previousLevels = new ArrayList<>();
    private final ListAppender<ILoggingEvent> events = new ListAppender<>();

    private SqlLogProbe(Class<?>[] mappers) {
        events.start();
        for (Class<?> mapper : mappers) {
            Logger logger = (Logger) LoggerFactory.getLogger(mapper);
            loggers.add(logger);
            previousLevels.add(logger.getLevel());
            logger.addAppender(events);
            logger.setLevel(Level.DEBUG);
        }
    }

    static SqlLogProbe listenTo(Class<?>... mappers) {
        return new SqlLogProbe(mappers);
    }

    /** 交给数据库的语句，去掉空白、统一成小写（语句会被租户插件重新排版，逗号和等号两边的空格不固定） */
    List<String> statements() {
        List<String> statements = new ArrayList<>();
        for (ILoggingEvent event : events.list) {
            String message = event.getFormattedMessage();
            int at = message.indexOf("Preparing: ");
            if (at >= 0) {
                statements.add(message.substring(at + "Preparing: ".length())
                        .replaceAll("\\s+", "").toLowerCase(Locale.ROOT));
            }
        }
        return statements;
    }

    /** 从某张表读数据的语句（同 {@link #statements()} 的写法，表名要写成小写） */
    List<String> selectsFrom(String table) {
        return statements().stream()
                .filter(statement -> statement.startsWith("select") && statement.contains("from" + table))
                .toList();
    }

    /** 每条查询交回来的行数 */
    List<Integer> rowCounts() {
        List<Integer> counts = new ArrayList<>();
        for (ILoggingEvent event : events.list) {
            String message = event.getFormattedMessage();
            int at = message.indexOf("Total: ");
            if (at >= 0) {
                counts.add(Integer.parseInt(message.substring(at + "Total: ".length()).trim()));
            }
        }
        return counts;
    }

    void clear() {
        events.list.clear();
    }

    @Override
    public void close() {
        for (int i = 0; i < loggers.size(); i++) {
            loggers.get(i).detachAppender(events);
            loggers.get(i).setLevel(previousLevels.get(i));
        }
        events.stop();
    }
}
