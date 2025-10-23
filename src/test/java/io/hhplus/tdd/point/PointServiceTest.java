package io.hhplus.tdd.point;

import io.hhplus.tdd.database.PointHistoryTable;
import io.hhplus.tdd.database.UserPointTable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;

@ExtendWith(MockitoExtension.class)
class PointServiceTest {

    @Mock
    UserPointTable userPointTable;
    @Mock
    PointHistoryTable pointHistoryTable;

    @InjectMocks
    PointService pointService;

    @Test
    @DisplayName("특정 유저의 포인트를 조회한다.")
    void getPoint_success() {

        // given
        long userId = 1L;
        given(userPointTable.selectById(userId)).willReturn(new UserPoint(userId, 500L, 111L));

        // when
        UserPoint result = pointService.getPoint(userId);

        // then
        assertThat(result.id()).isEqualTo(userId);
        assertThat(result.point()).isEqualTo(500L);
    }

    @Test
    @DisplayName("특정 유저의 포인트 충전/이용 내역을 조회한다.")
    void getHistories_success() {

        // given
        long userId = 10L;
        List<PointHistory> histories = List.of(
                new PointHistory(1L, userId, 1000L, TransactionType.CHARGE, 111L),
                new PointHistory(2L, userId, 300L, TransactionType.USE, 222L)
        );
        given(pointHistoryTable.selectAllByUserId(userId)).willReturn(histories);

        // when
        List<PointHistory> result = pointService.getHistories(userId);

        // then
        assertThat(result).hasSize(2);
        assertThat(result.get(0).type()).isEqualTo(TransactionType.CHARGE);
        assertThat(result.get(0).amount()).isEqualTo(1000L);
        assertThat(result.get(1).type()).isEqualTo(TransactionType.USE);
        assertThat(result.get(1).amount()).isEqualTo(300L);
    }

    @Test
    @DisplayName("충전 금액이 0 이하일 때 IllegalArgumentException을 던진다.")
    void charge_nonPositiveAmount_throws() {
        Throwable t1 = catchThrowable(() -> pointService.charge(1L, 0L));
        Throwable t2 = catchThrowable(() -> pointService.charge(1L, -1L));

        assertThat(t1).isInstanceOf(IllegalArgumentException.class);
        assertThat(t2).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("충전 금액이 양수면, 현재 포인트에 충전 금액을 더한 값이 반환된다.")
    void charge_success_returnsUpdatedBalance() {
        long userId = 7L;
        long before = 500L;
        long amount = 200L;
        long after = 700L;

        given(userPointTable.selectById(userId))
                .willReturn(new UserPoint(userId, before, 1L));
        given(userPointTable.insertOrUpdate(eq(userId), eq(after)))
                .willReturn(new UserPoint(userId, after, 2L));

        UserPoint result = pointService.charge(userId, amount);

        assertThat(result.id()).isEqualTo(userId);
        assertThat(result.point()).isEqualTo(after);
    }

    @Test
    @DisplayName("사용 금액이 0 이하일 때 IllegalArgumentException을 던진다.")
    void use_nonPositiveAmount_throws() {
        Throwable t1 = catchThrowable(() -> pointService.use(1L, 0L));
        Throwable t2 = catchThrowable(() -> pointService.use(1L, -10L));

        assertThat(t1).isInstanceOf(IllegalArgumentException.class);
        assertThat(t2).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("현재 보유하고 있는 포인트보다 큰 금액 사용 시 IllegalStateException을 던진다.")
    void use_insufficientBalance_throws() {
        long userId = 5L;
        given(userPointTable.selectById(userId))
                .willReturn(new UserPoint(userId, 100L, 1L));

        Throwable t = catchThrowable(() -> pointService.use(userId, 200L));

        assertThat(t).isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("현재 포인트에서 사용한 포인트만큼 차감후 남은 포인트를 반환한다.")
    void use_success_returnsUpdatedBalance() {
        long userId = 5L;
        long before = 1000L;
        long amount = 400L;
        long after = 600L;

        given(userPointTable.selectById(userId))
                .willReturn(new UserPoint(userId, before, 2L));
        given(userPointTable.insertOrUpdate(eq(userId), eq(after)))
                .willReturn(new UserPoint(userId, after, 3L));

        UserPoint result = pointService.use(userId, amount);

        assertThat(result.id()).isEqualTo(userId);
        assertThat(result.point()).isEqualTo(after);
    }

}