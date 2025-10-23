package io.hhplus.tdd.point;

import io.hhplus.tdd.database.PointHistoryTable;
import io.hhplus.tdd.database.UserPointTable;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

@Service
@RequiredArgsConstructor
public class PointService {

    private final UserPointTable userPointTable;
    private final PointHistoryTable pointHistoryTable;

    private final ConcurrentHashMap<Long, ReentrantLock> locks = new ConcurrentHashMap<>();
    private ReentrantLock lockOf(long userId) {
        return locks.computeIfAbsent(userId, id -> new ReentrantLock(true));
    }

    /**
     * 특정 유저의 현재 포인트 조회
     */
    public UserPoint getPoint(long userId) {
        return userPointTable.selectById(userId);
    }

    /**
     * 특정 유저의 포인트 충전/이용 내역 조회
     */
    public List<PointHistory> getHistories(long userId) {
        return pointHistoryTable.selectAllByUserId(userId);
    }

    /**
     * 특정 유저의 포인트를 충전하는 기능
     */
    public UserPoint charge(long userId, long amount) {
        if (amount <= 0) {
            throw new IllegalArgumentException("충전 금액은 0원보다 커야 합니다. 입력값: " + amount);
        }
        ReentrantLock lock = lockOf(userId);
        lock.lock();
        try {
            UserPoint current = userPointTable.selectById(userId);
            long updated = current.point() + amount;
            UserPoint saved = userPointTable.insertOrUpdate(userId, updated);
            pointHistoryTable.insert(userId, amount, TransactionType.CHARGE, System.currentTimeMillis());
            return saved;
        } finally {
            lock.unlock();
        }
    }

    /**
     * 특정 유저의 포인트를 사용하는 기능
     */
    public UserPoint use(long userId, long amount) {
        if (amount <= 0) {
            throw new IllegalArgumentException("사용 금액은 0원보다 커야 합니다. 입력값: " + amount);
        }
        ReentrantLock lock = lockOf(userId);
        lock.lock();
        try {
            UserPoint current = userPointTable.selectById(userId);
            if (current.point() < amount) {
                throw new IllegalStateException("포인트가 부족합니다. 현재 잔액: " + current.point() + "원, 사용 요청 금액: " + amount + "원");
            }
            long updated = current.point() - amount;
            UserPoint saved = userPointTable.insertOrUpdate(userId, updated);
            pointHistoryTable.insert(userId, amount, TransactionType.USE, System.currentTimeMillis());
            return saved;
        } finally {
            lock.unlock();
        }
    }

}
