package io.hhplus.tdd.point;

import io.hhplus.tdd.database.PointHistoryTable;
import io.hhplus.tdd.database.UserPointTable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;

public class PointConcurrencyTest {

    private UserPointTable userPointTable;
    private PointHistoryTable pointHistoryTable;
    private PointService pointService;

    @BeforeEach
    void setUp() {
        userPointTable = new UserPointTable();
        pointHistoryTable = new PointHistoryTable();
        pointService = new PointService(userPointTable, pointHistoryTable);
    }

    @Test
    @DisplayName("여러건의 포인트 충전 요청이 들어오면 순차적으로 처리한다.")
    void concurrent_charge_is_serialized() throws Exception {

        // given
        long userId = 1L;
        int taskCount = 20;
        long amount = 100L;

        ExecutorService executor = Executors.newFixedThreadPool(taskCount);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(taskCount);

        List<Callable<Void>> tasks = new ArrayList<>();
        for (int i = 0; i < taskCount; i++) {
            tasks.add(() -> {
                startLatch.await();
                try {
                    pointService.charge(userId, amount);
                } finally {
                    doneLatch.countDown();
                }
                return null;
            });
        }

        // when
        Collections.shuffle(tasks);
        for (Callable<Void> t : tasks) executor.submit(t);

        startLatch.countDown();
        doneLatch.await(10, TimeUnit.SECONDS);
        executor.shutdown();

        // then
        UserPoint after = pointService.getPoint(userId);
        List<PointHistory> histories = pointService.getHistories(userId);

        assertThat(after.point()).isEqualTo(taskCount * amount); // 2000
        assertThat(histories).hasSize(taskCount);
        assertThat(histories.stream().allMatch(h -> h.type() == TransactionType.CHARGE)).isTrue();
        assertThat(histories.stream().mapToLong(PointHistory::amount).sum())
                .isEqualTo(taskCount * amount);
    }

    @Test
    @DisplayName("여러건의 포인트 사용 요청이 들어오면 순차적으로 처리한다.")
    void concurrent_use_is_serialized() throws Exception {

        // given
        long userId = 2L;
        int taskCount = 15;
        long amount = 200L;

        pointService.charge(userId, taskCount * amount);

        ExecutorService executor = Executors.newFixedThreadPool(taskCount);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(taskCount);

        List<Callable<Void>> tasks = new ArrayList<>();
        for (int i = 0; i < taskCount; i++) {
            tasks.add(() -> {
                startLatch.await();
                try {
                    pointService.use(userId, amount);
                } finally {
                    doneLatch.countDown();
                }
                return null;
            });
        }

        // when
        Collections.shuffle(tasks);
        for (Callable<Void> t : tasks) executor.submit(t);

        startLatch.countDown();
        doneLatch.await(10, TimeUnit.SECONDS);
        executor.shutdown();

        // then
        UserPoint after = pointService.getPoint(userId);
        List<PointHistory> histories = pointService.getHistories(userId);

        long useCount = histories.stream().filter(h -> h.type() == TransactionType.USE).count();
        long useSum = histories.stream().filter(h -> h.type() == TransactionType.USE)
                .mapToLong(PointHistory::amount).sum();

        assertThat(after.point()).isEqualTo(0L);
        assertThat(useCount).isEqualTo(taskCount);
        assertThat(useSum).isEqualTo(taskCount * amount);
        assertThat(histories).hasSize(1 + taskCount);
    }

}
