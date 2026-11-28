/**
 * LoginAttemptLimiterTest.java
 * LoginAttemptLimiter（ログインの試行回数の制限）のテスト
 * 時計を自由に進められるので、15分待たずにロックの解除まで確認できる
 */
package model;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class LoginAttemptLimiterTest {

	private static final long MINUTE = 60 * 1000L;

	private long now;						// テスト用の時計（ミリ秒）
	private LoginAttemptLimiter limiter;

	// テストごとに、新しい時計と LoginAttemptLimiter を用意する（ほかのテストの記録が残らないように）
	@BeforeEach
	void setUp() {
		now = 1_000_000L;
		limiter = new LoginAttemptLimiter(() -> now);
	}

	// 同じユーザーIDで、毎回違うIPアドレスから失敗する
	private void failUser(String userId, int times) {
		for (int i = 1; i <= times; i++) {
			limiter.recordFailure(userId, "203.0.113." + i);
		}
	}

	@Test
	@DisplayName("同じユーザーIDで5回失敗するとロックされ、残り時間は15分（4回まではロックされない）")
	void userLock() {
		failUser("aliceuser01", 4);
		assertEquals(0, limiter.remainingLockSeconds("aliceuser01", "198.51.100.1"), "4回");
		failUser("aliceuser01", 1);
		assertEquals(15 * 60, limiter.remainingLockSeconds("aliceuser01", "198.51.100.1"), "5回");
	}

	@Test
	@DisplayName("ほかのユーザーIDは、ロックされない")
	void otherUserNotAffected() {
		failUser("aliceuser01", 5);
		assertEquals(0, limiter.remainingLockSeconds("bobuser0001", "198.51.100.1"));
	}

	@Test
	@DisplayName("大文字・小文字を変えても、同じユーザーIDとして数える")
	void ignoreCase() {
		String[] ids = { "aliceuser01", "ALICEUSER01", "AliceUser01", "aliceUSER01", "AlIcEuSeR01" };
		for (int i = 0; i < ids.length; i++) {
			limiter.recordFailure(ids[i], "203.0.113." + i);
		}
		assertTrue(limiter.remainingLockSeconds("aliceuser01", "198.51.100.1") > 0);
	}

	@Test
	@DisplayName("ログインに成功すると、そのユーザーIDの失敗の回数は0に戻る")
	void successResetsUser() {
		failUser("aliceuser01", 4);
		limiter.recordSuccess("aliceuser01");
		failUser("aliceuser01", 1);
		assertEquals(0, limiter.remainingLockSeconds("aliceuser01", "198.51.100.1"));
	}

	@Test
	@DisplayName("ロックは15分で解け、解けた後は数え直しになる")
	void lockExpires() {
		failUser("aliceuser01", 5);
		now += 14 * MINUTE;
		assertEquals(60, limiter.remainingLockSeconds("aliceuser01", "198.51.100.1"), "14分後");
		now += 1 * MINUTE;
		assertEquals(0, limiter.remainingLockSeconds("aliceuser01", "198.51.100.1"), "15分後");
		failUser("aliceuser01", 1);
		assertEquals(0, limiter.remainingLockSeconds("aliceuser01", "198.51.100.1"), "解けた後の1回目");
	}

	@Test
	@DisplayName("15分より前の失敗は数えない")
	void windowExpires() {
		failUser("aliceuser01", 4);
		now += 16 * MINUTE;
		failUser("aliceuser01", 1);
		assertEquals(0, limiter.remainingLockSeconds("aliceuser01", "198.51.100.1"));
	}

	@Test
	@DisplayName("同じIPアドレスから20回失敗すると、そのIPアドレスはロックされる（ほかのIPアドレスは使える）")
	void ipLock() {
		for (int i = 1; i <= 19; i++) {
			limiter.recordFailure("guessuser" + i, "203.0.113.7");
		}
		assertEquals(0, limiter.remainingLockSeconds("bobuser0001", "203.0.113.7"), "19回");
		limiter.recordFailure("guessuser20", "203.0.113.7");
		assertTrue(limiter.remainingLockSeconds("bobuser0001", "203.0.113.7") > 0, "20回");
		assertEquals(0, limiter.remainingLockSeconds("bobuser0001", "198.51.100.1"), "ほかのIPアドレス");
	}
}
