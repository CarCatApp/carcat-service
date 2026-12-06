package com.carland.carland_service.monitoring;

import com.zaxxer.hikari.HikariDataSource;
import com.zaxxer.hikari.HikariPoolMXBean;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * tr: Sadece gözlem. Hikari leak-detection ayrı WARN yazar; bu sınıf periyodik pool + thread özeti basar.
 *     Düzeltme yok. CEO/ops için grep: {@code [pool-monitor]} ve {@code Connection leak detection}.
 * en: Observation only. Hikari leak-detection emits its own WARN; this prints a periodic pool + thread summary.
 *     No remediation. Grep {@code [pool-monitor]} and {@code Connection leak detection} for CEO/ops.
 */
@Slf4j
@Component
public class HikariPoolMonitor {

    private final DataSource dataSource;
    private final int pressureSampleThreads;

    public HikariPoolMonitor(
            DataSource dataSource,
            @Value("${carland.pool-monitor.pressure-sample-threads:12}") int pressureSampleThreads) {
        this.dataSource = dataSource;
        this.pressureSampleThreads = Math.max(0, pressureSampleThreads);
    }

    @Scheduled(fixedRateString = "${carland.pool-monitor.interval-ms:30000}")
    public void logPool() {
        if (!(dataSource instanceof HikariDataSource hikari)) {
            return;
        }
        HikariPoolMXBean pool = hikari.getHikariPoolMXBean();
        if (pool == null) {
            return;
        }

        int active = pool.getActiveConnections();
        int idle = pool.getIdleConnections();
        int total = pool.getTotalConnections();
        int awaiting = pool.getThreadsAwaitingConnection();
        int max = hikari.getMaximumPoolSize();
        long leakMs = hikari.getLeakDetectionThreshold();

        ThreadStats threads = threadStats();

        log.info(
                "[pool-monitor] active={} idle={} total={} max={} awaiting={} leakDetectionMs={} "
                        + "threadsTotal={} httpNio={} blocked={} timedWaiting={}",
                active, idle, total, max, awaiting, leakMs,
                threads.total, threads.httpNio, threads.blocked, threads.timedWaiting);

        boolean pressure = active >= max || awaiting > 0 || (max > 0 && active >= Math.max(1, max - 2));
        if (!pressure) {
            return;
        }

        log.warn(
                "[pool-monitor] PRESSURE active={} max={} awaiting={} blocked={} httpNio={}",
                active, max, awaiting, threads.blocked, threads.httpNio);

        if (pressureSampleThreads <= 0) {
            return;
        }
        for (String line : blockedSamples(pressureSampleThreads)) {
            log.warn("[pool-monitor] blocked-sample {}", line);
        }
    }

    private static ThreadStats threadStats() {
        Thread[] threads = new Thread[Thread.activeCount() + 32];
        int n = Thread.enumerate(threads);
        int httpNio = 0;
        int blocked = 0;
        int timedWaiting = 0;
        for (int i = 0; i < n; i++) {
            Thread t = threads[i];
            if (t == null) {
                continue;
            }
            String name = t.getName();
            if (name != null && name.contains("http-nio")) {
                httpNio++;
            }
            Thread.State state = t.getState();
            if (state == Thread.State.BLOCKED) {
                blocked++;
            } else if (state == Thread.State.TIMED_WAITING) {
                timedWaiting++;
            }
        }
        return new ThreadStats(n, httpNio, blocked, timedWaiting);
    }

    private static List<String> blockedSamples(int limit) {
        Map<Thread, StackTraceElement[]> all = Thread.getAllStackTraces();
        List<String> samples = new ArrayList<>();
        for (Map.Entry<Thread, StackTraceElement[]> entry : all.entrySet()) {
            Thread t = entry.getKey();
            if (t.getState() != Thread.State.BLOCKED) {
                continue;
            }
            String frame = firstAppFrame(entry.getValue());
            samples.add("thread=" + t.getName() + " state=BLOCKED at=" + frame);
        }
        samples.sort(Comparator.naturalOrder());
        if (samples.size() > limit) {
            return samples.subList(0, limit);
        }
        return samples;
    }

    private static String firstAppFrame(StackTraceElement[] stack) {
        if (stack == null || stack.length == 0) {
            return "?";
        }
        for (StackTraceElement el : stack) {
            String cn = el.getClassName();
            if (cn.startsWith("com.carland.") || cn.startsWith("com.zaxxer.hikari.")) {
                return el.toString();
            }
        }
        return stack[0].toString();
    }

    private record ThreadStats(int total, int httpNio, int blocked, int timedWaiting) {
    }
}
